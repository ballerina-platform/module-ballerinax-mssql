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

import io.ballerina.runtime.api.values.BDecimal;
import io.ballerina.runtime.api.values.BError;
import io.ballerina.runtime.api.values.BMap;
import io.ballerina.runtime.api.values.BString;
import io.ballerina.stdlib.mssql.Constants;
import io.ballerina.stdlib.sql.utils.ErrorGenerator;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * This class includes utility functions.
 *
 * @since 1.2.0
 */
public class Utils {

    private static final Set<String> CLIENT_OWNED_PROPERTIES = Set.of("url", "user", "password", "servername",
            "databasename", "instancename", "portnumber");

    // A typed option that is given sets its driver property, even when its value leaves the driver default.
    private static final Map<String, BString> TYPED_OPTION_PROPERTIES = Map.of(
            "sockettimeout", Constants.Options.SOCKET_TIMEOUT_SECONDS,
            "querytimeout", Constants.Options.QUERY_TIMEOUT_SECONDS,
            "logintimeout", Constants.Options.LOGIN_TIMEOUT_SECONDS);

    /**
     * Checks that no two entries of the `properties` option have names that are equal ignoring case.
     *
     * @param clientOptions the options of the client
     * @return an `sql:ApplicationError`, or `null` when the names are distinct
     */
    public static BError checkPropertyNames(BMap clientOptions) {
        BMap<BString, Object> userProperties = clientOptions.getMapValue(Constants.Options.PROPERTIES);
        if (userProperties == null) {
            return null;
        }
        // Same equivalence as String.equalsIgnoreCase, which filters the entries the client sets itself.
        Map<String, String> names = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (BString name : userProperties.getKeys()) {
            String previous = names.putIfAbsent(name.getValue(), name.getValue());
            if (previous != null) {
                // Either entry would win by map order, which map equality ignores.
                return ErrorGenerator.getSQLApplicationError("The properties entries '" + previous + "' and '"
                        + name.getValue() + "' have names that are equal ignoring case.");
            }
        }
        return null;
    }

    /**
     * Adds the user-given driver properties that the client does not set itself.
     *
     * @param mssqlOptions the options of the client
     * @param options      the driver properties set from the typed options
     */
    public static void addUserProperties(BMap mssqlOptions, BMap<BString, Object> options) {
        BMap<BString, Object> userProperties = mssqlOptions.getMapValue(Constants.Options.PROPERTIES);
        if (userProperties == null) {
            return;
        }
        for (BString name : userProperties.getKeys()) {
            String lowerCaseName = name.getValue().toLowerCase(Locale.ROOT);
            BString typedOption = TYPED_OPTION_PROPERTIES.get(lowerCaseName);
            boolean setByClient = CLIENT_OWNED_PROPERTIES.contains(lowerCaseName)
                    || (typedOption != null && mssqlOptions.containsKey(typedOption));
            if (!setByClient) {
                putIfAbsent(options, name, userProperties.get(name));
            }
        }
    }

    public static void putIfAbsent(BMap<BString, Object> options, BString name, Object value) {
        // Property names resolve to data source setters ignoring the case of the first letter.
        boolean present = Arrays.stream(options.getKeys())
                .anyMatch(key -> key.getValue().equalsIgnoreCase(name.getValue()));
        if (!present) {
            options.put(name, value);
        }
    }

    public static BMap populateProperties(BMap options, BMap mssqlOptions) {

        if (mssqlOptions != null) {
            addSSLOptions(mssqlOptions.getMapValue(Constants.Options.SECURE_SOCKET), options);

            long queryTimeout = getTimeout(mssqlOptions.get(Constants.Options.QUERY_TIMEOUT_SECONDS));
            if (queryTimeout > 0) {
                options.put(Constants.DatabaseProps.QUERY_TIMEOUT, queryTimeout);
            }

            long socketTimeout = getTimeout(mssqlOptions.get(Constants.Options.SOCKET_TIMEOUT_SECONDS));
            if (socketTimeout > 0) {
                options.put(Constants.DatabaseProps.SOCKET_TIMEOUT, socketTimeout);
            }

            long loginTimeout = getTimeout(mssqlOptions.get(Constants.Options.LOGIN_TIMEOUT_SECONDS));
            if (loginTimeout > 0) {
                options.put(Constants.DatabaseProps.LOGIN_TIMEOUT, loginTimeout);
            }

            return options;
        }
        return null;
    }

    private static int getBooleanValue(Object value) {
        if (value instanceof Boolean) {
            if (((Boolean) value)) {
                return 1;
            }
            return 0;
        }
        return -1;
    }

    private static long getTimeout(Object secondsDecimal) {
        if (secondsDecimal instanceof BDecimal) {
            BDecimal timeoutSec = (BDecimal) secondsDecimal;
            if (((BDecimal) secondsDecimal).floatValue() > 0) {
                return Double.valueOf(timeoutSec.floatValue() * 1000).longValue();
            }
        }
        return -1;
    }

    private static void addSSLOptions(BMap sslConfig, BMap<BString, Object> options) {
        if (sslConfig != null) {

            int encrypt = getBooleanValue(sslConfig.get(Constants.SSLConfig.ENCRYPT));
            if (encrypt != -1) {
                options.put(Constants.DatabaseProps.ENCRYPT, encrypt == 1);
            }

            int trustServerCertificate = getBooleanValue(sslConfig.get(Constants.SSLConfig.TRUST_SERVER_CERTIFICATE));
            if (trustServerCertificate != -1) {
                options.put(Constants.DatabaseProps.TRUST_SERVER_CERTIFICATE, trustServerCertificate == 1);
            }

            BMap trustCertKeystore = sslConfig.getMapValue(Constants.SSLConfig.CLIENT_CERT);
            if (trustCertKeystore != null) {
                options.put(Constants.DatabaseProps.TRUSTSTORE_LOCATION,
                        trustCertKeystore.getStringValue(
                                Constants.SSLConfig.CryptoTrustStoreRecord.TRUSTSTORE_RECORD_PATH_FIELD));
                options.put(Constants.DatabaseProps.TRUSTSTORE_PASSWORD,
                        trustCertKeystore.getStringValue(
                                Constants.SSLConfig.CryptoTrustStoreRecord.TRUSTSTORE_RECORD_PASSWORD_FIELD));
                }

            BMap clientCertKeystore = sslConfig.getMapValue(Constants.SSLConfig.CLIENT_KEY);
            if (clientCertKeystore != null) {
                options.put(Constants.DatabaseProps.KEYSTORE_AUTHENTICATION,
                        Constants.SSLConfig.JAVA_KEYSTORE_PASSWORD);
                options.put(Constants.DatabaseProps.KEYSTORE_LOCATION,
                        clientCertKeystore.getStringValue(
                                Constants.SSLConfig.CryptoKeyStoreRecord.KEYSTORE_RECORD_PATH_FIELD));
                options.put(Constants.DatabaseProps.KEYSTORE_PASSWORD,
                        clientCertKeystore.getStringValue(
                                Constants.SSLConfig.CryptoKeyStoreRecord.KEYTSTORE_RECORD_PASSWORD_FIELD));
            }
        }
    }
}
