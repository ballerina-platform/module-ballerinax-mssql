// Copyright (c) 2026 WSO2 LLC. (http://www.wso2.com).
//
// WSO2 LLC. licenses this file to you under the Apache License,
// Version 2.0 (the "License"); you may not use this file except
// in compliance with the License.
// You may obtain a copy of the License at
//
// http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied.  See the License for the
// specific language governing permissions and limitations
// under the License.

import ballerina/jballerina.java;
import ballerina/sql;
import ballerina/test;

string typeBindingDb = "TYPE_BINDING_DB";

@test:BeforeGroups {
    value: ["type-binding"]
}
function initTypeBindingTests() returns error? {
    _ = check executeQueryMssqlClient(`DROP DATABASE IF EXISTS TYPE_BINDING_DB`);
    _ = check executeQueryMssqlClient(`CREATE DATABASE TYPE_BINDING_DB`);
    _ = check executeQueryMssqlClient(`
        CREATE TABLE TypeBinding (
            row_id INT PRIMARY KEY,
            decimal_type decimal(38, 1),
            numeric_type numeric(38, 1),
            decimal_float_type decimal(38, 20),
            money_type money,
            smallmoney_type smallmoney,
            binary_type binary(4),
            varbinary_type varbinary(20),
            image_type image,
            float_type float,
            date_type date,
            geometry_type geometry,
            xml_type xml,
            guid_type uniqueidentifier,
            variant_type sql_variant,
            nvarchar_type nvarchar(max)
        );

        CREATE TABLE GeometryBinding (
            row_id INT PRIMARY KEY,
            geometry_type geometry
        );
    `, typeBindingDb);
    _ = check executeQueryMssqlClient(`
        CREATE PROCEDURE InsertVarBinary @rowId int, @value varbinary(20) AS
            INSERT INTO TypeBinding (row_id, varbinary_type) VALUES (@rowId, @value);
    `, typeBindingDb);
}

type DecimalRow record {|
    decimal decimal_type;
    decimal numeric_type;
|};

type MoneyRow record {|
    decimal money_type;
    decimal smallmoney_type;
|};

type BinaryRow record {|
    byte[]? binary_type;
    byte[]? varbinary_type;
    byte[]? image_type;
    float? float_type;
    string? date_type;
    decimal? money_type;
|};

type GeometryRow record {|
    string wkt;
    int srid;
|};

@test:Config {
    groups: ["type-binding"]
}
function testDecimalValueWithManyIntegerDigits() returns error? {
    decimal value = 12345678901234567890123456789.5d;
    sql:DecimalValue decimalValue = new (value);
    sql:NumericValue numericValue = new (value);
    _ = check executeQueryMssqlClient(`INSERT INTO TypeBinding (row_id, decimal_type, numeric_type)
            VALUES (1, ${decimalValue}, ${numericValue})`, typeBindingDb);

    Client dbClient = check getMssqlClient(typeBindingDb);
    DecimalRow row = check dbClient->queryRow(`SELECT decimal_type, numeric_type FROM TypeBinding WHERE row_id = 1`);
    check dbClient.close();
    test:assertEquals(row, {decimal_type: value, numeric_type: value});
}

@test:Config {
    groups: ["type-binding"]
}
function testZeroDecimalValueWithLargeExponent() returns error? {
    decimal zero = check decimal:fromString("0e100");
    sql:DecimalValue decimalValue = new (zero);
    sql:NumericValue numericValue = new (zero);
    _ = check executeQueryMssqlClient(`INSERT INTO TypeBinding (row_id, decimal_type, numeric_type)
            VALUES (8, ${decimalValue}, ${numericValue})`, typeBindingDb);

    Client dbClient = check getMssqlClient(typeBindingDb);
    DecimalRow row = check dbClient->queryRow(`SELECT decimal_type, numeric_type FROM TypeBinding WHERE row_id = 8`);
    check dbClient.close();
    test:assertEquals(row, {decimal_type: 0d, numeric_type: 0d});
}

@test:Config {
    groups: ["type-binding"]
}
function testDecimalValueAboveMaximumPrecision() returns error? {
    sql:Value[] values = [new sql:DecimalValue(1e38d), new sql:NumericValue(1e38d)];
    foreach sql:Value value in values {
        sql:ExecutionResult|error result = executeQueryMssqlClient(
                `INSERT INTO TypeBinding (row_id, decimal_type) VALUES (4, ${value})`, typeBindingDb);
        test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
    }
}

@test:Config {
    groups: ["type-binding"]
}
function testDecimalValueFromFloat() returns error? {
    sql:NumericValue numericValue = new (0.1234567890123456);
    _ = check executeQueryMssqlClient(`INSERT INTO TypeBinding (row_id, decimal_float_type)
            VALUES (2, ${numericValue})`, typeBindingDb);

    Client dbClient = check getMssqlClient(typeBindingDb);
    decimal value = check dbClient->queryRow(`SELECT decimal_float_type FROM TypeBinding WHERE row_id = 2`);
    check dbClient.close();
    test:assertEquals(value, 0.1234567890123456d);
}

@test:Config {
    groups: ["type-binding"]
}
function testNonFiniteFloatInNumericValue() returns error? {
    sql:Value[] values = [new sql:NumericValue(float:NaN), new sql:NumericValue(float:Infinity),
        new sql:NumericValue(-float:Infinity)];
    foreach sql:Value value in values {
        sql:ExecutionResult|error result = executeQueryMssqlClient(
                `INSERT INTO TypeBinding (row_id, decimal_float_type) VALUES (3, ${value})`, typeBindingDb);
        test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
    }
}

@test:Config {
    groups: ["type-binding"]
}
function testMoneyValueFromDecimal() returns error? {
    MoneyValue money = new (92233720368547.5807d);
    SmallMoneyValue smallMoney = new (-214748.3648d);
    _ = check executeQueryMssqlClient(`INSERT INTO TypeBinding (row_id, money_type, smallmoney_type)
            VALUES (4, ${money}, ${smallMoney})`, typeBindingDb);

    Client dbClient = check getMssqlClient(typeBindingDb);
    MoneyRow row = check dbClient->queryRow(`SELECT money_type, smallmoney_type FROM TypeBinding WHERE row_id = 4`);
    check dbClient.close();
    test:assertEquals(row, {money_type: 92233720368547.5807d, smallmoney_type: -214748.3648d});
}

@test:Config {
    groups: ["type-binding"]
}
function testNonFiniteFloatInMoneyValue() returns error? {
    sql:Value[] values = [new MoneyValue(float:NaN), new MoneyValue(float:Infinity),
        new SmallMoneyValue(-float:Infinity)];
    foreach sql:Value value in values {
        sql:ExecutionResult|error result = executeQueryMssqlClient(
                `INSERT INTO TypeBinding (row_id, money_type) VALUES (5, ${value})`, typeBindingDb);
        test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
    }
}

@test:Config {
    groups: ["type-binding"]
}
function testNilIntoBinaryColumns() returns error? {
    _ = check executeQueryMssqlClient(`INSERT INTO TypeBinding (row_id, binary_type, varbinary_type, image_type,
            float_type, date_type, money_type, geometry_type, xml_type, guid_type, variant_type, nvarchar_type)
            VALUES (6, ${()}, ${()}, ${()}, ${()}, ${()}, ${()}, ${()}, ${()}, ${()}, ${()}, ${()})`, typeBindingDb);

    Client dbClient = check getMssqlClient(typeBindingDb);
    BinaryRow row = check dbClient->queryRow(`SELECT binary_type, varbinary_type, image_type, float_type,
            CONVERT(varchar, date_type) AS date_type, money_type FROM TypeBinding WHERE row_id = 6`);
    int nonNullCount = check dbClient->queryRow(`SELECT COUNT(geometry_type) + COUNT(xml_type) + COUNT(guid_type)
            + COUNT(variant_type) + COUNT(nvarchar_type) FROM TypeBinding WHERE row_id = 6`);
    check dbClient.close();
    test:assertEquals(row, {binary_type: (), varbinary_type: (), image_type: (), float_type: (), date_type: (),
        money_type: ()});
    test:assertEquals(nonNullCount, 0);
}

@test:Config {
    groups: ["type-binding"]
}
function testNilIntoBinaryProcedureParameter() returns error? {
    _ = check callProcedureMssqlClient(`{CALL InsertVarBinary(7, ${()})}`, typeBindingDb);

    Client dbClient = check getMssqlClient(typeBindingDb);
    byte[]? value = check dbClient->queryRow(`SELECT varbinary_type FROM TypeBinding WHERE row_id = 7`);
    check dbClient.close();
    test:assertEquals(value, ());
}

@test:Config {
    groups: ["type-binding"]
}
function testNilWithoutParameterMetadata() returns error? {
    Client dbClient = check getMssqlClient(typeBindingDb);
    string? value = check dbClient->queryRow(`SELECT ${()} AS value`);
    check dbClient.close();
    test:assertEquals(value, ());
}

@test:Config {
    groups: ["type-binding"]
}
function testNilIntoBinaryColumnsInBatch() returns error? {
    byte[]?[] values = [[1, 2], (), [3], ()];
    sql:ParameterizedQuery[] queries = from int i in 0 ..< values.length()
        select `INSERT INTO TypeBinding (row_id, varbinary_type) VALUES (${100 + i}, ${values[i]})`;
    sql:ExecutionResult[] results = check batchExecuteQueryMssqlClient(queries, typeBindingDb);
    test:assertEquals(results.length(), 4);

    Client dbClient = check getMssqlClient(typeBindingDb);
    byte[]?[] stored = check from ByteArrayRow row in dbClient->query(
            `SELECT varbinary_type FROM TypeBinding WHERE row_id >= 100 ORDER BY row_id`, ByteArrayRow)
        select row.varbinary_type;
    check dbClient.close();
    test:assertEquals(stored, values);
}

@test:Config {
    groups: ["type-binding"]
}
function testNilInTransaction() returns error? {
    Client dbClient = check getXactAbortClient();
    transaction {
        _ = check dbClient->execute(`INSERT INTO TypeBinding (row_id, float_type) VALUES (50, ${()})`);
        _ = check dbClient->execute(`INSERT INTO TypeBinding (row_id, float_type) VALUES (51, ${1.5})`);
        check commit;
    }
    int count = check dbClient->queryRow(`SELECT COUNT(*) FROM TypeBinding WHERE row_id IN (50, 51)`);
    check dbClient.close();
    test:assertEquals(count, 2);
}

@test:Config {
    groups: ["type-binding"]
}
function testNilWithoutParameterMetadataInTransaction() returns error? {
    Client dbClient = check getXactAbortClient();
    transaction {
        _ = check dbClient->execute(`INSERT INTO TypeBinding (row_id) VALUES (52)`);
        string? value = check dbClient->queryRow(`SELECT ${()} AS value`);
        test:assertEquals(value, ());
        check commit;
    }
    int count = check dbClient->queryRow(`SELECT COUNT(*) FROM TypeBinding WHERE row_id = 52`);
    check dbClient.close();
    test:assertEquals(count, 1);
}

function getXactAbortClient() returns Client|error {
    // A SET statement only lasts for the driver's sp_prepexec call, so XACT_ABORT is set at login through the
    // server's user options, for the one connection of a pool of its own.
    Client adminClient = check getMssqlClient();
    int userOptions = check adminClient->queryRow(
            `SELECT CAST(value AS int) FROM sys.configurations WHERE name = 'user options'`);
    error? enabled = setUserOptions(adminClient, userOptions | 16384);
    Client|error dbClient = enabled is error ? enabled : new (host, user, password, typeBindingDb, 1433,
        connectionPool = {maxOpenConnections: 1, minIdleConnections: 1});
    // The instance default is restored even when enabling it reported an error.
    error? restored = setUserOptions(adminClient, userOptions);
    check adminClient.close();
    check restored;
    int xactAbort = check (check dbClient)->queryRow(`SELECT @@OPTIONS & 16384`);
    test:assertNotEquals(xactAbort, 0, "XACT_ABORT is not on for the session");
    return dbClient;
}

function setUserOptions(Client adminClient, int userOptions) returns error? {
    sql:ProcedureCallResult result = check adminClient->call(
            `EXEC sp_configure 'user options', ${userOptions}; RECONFIGURE`);
    check result.close();
}

type ByteArrayRow record {|
    byte[]? varbinary_type;
|};

function describe(any|error result) returns string =>
    result is error ? string `${(typeof result).toString()}: ${result.message()}` : "no error";

function bindGeometry(int rowId, sql:Value value) returns GeometryRow|error {
    _ = check executeQueryMssqlClient(`INSERT INTO GeometryBinding (row_id, geometry_type) VALUES (${rowId}, ${value})`,
            typeBindingDb);
    Client dbClient = check getMssqlClient(typeBindingDb);
    GeometryRow row = check dbClient->queryRow(`SELECT geometry_type.STAsText() AS wkt, geometry_type.STSrid AS srid
            FROM GeometryBinding WHERE row_id = ${rowId}`);
    check dbClient.close();
    return row;
}

@test:Config {
    groups: ["type-binding"]
}
function testGeometryCoordinatePrecision() returns error? {
    GeometryRow point = check bindGeometry(1, new PointValue({x: 1.23456789, y: 2}));
    test:assertEquals(point.wkt, "POINT (1.23456789 2)");
    GeometryRow line = check bindGeometry(2, new LineStringValue([{x: 0.000001234, y: 123456789.125}, {x: 3, y: 4}]));
    test:assertEquals(line.wkt, "LINESTRING (1.234E-06 123456789.125, 3 4)");
}

function setDefaultLocale(handle locale) = @java:Method {
    name: "setDefault",
    'class: "java.util.Locale",
    paramTypes: ["java.util.Locale"]
} external;

function getDefaultLocale() returns handle = @java:Method {
    name: "getDefault",
    'class: "java.util.Locale"
} external;

function localeForLanguageTag(handle tag) returns handle = @java:Method {
    name: "forLanguageTag",
    'class: "java.util.Locale"
} external;

@test:Config {
    groups: ["type-binding"]
}
function testGeometryUnderDecimalCommaLocale() returns error? {
    handle defaultLocale = getDefaultLocale();
    setDefaultLocale(localeForLanguageTag(java:fromString("de-DE")));
    GeometryRow|error point = bindGeometry(3, new PointValue({x: 1.5, y: 2.25}));
    GeometryRow|error line = bindGeometry(4, new LineStringValue([{x: 0.5, y: 0}, {x: 1, y: 1.75}]));
    setDefaultLocale(defaultLocale);
    test:assertEquals((check point).wkt, "POINT (1.5 2.25)");
    test:assertEquals((check line).wkt, "LINESTRING (0.5 0, 1 1.75)");
}

@test:Config {
    groups: ["type-binding"]
}
function testGeometryStringElements() returns error? {
    [int, sql:Value, string][] cases = [
        [10, new PolygonValue([new LineStringValue("(0 0, 0 1, 1 1, 0 0)")]), "POLYGON ((0 0, 0 1, 1 1, 0 0))"],
        [11, new MultiLineStringValue([new LineStringValue("(0 0, 1 1)")]), "MULTILINESTRING ((0 0, 1 1))"],
        [12, new CompoundCurveValue([new LineStringValue("(0 0, 1 1)"), new CircularStringValue("CIRCULARSTRING (1 1, 2 2, 3 1)")]),
            "COMPOUNDCURVE ((0 0, 1 1), CIRCULARSTRING (1 1, 2 2, 3 1))"],
        [13, new CurvePolygonValue([new LineStringValue("(0 0, 0 1, 1 1, 0 0)")]), "CURVEPOLYGON ((0 0, 0 1, 1 1, 0 0))"],
        [14, new MultiPolygonValue([new PolygonValue("((0 0, 0 1, 1 1, 0 0))")]), "MULTIPOLYGON (((0 0, 0 1, 1 1, 0 0)))"]
    ];
    foreach [int, sql:Value, string] [rowId, value, expected] in cases {
        GeometryRow row = check bindGeometry(rowId, value);
        test:assertEquals(row.wkt, expected);
    }
}

@test:Config {
    groups: ["type-binding"]
}
function testGeometryNilElement() returns error? {
    sql:Value[] values = [
        new PolygonValue([new LineStringValue()]),
        new MultiPolygonValue([new PolygonValue()]),
        new CompoundCurveValue([new CircularStringValue()]),
        new CurvePolygonValue([new CompoundCurveValue()]),
        new MultiLineStringValue([new LineStringValue()]),
        new GeometryCollectionValue([new PointValue()]),
        new GeometryCollectionValue([new LineStringValue()])
    ];
    foreach sql:Value value in values {
        GeometryRow|error result = bindGeometry(20, value);
        test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
    }
}

@test:Config {
    groups: ["type-binding"]
}
function testGeometryEmptyArray() returns error? {
    [int, sql:Value, string][] cases = [
        [30, new MultiPointValue([]), "MULTIPOINT EMPTY"],
        [31, new LineStringValue([]), "LINESTRING EMPTY"],
        [32, new CircularStringValue([]), "CIRCULARSTRING EMPTY"],
        [33, new MultiLineStringValue([]), "MULTILINESTRING EMPTY"],
        [34, new CompoundCurveValue([]), "COMPOUNDCURVE EMPTY"],
        [35, new PolygonValue([]), "POLYGON EMPTY"],
        [36, new CurvePolygonValue([]), "CURVEPOLYGON EMPTY"],
        [37, new MultiPolygonValue([]), "MULTIPOLYGON EMPTY"],
        [38, new GeometryCollectionValue([]), "GEOMETRYCOLLECTION EMPTY"],
        [39, new GeometryCollectionValue([new LineStringValue([]), new PointValue({x: 1, y: 2})]),
            "GEOMETRYCOLLECTION (LINESTRING EMPTY, POINT (1 2))"]
    ];
    foreach [int, sql:Value, string] [rowId, value, expected] in cases {
        GeometryRow row = check bindGeometry(rowId, value);
        test:assertEquals(row.wkt, expected);
    }
}

@test:Config {
    groups: ["type-binding"]
}
function testGeometryEmptyCompoundCurveMember() returns error? {
    sql:Value[] values = [
        new CompoundCurveValue([new CircularStringValue([])]),
        new CompoundCurveValue([new LineStringValue([])])
    ];
    foreach sql:Value value in values {
        GeometryRow|error result = bindGeometry(42, value);
        test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
    }
}

@test:Config {
    groups: ["type-binding"]
}
function testGeometryNestedSridRange() returns error? {
    GeometryRow|error result = bindGeometry(43, new GeometryCollectionValue([new PointValue("POINT (1 2)", -1)]));
    test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
    result = bindGeometry(43, new MultiLineStringValue([new LineStringValue([{x: 0, y: 0}, {x: 1, y: 1}], 1000000)]));
    test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
}

@test:Config {
    groups: ["type-binding"]
}
function testGeometrySridRange() returns error? {
    int[] invalid = [4294971622, -1, 1000000];
    foreach int srid in invalid {
        GeometryRow|error result = bindGeometry(40, new PointValue({x: 1, y: 2}, srid));
        test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
        result = bindGeometry(40, new PointValue("POINT (1 2)", srid));
        test:assertTrue(result is sql:DataError, "Expected sql:DataError, found: " + describe(result));
    }
    GeometryRow row = check bindGeometry(41, new PointValue({x: 1, y: 2}, 999999));
    test:assertEquals(row, {wkt: "POINT (1 2)", srid: 999999});
}
