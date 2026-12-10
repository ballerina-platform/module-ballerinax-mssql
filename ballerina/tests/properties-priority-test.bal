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

// Each case gives a driver property a value that fails the client creation when the driver receives it.
function typedOptionPriorityCases() returns map<[Options, string, string]> {
    SecureSocket secureSocket = {
        encrypt: true,
        trustServerCertificate: false,
        cert: {path: trustStorePath, password: "password"},
        key: {path: keyStorePath, password: "password"}
    };
    return {
        "queryTimeout": [{queryTimeout: 30}, "queryTimeout", "invalid"],
        "socketTimeout": [{socketTimeout: 30}, "socketTimeout", "invalid"],
        "loginTimeout": [{loginTimeout: 30}, "loginTimeout", "invalid"],
        "queryTimeout zero": [{queryTimeout: 0}, "queryTimeout", "invalid"],
        "socketTimeout zero": [{socketTimeout: 0}, "socketTimeout", "invalid"],
        "loginTimeout zero": [{loginTimeout: 0}, "loginTimeout", "invalid"],
        "secureSocket.trustServerCertificate": [
            {secureSocket: {encrypt: true, trustServerCertificate: true}},
            "trustServerCertificate",
            "false"
        ],
        "secureSocket.cert.path": [{secureSocket}, "trustStore", "/no/such/truststore.p12"],
        "secureSocket.key authentication": [{secureSocket}, "keyStoreAuthentication", "invalid"],
        "secureSocket.key.path": [{secureSocket}, "keyStoreLocation", "/no/such/keystore.p12"],
        "secureSocket.key.password": [{secureSocket}, "keyStoreSecret", "invalid"]
    };
}

@test:Config {
    groups: ["connection", "properties"],
    dataProvider: typedOptionPriorityCases
}
function testEachTypedOptionPriorityOverProperties(Options options, string name, string value) returns error? {
    options.properties = {[name]: value};
    Client dbClient = check new (user = user, password = password, port = port, options = options);
    check dbClient.close();
}

// The same property values without the typed option, which shows that each value does fail the client creation.
function propertyWithoutTypedOptionCases() returns map<[Options, string, string]> {
    SecureSocket secureSocket = {encrypt: true, trustServerCertificate: false};
    return {
        "queryTimeout": [{}, "queryTimeout", "invalid"],
        "socketTimeout": [{}, "socketTimeout", "invalid"],
        "loginTimeout": [{}, "loginTimeout", "invalid"],
        "secureSocket.trustServerCertificate": [{secureSocket: {encrypt: true}}, "trustServerCertificate", "false"],
        "secureSocket.cert.path": [{secureSocket}, "trustStore", "/no/such/truststore.p12"],
        "secureSocket.key authentication": [{}, "keyStoreAuthentication", "invalid"],
        "secureSocket.key.path": [{}, "keyStoreLocation", "/no/such/keystore.p12"],
        "secureSocket.key.password": [{}, "keyStoreSecret", "invalid"]
    };
}

@test:Config {
    groups: ["connection", "properties"],
    dataProvider: propertyWithoutTypedOptionCases
}
function testEachPropertyWithoutTypedOption(Options options, string name, string value) {
    options.properties = {[name]: value};
    Client|sql:Error dbClient = new (user = user, password = password, port = port, options = options);
    test:assertTrue(dbClient is sql:Error, string `The '${name}' property is not applied.`);
}
