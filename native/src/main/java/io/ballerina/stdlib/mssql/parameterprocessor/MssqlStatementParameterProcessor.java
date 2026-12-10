/*
 *  Copyright (c) 2021, WSO2 Inc. (http://www.wso2.org) All Rights Reserved.
 *
 *  WSO2 Inc. licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied.  See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */

package io.ballerina.stdlib.mssql.parameterprocessor;

import com.microsoft.sqlserver.jdbc.Geometry;
import com.microsoft.sqlserver.jdbc.SQLServerPreparedStatement;
import io.ballerina.runtime.api.utils.TypeUtils;
import io.ballerina.runtime.api.values.BDecimal;
import io.ballerina.runtime.api.values.BObject;
import io.ballerina.stdlib.mssql.Constants;
import io.ballerina.stdlib.mssql.utils.ConverterUtils;
import io.ballerina.stdlib.sql.exception.DataError;
import io.ballerina.stdlib.sql.exception.UnsupportedTypeError;
import io.ballerina.stdlib.sql.parameterprocessor.DefaultStatementParameterProcessor;

import java.math.BigDecimal;
import java.math.MathContext;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ParameterMetaData;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * This class overrides DefaultStatementParameterProcessor to implement methods required to convert ballerina types
 * into SQL types and other methods that process the parameters of the result.
 *
 * @since 0.1.0
 */
public class MssqlStatementParameterProcessor extends DefaultStatementParameterProcessor {

    private static final MssqlStatementParameterProcessor instance = new MssqlStatementParameterProcessor();

    /**
    * Singleton static method that returns an instance of `MssqlStatementParameterProcessor`.
    * @return MssqlStatementParameterProcessor
    */
    public static MssqlStatementParameterProcessor getInstance() {
        return instance;
    }

    // The MSSQL JDBC driver builds the batch cache key from preparedTypeDefinitions
    // (e.g. "decimal(38,S)") where S = BigDecimal.scale(). Varying scales across rows produce
    // different cache keys, forcing sp_prepexec (re-prepare + plan recompile) per row instead
    // of the cheap sp_execute reuse. Using setObject with an explicit fixed minimum scale pins
    // the type definition to a single stable string for all rows. Values with a larger natural
    // scale keep it (no truncation); values below the minimum are zero-padded (lossless).
    private static final int MSSQL_BATCH_DECIMAL_SCALE = 10;
    private static final int MSSQL_MAX_DECIMAL_PRECISION = 38;

    private static final Map<PreparedStatement, int[]> PARAMETER_TYPES =
            Collections.synchronizedMap(new WeakHashMap<>());

    private void setMssqlDecimalParam(PreparedStatement preparedStatement, int index, Object value, int jdbcType)
            throws SQLException, DataError {
        if (value == null) {
            // setNull leaves Parameter.scale=0 ("decimal(38,0)"); setObject with explicit scale
            // keeps null rows consistent with non-null rows in the type definition.
            preparedStatement.setObject(index, null, jdbcType, MSSQL_BATCH_DECIMAL_SCALE);
        } else if (value instanceof BDecimal) {
            BigDecimal bd = ((BDecimal) value).decimalValue();
            // The minimum scale shrinks for values with many integer digits, so that the precision stays within 38.
            int integerDigits = bd.signum() == 0 ? 0 : Math.max(bd.precision() - bd.scale(), 0);
            if (integerDigits > MSSQL_MAX_DECIMAL_PRECISION) {
                throw new DataError("A decimal with more than " + MSSQL_MAX_DECIMAL_PRECISION + " integer digits "
                        + "cannot be passed for SQL type " + JDBCType.valueOf(jdbcType).getName() + ".");
            }
            int minimumScale = Math.min(MSSQL_BATCH_DECIMAL_SCALE, MSSQL_MAX_DECIMAL_PRECISION - integerDigits);
            int scale = Math.max(Math.max(bd.scale(), minimumScale), 0);
            preparedStatement.setObject(index, bd.setScale(scale), jdbcType, scale);
        } else if (value instanceof Long || value instanceof Integer) {
            preparedStatement.setBigDecimal(index, BigDecimal.valueOf(((Number) value).longValue()));
        } else if (value instanceof Double || value instanceof Float) {
            double doubleValue = ((Number) value).doubleValue();
            if (Double.isNaN(doubleValue) || Double.isInfinite(doubleValue)) {
                throw new DataError("A NaN or infinite float cannot be passed for SQL type "
                        + JDBCType.valueOf(jdbcType).getName() + ".");
            }
            preparedStatement.setBigDecimal(index, new BigDecimal(doubleValue, MathContext.DECIMAL64));
        } else {
            throw new UnsupportedTypeError("DECIMAL", index);
        }
    }

    @Override
    protected void setNumeric(PreparedStatement preparedStatement, String sqlType, int index, Object value)
            throws DataError, SQLException {
        setMssqlDecimalParam(preparedStatement, index, value, Types.NUMERIC);
    }

    @Override
    protected void setDecimal(PreparedStatement preparedStatement, String sqlType, int index, Object value)
            throws DataError, SQLException {
        setMssqlDecimalParam(preparedStatement, index, value, Types.DECIMAL);
    }

    @Override
    public int setSQLValueParam(Connection connection, PreparedStatement preparedStatement,
                                int index, Object object, boolean returnType)
            throws DataError, SQLException {
        if (object == null) {
            // The INOUT registration type of () stays VARCHAR.
            int sqlType = returnType ? Types.VARCHAR : getNullParameterType(connection, preparedStatement, index);
            try {
                preparedStatement.setNull(index, sqlType);
            } catch (SQLException e) {
                sqlType = Types.VARCHAR;
                preparedStatement.setNull(index, sqlType);
            }
            return sqlType;
        }
        return super.setSQLValueParam(connection, preparedStatement, index, object, returnType);
    }

    private static int getNullParameterType(Connection connection, PreparedStatement preparedStatement, int index)
            throws SQLException {
        // A NULL typed VARCHAR is rejected by binary, varbinary and image columns, so the type of the target is
        // used. Types.NULL is not used: the driver leaves it out of the batch cache key. The metadata costs a
        // server round trip unless the driver's statement pooling is on, so it is looked up once per statement.
        // It is not looked up in a transaction: under SET XACT_ABORT ON, the server rolls the transaction back
        // when it cannot describe the statement.
        if (!connection.getAutoCommit()) {
            return Types.VARCHAR;
        }
        int[] parameterTypes = PARAMETER_TYPES.get(preparedStatement);
        if (parameterTypes == null) {
            parameterTypes = getParameterTypes(preparedStatement);
            PARAMETER_TYPES.put(preparedStatement, parameterTypes);
        }
        return index <= parameterTypes.length ? parameterTypes[index - 1] : Types.VARCHAR;
    }

    private static int[] getParameterTypes(PreparedStatement preparedStatement) {
        try {
            ParameterMetaData metaData = preparedStatement.getParameterMetaData();
            int[] parameterTypes = new int[metaData.getParameterCount()];
            for (int i = 0; i < parameterTypes.length; i++) {
                parameterTypes[i] = metaData.getParameterType(i + 1);
            }
            return parameterTypes;
        } catch (SQLException e) {
            return new int[0];
        }
    }

    @Override
    protected void setCustomSqlTypedParam(Connection connection, PreparedStatement preparedStatement,
                                          int index, BObject typedValue)
            throws SQLException, DataError {
        String sqlType = TypeUtils.getType(typedValue).getName();
        Object value = typedValue.get(io.ballerina.stdlib.sql.Constants.TypedValueFields.VALUE);
        switch (sqlType) {
            case Constants.CustomTypeNames.POINT:
                setPoint(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.LINESTRING:
                setLineString(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.CIRCULARSTRING:
                setCircularString(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.COMPOUNDCURVE:
                setCompoundCurve(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.POLYGON:
                setPolygon(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.CURVEPOLYGON:
                setCurvePolygon(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.MULTIPOLYGON:
                setMultiPolygon(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.MULTIPOINT:
                setMultiPoint(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.MULTILINESTRING:
                setMultiLineString(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.GEOMETRYCOLLECTION:
                setGeometryString(preparedStatement, index, value, typedValue.get(Constants.TypedValueFields.SRID));
                break;
            case Constants.CustomTypeNames.MONEY:
            case Constants.CustomTypeNames.SMALLMONEY:
                setMoney(preparedStatement, index, value);
                break;
            default:
                throw new UnsupportedTypeError(sqlType, index);
        }
    }

    private void setPoint(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertPoint(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setLineString(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertLineString(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setCircularString(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertCircularString(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setCompoundCurve(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertCompoundCurve(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setPolygon(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertPolygon(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setCurvePolygon(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertCurvePolygon(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setMultiPoint(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertMultiPoint(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setMultiLineString(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertMultiLineString(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setMultiPolygon(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertMultiPolygon(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setGeometryString(PreparedStatement preparedStatement, int index, Object value, Object srid)
            throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Geometry object = ConverterUtils.convertGeometryString(value, srid);
            SQLServerPreparedStatement sqlServerStatement = preparedStatement.unwrap(SQLServerPreparedStatement.class);
            sqlServerStatement.setGeometry(index, object);
        }
    }

    private void setMoney(PreparedStatement preparedStatement, int index, Object value)
        throws DataError, SQLException {
        if (value == null) {
            preparedStatement.setObject(index, null);
        } else {
            Object object = ConverterUtils.convertMoney(value);
            preparedStatement.setObject(index, object);
        }
    }
}
