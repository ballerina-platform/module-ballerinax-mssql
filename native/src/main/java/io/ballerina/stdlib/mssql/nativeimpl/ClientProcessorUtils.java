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

package io.ballerina.stdlib.mssql.nativeimpl;

import io.ballerina.runtime.api.creators.ValueCreator;
import io.ballerina.runtime.api.values.BError;
import io.ballerina.runtime.api.values.BMap;
import io.ballerina.runtime.api.values.BObject;
import io.ballerina.runtime.api.values.BString;
import io.ballerina.stdlib.mssql.Constants;
import io.ballerina.stdlib.mssql.utils.Utils;
import io.ballerina.stdlib.sql.datasource.SQLDatasource;
import io.ballerina.stdlib.sql.observability.ObservabilityUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * This class contains the utility methods for the mssql clients.
 *
 * @since 0.1.0
 */
public class ClientProcessorUtils {

    private ClientProcessorUtils() {

    }

    public static Object createClient(BObject client, BMap<BString, Object> clientConfig,
                                      BMap<BString, Object> globalPool) {
        String host = clientConfig.getStringValue(Constants.ClientConfiguration.HOST).getValue();
        String url = "jdbc:sqlserver://" + host;
        BString instanceVal = clientConfig.getStringValue(Constants.ClientConfiguration.INSTANCE);
        String instance = instanceVal == null ? null : instanceVal.getValue();
        url += "\\" + instance;
        Long portValue = clientConfig.getIntValue(Constants.ClientConfiguration.PORT);
        if (portValue > 0) {
            url += ":" + portValue.intValue();
        }
        BString userVal = clientConfig.getStringValue(Constants.ClientConfiguration.USER);
        String user = userVal == null ? null : userVal.getValue();
        BString passwordVal = clientConfig.getStringValue(Constants.ClientConfiguration.PASSWORD);
        String password = passwordVal == null ? null : passwordVal.getValue();
        BString databaseVal = clientConfig.getStringValue(Constants.ClientConfiguration.DATABASE);
        String database = databaseVal == null ? null : databaseVal.getValue();
        if (database != null && !database.isEmpty()) {
            url += ";database=" + database;
        }
        BMap options = clientConfig.getMapValue(Constants.ClientConfiguration.OPTIONS);
        String datasourceName = Constants.MSSQL_DATASOURCE_NAME;

        BMap<BString, Object> properties = ValueCreator.createMapValue();

        Properties poolProperties = null;

        if (options != null) {
            BError propertyNamesError = Utils.checkPropertyNames(options);
            if (propertyNamesError != null) {
                return propertyNamesError;
            }
            Utils.populateProperties(properties, options);
            // Read before the user properties are added, as only the typed query timeout sets the pool timeout.
            Object queryTimeout = properties.get(Constants.DatabaseProps.QUERY_TIMEOUT);
            if (queryTimeout != null) {
                poolProperties = new Properties();
                poolProperties.setProperty(Constants.POOL_CONNECT_TIMEOUT, queryTimeout.toString());
            }
            Utils.addUserProperties(options, properties);
            if (options.getBooleanValue(Constants.DatabaseProps.USE_XA_DATASOURCE)) {
                datasourceName = Constants.MSSQL_XA_DATASOURCE_NAME;
            }
        }
       
        // The defaults apply only to the properties that neither a typed option nor the user properties set.
        Utils.putIfAbsent(properties, Constants.DatabaseProps.ENCRYPT, false);
        Utils.putIfAbsent(properties, Constants.DatabaseProps.TRUST_SERVER_CERTIFICATE, true);

        BMap connectionPool = clientConfig.getMapValue(Constants.ClientConfiguration.CONNECTION_POOL_OPTIONS);

        Map<String, String> metricsTags = new HashMap<>();
        metricsTags.put(ObservabilityUtils.TAG_DB_HOST, host);
        metricsTags.put(ObservabilityUtils.TAG_DB_PORT, String.valueOf(portValue.intValue()));
        if (database != null && !database.isEmpty()) {
            metricsTags.put(ObservabilityUtils.TAG_DB_NAME, database);
        }

        SQLDatasource.SQLDatasourceParams sqlDatasourceParams = new SQLDatasource.SQLDatasourceParams()
                .setUrl(url)
                .setUser(user)
                .setPassword(password)
                .setDatasourceName(datasourceName)
                .setOptions(properties)
                .setConnectionPool(connectionPool, globalPool)
                .setPoolProperties(poolProperties)
                .setMetricsTags(metricsTags);
        
        return io.ballerina.stdlib.sql.nativeimpl.ClientProcessor.createClient(
                client, sqlDatasourceParams, true, false);
    }

    public static Object close(BObject client) {
        return io.ballerina.stdlib.sql.nativeimpl.ClientProcessor.close(client);
    }
}
