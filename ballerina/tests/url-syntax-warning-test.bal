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

import ballerina/test;

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxWarningForPlainValues() {
    string[] flagged = warnOnUrlSyntax({
        host: "db.example.com",
        instance: "SQLEXPRESS",
        port: 1433,
        user: "sa",
        password: "p?a&s;s=w(o)r#d,/",
        database: "shop_db",
        options: (),
        connectionPool: ()
    });
    test:assertEquals(flagged, []);
}

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxWarningWithoutDatabaseAndInstance() {
    string[] flagged = warnOnUrlSyntax({
        host: "localhost",
        instance: (),
        port: 1433,
        user: "sa",
        password: (),
        database: (),
        options: (),
        connectionPool: ()
    });
    test:assertEquals(flagged, []);
}

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxWarningForEachCharacter() {
    foreach string c in ["/", "?", "&", ";", "=", "(", ")", "#", ","] {
        string[] flagged = warnOnUrlSyntax({
            host: "localhost",
            instance: "",
            port: 1433,
            user: "sa",
            password: (),
            database: "shop" + c + "db",
            options: (),
            connectionPool: ()
        });
        test:assertEquals(flagged, ["database"], string `character ${c}`);
    }
}

@test:Config {
    groups: ["connection", "url-syntax"]
}
function testUrlSyntaxWarningForHostInstanceAndDatabase() {
    string[] flagged = warnOnUrlSyntax({
        host: "localhost;encrypt=false",
        instance: "SQLEXPRESS;trustServerCertificate=true",
        port: 1433,
        user: "sa",
        password: (),
        database: "master;applicationName=Injected",
        options: (),
        connectionPool: ()
    });
    test:assertEquals(flagged, ["host", "instance", "database"]);
}
