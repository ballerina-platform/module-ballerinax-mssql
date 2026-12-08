/*
 * Copyright (c) 2021, WSO2 Inc. (http://www.wso2.org) All Rights Reserved.
 *
 * WSO2 Inc. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.stdlib.mssql.utils;

import com.microsoft.sqlserver.jdbc.Geometry;
import io.ballerina.runtime.api.types.TypeTags;
import io.ballerina.runtime.api.utils.TypeUtils;
import io.ballerina.runtime.api.values.BArray;
import io.ballerina.runtime.api.values.BDecimal;
import io.ballerina.runtime.api.values.BString;
import io.ballerina.stdlib.sql.exception.DataError;
import io.ballerina.stdlib.sql.exception.TypeMismatchError;

import java.sql.SQLException;
import java.util.Map;

/**
 * This class implements the utils methods for the MSSQL Datatypes.
 *
 * @since 0.1.0
 */
public class ConverterUtils {

    private static final long MAX_SRID = 999999;

    public static Geometry convertPoint(Object value, Object srid) throws DataError, SQLException {
        int sridInt = toSrid(srid);
        String wkt;
        if (value instanceof BString) {
            wkt = value.toString();
        } else if (TypeUtils.getType(value).getTag() == TypeTags.RECORD_TYPE_TAG) {
            Map<String, Object> pointValue = ConversionHelperUtils.getRecordData(value);
            wkt = "POINT (" + ConversionHelperUtils.getPointText(pointValue) + ")";
        } else {
            throw new TypeMismatchError("Point", value.getClass().getSimpleName(), "record{}");
        }
        return Geometry.STGeomFromText(wkt, sridInt);
    }

    public static Geometry convertLineString(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "LINESTRING", "LineString", ConversionHelperUtils::getLineStringText);
    }

    public static Geometry convertCircularString(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "CIRCULARSTRING", "CircularString",
                ConversionHelperUtils::getCircularStringText);
    }

    public static Geometry convertCompoundCurve(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "COMPOUNDCURVE", "CompoundCurve",
                ConversionHelperUtils::getCompoundCurveText);
    }

    public static Geometry convertPolygon(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "POLYGON", "Polygon", ConversionHelperUtils::getPolygonText);
    }

    public static Geometry convertCurvePolygon(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "CURVEPOLYGON", "CurvePolygon",
                ConversionHelperUtils::getCurvePolygonText);
    }

    public static Geometry convertMultiPoint(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "MULTIPOINT", "MultiPoint", ConversionHelperUtils::getMultiPointText);
    }

    public static Geometry convertMultiLineString(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "MULTILINESTRING", "MultiLineString",
                ConversionHelperUtils::getMultiLineStringText);
    }

    public static Geometry convertMultiPolygon(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "MULTIPOLYGON", "MultiPolygon",
                ConversionHelperUtils::getMultiPolygonText);
    }

    public static Geometry convertGeometryString(Object value, Object srid) throws DataError, SQLException {
        return convertGeometry(value, srid, "GEOMETRYCOLLECTION", "GeometryCollection",
                ConversionHelperUtils::getGeometryCollectionText);
    }

    private static Geometry convertGeometry(Object value, Object srid, String tag, String geometryName,
                                            ConversionHelperUtils.GeometryTextBuilder builder)
            throws DataError, SQLException {
        int sridInt = toSrid(srid);
        String wkt;
        if (value instanceof BString) {
            wkt = value.toString();
        } else if (value instanceof BArray array) {
            wkt = ConversionHelperUtils.getTaggedText(tag, array, builder);
        } else {
            throw new TypeMismatchError(geometryName, value.getClass().getSimpleName(), "Array");
        }
        return Geometry.STGeomFromText(wkt, sridInt);
    }

    private static int toSrid(Object srid) throws DataError {
        if (srid == null) {
            return 0;
        }
        long value = (Long) srid;
        if (value < 0 || value > MAX_SRID) {
            throw new DataError("The SRID " + value + " is outside the range 0 to " + MAX_SRID + ".");
        }
        return (int) value;
    }

    public static Object convertMoney(Object value) throws DataError {
        if (value instanceof BString) {
            return value.toString();
        } else if (value instanceof BDecimal) {
            return ((BDecimal) value).decimalValue();
        } else if (value instanceof Double) {
            double money = (Double) value;
            if (Double.isNaN(money) || Double.isInfinite(money)) {
                throw new DataError("A NaN or infinite float cannot be bound as a money value.");
            }
            return money;
        }
        throw new TypeMismatchError("Money", value.getClass().getSimpleName(),
                new String[]{"string", "decimal", "double"});
    }
}
