// Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com).
//
// WSO2 LLC. licenses this file to you under the Apache License,
// Version 2.0 (the "License"); you may not use this file except
// in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied. See the License for the
// specific language governing permissions and limitations
// under the License.

import ballerina/sql;
import ballerina/test;

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxInPlainValues() {
    sql:ApplicationError? result = checkUrlSyntax({
        host: "db.example.com",
        instance: "SQLEXPRESS",
        port: 1433,
        user: "sa",
        password: "p?a&s;s=w(o)r#d,/",
        database: "shop_db",
        options: (),
        connectionPool: ()
    });
    test:assertEquals(result, ());
}

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxWithoutDatabaseAndInstance() {
    sql:ApplicationError? result = checkUrlSyntax({
        host: "localhost",
        instance: (),
        port: 1433,
        user: "sa",
        password: (),
        database: (),
        options: (),
        connectionPool: ()
    });
    test:assertEquals(result, ());
}

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxInDatabaseForEachCharacter() {
    foreach string c in ["/", "?", "&", ";", "=", "(", ")", "#", ","] {
        Client|sql:Error dbClient = new (database = "shop" + c + "db");
        if dbClient is sql:ApplicationError {
            test:assertEquals(dbClient.message(), "The `database` value contains the URL syntax character `" + c
                + "`. Pass driver properties in `options.properties`.");
        } else {
            test:assertFail(string `Expected an sql:ApplicationError for the character ${c}`);
        }
    }
}

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxInHost() {
    Client|sql:Error dbClient = new (host = "localhost;encrypt=false");
    if dbClient is sql:ApplicationError {
        test:assertTrue(dbClient.message().startsWith("The `host` value contains the URL syntax character `;`."));
    } else {
        test:assertFail("Expected an sql:ApplicationError");
    }
}

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxInInstance() {
    Client|sql:Error dbClient = new (instance = "SQLEXPRESS;trustServerCertificate=true");
    if dbClient is sql:ApplicationError {
        test:assertTrue(dbClient.message().startsWith(
            "The `instance` value contains the URL syntax character `;`."));
    } else {
        test:assertFail("Expected an sql:ApplicationError");
    }
}
