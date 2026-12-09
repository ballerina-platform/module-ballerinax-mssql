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

package io.ballerina.stdlib.mssql.utils;

import io.ballerina.runtime.api.types.Field;
import io.ballerina.runtime.api.types.StructureType;
import io.ballerina.runtime.api.types.Type;
import io.ballerina.runtime.api.types.TypeTags;
import io.ballerina.runtime.api.utils.TypeUtils;
import io.ballerina.runtime.api.values.BArray;
import io.ballerina.runtime.api.values.BDecimal;
import io.ballerina.runtime.api.values.BMap;
import io.ballerina.runtime.api.values.BObject;
import io.ballerina.runtime.api.values.BString;
import io.ballerina.stdlib.mssql.Constants;
import io.ballerina.stdlib.sql.exception.DataError;
import io.ballerina.stdlib.sql.exception.TypeMismatchError;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static io.ballerina.runtime.api.utils.StringUtils.fromString;

/**
 * This class includes helper functions for custom MSSQL-Ballerina datatypes.
 *
 */
public class ConversionHelperUtils {

    private ConversionHelperUtils() {

    }

    public static Map<String, Object> getRecordData(Object value) {
        Type type = TypeUtils.getType(value);
        Map<String, Field> structFields = ((StructureType) type).getFields();
        int fieldCount = structFields.size();
        Iterator<Field> fieldIterator = structFields.values().iterator();
        HashMap<String, Object> structData = new HashMap<>();
        for (int i = 0; i < fieldCount; i++) {
            Field field = fieldIterator.next();
            Object bValue = ((BMap) value).get(fromString(field.getFieldName()));
            int typeTag = field.getFieldType().getTag();
            switch (typeTag) {
                case TypeTags.INT_TAG:
                case TypeTags.FLOAT_TAG:
                case TypeTags.STRING_TAG:
                case TypeTags.BOOLEAN_TAG:
                case TypeTags.DECIMAL_TAG:
                    structData.put(field.getFieldName(), bValue);
                    break;
                case TypeTags.RECORD_TYPE_TAG:
                    structData.put(field.getFieldName(), getRecordData(bValue));
                    break;
                default:
                    break;
            }
        }
        return structData;
    }

    protected static String getPointText(Map<String, Object> pointValue) throws DataError {
        return formatCoordinate(pointValue.get(Constants.Geometric.X)) + " "
                + formatCoordinate(pointValue.get(Constants.Geometric.Y));
    }

    private static String formatCoordinate(Object coordinate) throws DataError {
        double value = ((BDecimal) coordinate).decimalValue().doubleValue();
        if (Double.isInfinite(value)) {
            throw new DataError("The geometry coordinate " + coordinate + " is out of the range of a 64-bit float.");
        }
        // Locale-independent shortest representation of the double, without an exponent.
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    protected static String getTaggedText(String tag, BArray elements, GeometryTextBuilder builder)
            throws DataError {
        if (elements.size() == 0) {
            return tag + " EMPTY";
        }
        return tag + " (" + builder.build(elements.getValues(), elements.size()) + ")";
    }

    protected static String getLineStringText(Object[] points, int numPoints) throws DataError {
        String[] pointStrings = new String[numPoints];
        for (int i = 0; i < numPoints; i++) {
            pointStrings[i] = getPointText(getRecordData(points[i]));
        }
        return String.join(", ", pointStrings);
    }

    protected static String getCircularStringText(Object[] points, int numPoints) throws DataError {
        return getLineStringText(points, numPoints);
    }

    protected static String getMultiPointText(Object[] points, int numPoints) throws DataError {
        String[] pointStrings = new String[numPoints];
        for (int i = 0; i < numPoints; i++) {
            pointStrings[i] = "(" + getPointText(getRecordData(points[i])) + ")";
        }
        return String.join(", ", pointStrings);
    }

    protected static String getCompoundCurveText(Object[] elements, int numElements) throws DataError {
        String[] stringElements = new String[numElements];
        for (int i = 0; i < numElements; i++) {
            BObject element = (BObject) elements[i];
            stringElements[i] = switch (getTypeName(element)) {
                case Constants.CustomTypeNames.LINESTRING ->
                        getCompoundCurveMemberText(element, "", ConversionHelperUtils::getLineStringText);
                case Constants.CustomTypeNames.CIRCULARSTRING ->
                        getCompoundCurveMemberText(element, "CIRCULARSTRING",
                                ConversionHelperUtils::getCircularStringText);
                default -> throw new TypeMismatchError("CompoundCurve", getTypeName(element),
                        new String[]{Constants.CustomTypeNames.LINESTRING,
                                Constants.CustomTypeNames.CIRCULARSTRING});
            };
        }
        return String.join(", ", stringElements);
    }

    protected static String getCurvePolygonText(Object[] elements, int numElements) throws DataError {
        String[] stringElements = new String[numElements];
        for (int i = 0; i < numElements; i++) {
            BObject element = (BObject) elements[i];
            stringElements[i] = switch (getTypeName(element)) {
                case Constants.CustomTypeNames.LINESTRING ->
                        getElementText(element, "", ConversionHelperUtils::getLineStringText);
                case Constants.CustomTypeNames.CIRCULARSTRING ->
                        getElementText(element, "CIRCULARSTRING", ConversionHelperUtils::getCircularStringText);
                case Constants.CustomTypeNames.COMPOUNDCURVE ->
                        getElementText(element, "COMPOUNDCURVE", ConversionHelperUtils::getCompoundCurveText);
                default -> throw new TypeMismatchError("CurvePolygon", getTypeName(element),
                        new String[]{Constants.CustomTypeNames.LINESTRING, Constants.CustomTypeNames.CIRCULARSTRING,
                                Constants.CustomTypeNames.COMPOUNDCURVE});
            };
        }
        return String.join(", ", stringElements);
    }

    protected static String getPolygonText(Object[] elements, int numElements) throws DataError {
        return getElementsText(elements, numElements, "Polygon", Constants.CustomTypeNames.LINESTRING,
                ConversionHelperUtils::getLineStringText);
    }

    protected static String getMultiLineStringText(Object[] elements, int numElements) throws DataError {
        return getElementsText(elements, numElements, "MultiLineString", Constants.CustomTypeNames.LINESTRING,
                ConversionHelperUtils::getLineStringText);
    }

    protected static String getMultiPolygonText(Object[] elements, int numElements) throws DataError {
        return getElementsText(elements, numElements, "MultiPolygon", Constants.CustomTypeNames.POLYGON,
                ConversionHelperUtils::getPolygonText);
    }

    protected static String getGeometryCollectionText(Object[] elements, int numElements) throws DataError {
        String[] stringElements = new String[numElements];
        for (int i = 0; i < numElements; i++) {
            BObject element = (BObject) elements[i];
            stringElements[i] = switch (getTypeName(element)) {
                case Constants.CustomTypeNames.POINT -> getPointElementText(element);
                case Constants.CustomTypeNames.LINESTRING ->
                        getElementText(element, "LINESTRING", ConversionHelperUtils::getLineStringText);
                case Constants.CustomTypeNames.CIRCULARSTRING ->
                        getElementText(element, "CIRCULARSTRING", ConversionHelperUtils::getCircularStringText);
                case Constants.CustomTypeNames.COMPOUNDCURVE ->
                        getElementText(element, "COMPOUNDCURVE", ConversionHelperUtils::getCompoundCurveText);
                case Constants.CustomTypeNames.POLYGON ->
                        getElementText(element, "POLYGON", ConversionHelperUtils::getPolygonText);
                case Constants.CustomTypeNames.CURVEPOLYGON ->
                        getElementText(element, "CURVEPOLYGON", ConversionHelperUtils::getCurvePolygonText);
                case Constants.CustomTypeNames.MULTIPOINT ->
                        getElementText(element, "MULTIPOINT", ConversionHelperUtils::getMultiPointText);
                case Constants.CustomTypeNames.MULTILINESTRING ->
                        getElementText(element, "MULTILINESTRING", ConversionHelperUtils::getMultiLineStringText);
                case Constants.CustomTypeNames.MULTIPOLYGON ->
                        getElementText(element, "MULTIPOLYGON", ConversionHelperUtils::getMultiPolygonText);
                default -> throw new TypeMismatchError("GeometryCollection", getTypeName(element),
                        new String[]{"string", Constants.CustomTypeNames.POINT, Constants.CustomTypeNames.LINESTRING,
                                Constants.CustomTypeNames.CIRCULARSTRING, Constants.CustomTypeNames.COMPOUNDCURVE,
                                Constants.CustomTypeNames.POLYGON, Constants.CustomTypeNames.CURVEPOLYGON,
                                Constants.CustomTypeNames.MULTIPOINT, Constants.CustomTypeNames.MULTILINESTRING,
                                Constants.CustomTypeNames.MULTIPOLYGON});
            };
        }
        return String.join(", ", stringElements);
    }

    private static String getElementsText(Object[] elements, int numElements, String geometryName,
                                          String elementTypeName, GeometryTextBuilder builder) throws DataError {
        String[] stringElements = new String[numElements];
        for (int i = 0; i < numElements; i++) {
            BObject element = (BObject) elements[i];
            if (!elementTypeName.equals(getTypeName(element))) {
                throw new TypeMismatchError(geometryName, getTypeName(element), elementTypeName);
            }
            stringElements[i] = getElementText(element, "", builder);
        }
        return String.join(", ", stringElements);
    }

    private static String getCompoundCurveMemberText(BObject element, String tag, GeometryTextBuilder builder)
            throws DataError {
        // The WKT of a compound curve has no form for an empty member.
        if (getElementValue(element) instanceof BArray array && array.size() == 0) {
            throw new DataError("A CompoundCurve cannot contain an empty " + getTypeName(element) + ".");
        }
        return getElementText(element, tag, builder);
    }

    private static String getElementText(BObject element, String tag, GeometryTextBuilder builder)
            throws DataError {
        Object value = getElementValue(element);
        if (value instanceof BString) {
            return value.toString();
        }
        BArray array = (BArray) value;
        String text = array.size() == 0 ? "EMPTY" : "(" + builder.build(array.getValues(), array.size()) + ")";
        return tag.isEmpty() ? text : tag + " " + text;
    }

    private static String getPointElementText(BObject element) throws DataError {
        Object value = getElementValue(element);
        if (value instanceof BString) {
            return value.toString();
        }
        return "POINT (" + getPointText(getRecordData(value)) + ")";
    }

    private static Object getElementValue(BObject element) throws DataError {
        Object value = element.get(io.ballerina.stdlib.sql.Constants.TypedValueFields.VALUE);
        if (value == null) {
            throw new DataError("A geometry element of type " + getTypeName(element)
                    + " with the value () cannot be bound.");
        }
        // The SRID of the outer value applies to the assembled geometry; an element's own SRID is only checked.
        ConverterUtils.toSrid(element.get(Constants.TypedValueFields.SRID));
        return value;
    }

    private static String getTypeName(BObject element) {
        return TypeUtils.getType(element).getName();
    }

    /**
     * Builds the WKT text of the elements of a geometry value.
     */
    @FunctionalInterface
    protected interface GeometryTextBuilder {
        String build(Object[] elements, int numElements) throws DataError;
    }
}
