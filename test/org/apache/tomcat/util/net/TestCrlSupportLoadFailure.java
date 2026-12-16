/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.tomcat.util.net;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;

import org.junit.Assert;
import org.junit.Assume;
import org.junit.Test;

import org.apache.catalina.LifecycleException;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.startup.TomcatBaseTest;
import org.apache.tomcat.util.compat.JrePlatform;

/**
 * The OpenSSL (FFM) TLS implementation must fail to start, as the other implementations do, if the configured
 * certificate revocation list(s) can't be loaded rather than starting without the CRL(s).
 */
public class TestCrlSupportLoadFailure extends TomcatBaseTest {

    private static final String FFM_IMPLEMENTATION = "org.apache.tomcat.util.net.openssl.panama.OpenSSLImplementation";


    @Override
    public void setUp() throws Exception {
        super.setUp();
        Tomcat tomcat = getTomcatInstance();
        TesterSupport.configureSSLImplementation(tomcat, FFM_IMPLEMENTATION, true);
        if (JrePlatform.IS_MAC_OS) {
            Assume.assumeFalse("LibreSSL does not support CRLs", Class.forName(
                    "org.apache.tomcat.util.openssl.openssl_h_Compatibility").getField("LIBRESSL").getBoolean(null));
        }
        // Use OpenSSL trust so only OpenSSL processes the CRL configuration
        TesterSupport.configureClientCertContext(tomcat, true, TesterSupport.CLIENT_JKS);
    }


    /*
     * Control. A valid CRL file loads and the connector starts.
     */
    @Test
    public void testValidCrlFile() throws Exception {
        getSslHostConfig().setCertificateRevocationListFile(new File(TesterSupport.POPULATED_CRL).getAbsolutePath());
        getTomcatInstance().start();
    }


    /*
     * The CRL file exists but can't be loaded by OpenSSL (it is DER encoded and OpenSSL expects PEM).
     */
    @Test
    public void testCrlFileLoadFailure() throws Exception {
        String pem = new String(Files.readAllBytes(new File(TesterSupport.POPULATED_CRL).toPath()),
                StandardCharsets.US_ASCII);
        String base64 = pem.replace("-----BEGIN X509 CRL-----", "").replace("-----END X509 CRL-----", "");
        byte[] der = Base64.getMimeDecoder().decode(base64.trim());
        File derCrl = new File(getTemporaryDirectory(), "populated-crl.der");
        Files.write(derCrl.toPath(), der);
        addDeleteOnTearDown(derCrl);

        getSslHostConfig().setCertificateRevocationListFile(derCrl.getAbsolutePath());
        assertStartFails();
    }


    /*
     * The CRL path can't be added as a lookup directory by OpenSSL.
     */
    @Test
    public void testCrlPathLoadFailure() throws Exception {
        getSslHostConfig().setCertificateRevocationListPath("");
        assertStartFails();
    }


    private SSLHostConfig getSslHostConfig() {
        return getTomcatInstance().getConnector().findSslHostConfigs()[0];
    }


    private void assertStartFails() {
        try {
            getTomcatInstance().start();
            Assert.fail("The connector started although the configured CRL(s) could not be loaded");
        } catch (LifecycleException expected) {
            // Expected
        }
    }
}
