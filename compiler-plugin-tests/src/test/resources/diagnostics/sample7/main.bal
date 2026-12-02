// Copyright (c) 2026, Choreo Labs LLC. (https://choreolabs.com).
//
// Choreo Labs licenses this file to you under the Apache License,
// Version 2.0 (the "License"); you may not use this file except
// in compliance with the License.
// You may obtain a copy of the License at
//
//    http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied. See the License for the
// specific language governing permissions and limitations
// under the License.

import ballerinax/mssql;

int zero = 0;
record {| int maxOpenConnections; |} poolBase = {maxOpenConnections: 0};
record {| decimal loginTimeout; |} optionsBase = {loginTimeout: -1};

public function main() returns error? {
    int maxOpenConnections = 0;
    mssql:Client c0 = check new;
    mssql:Client c1 = check new ("url", connectionPool = {maxOpenConnections: 0x0});
    mssql:Client c2 = check new ("url", connectionPool = {maxOpenConnections: 0x10, minIdleConnections: -0x1});
    mssql:Client c3 = check new ("url", connectionPool = {maxOpenConnections: 99999999999,
        minIdleConnections: -99999999999});
    mssql:Client c4 = check new ("url", connectionPool = {maxOpenConnections: zero, minIdleConnections: -zero});
    mssql:Client c5 = check new ("url", connectionPool = {maxOpenConnections});
    mssql:Client c6 = check new ("url", connectionPool = {...poolBase});
    mssql:Client c7 = check new ("url", connectionPool = {maxConnectionLifeTime: 0});
    mssql:Client c8 = check new ("url", connectionPool = {maxConnectionLifeTime: 29.9d});
    mssql:Client c9 = check new ("url", connectionPool = {maxConnectionLifeTime: -0.5});
    mssql:Client c10 = check new ("url", options = {loginTimeout: -99999999999, socketTimeout: 1e-3});
    mssql:Client c11 = check new ("url", options = {...optionsBase});
    mssql:Options options = {queryTimeout: -1, loginTimeout: 3e1, socketTimeout: -0.5};
    mssql:Options queryTimeout = {queryTimeout: -1.5};
    mssql:Client c12 = check new ("url", connectionPool = {
        maxConnectionLifeTime: 29.999999999999999999999999999999999d});
    mssql:Client c13 = check new ("url", options = {loginTimeout: -1e-6144d,
        queryTimeout: -1.00000000000000000000000000000000001d});
    _ = [c0, c1, c2, c3, c4, c5, c6, c7, c8, c9, c10, c11, options, queryTimeout, c12, c13];
}
