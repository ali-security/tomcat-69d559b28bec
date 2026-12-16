/*
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.apache.coyote.http2;

import java.io.IOException;
import java.net.SocketTimeoutException;

import org.junit.Assert;
import org.junit.Test;

public class TestHttp2Section_3_5 extends Http2TestBase {

    @Test
    public void testNoConnectionPreface() throws Exception {
        enableHttp2();
        configureAndStartWebApplication();
        openClientConnection();
        doHttpUpgrade();

        // Server settings
        parser.readFrame();
        Assert.assertEquals("0-Settings-[3]-[200]\n" + "0-Settings-End\n", output.getTrace());
        output.clearTrace();

        // Should send client preface here. This will trigger an error.
        // Send two pings (2*(9+8)=34 bytes) as server looks for entire preface
        // of 24 bytes.
        sendPing();
        // Depending on timing, this ping may fail after the header has been
        // sent but before the ping body since:
        // 9 (ping 1 header) + 8 (ping 1 body) + 9 (ping 2 header) = 26 which
        // which is enough data for the server to determine that the preface is
        // invalid and close the connection. A subsequent attempt to send ping 2
        // body will fail.
        try {
            sendPing();
        } catch (IOException ignore) {
            // Ignore
        }

        // If the client preface had been valid, this would be an
        // acknowledgement. Of the settings. As the preface was invalid, it
        // should be a GOAWAY frame.
        try {
            parser.readFrame();
            Assert.assertTrue(output.getTrace(), output.getTrace().startsWith("0-Goaway-[1]-[1]-["));
        } catch (IOException ioe) {
            // Ignore
            // This is expected on some platforms and depends on timing. Once
            // the server closes the connection the client may see an exception
            // when trying to read the GOAWAY frame.
        }
    }


    @Test
    public void testConnectionPrefaceOversizedFrame() throws Exception {
        enableHttp2();
        configureAndStartWebApplication();
        openClientConnection();
        doHttpUpgrade();

        // Server settings
        parser.readFrame();
        Assert.assertEquals("0-Settings-[3]-[200]\n" + "0-Settings-End\n", output.getTrace());
        output.clearTrace();

        // Valid start of the client preface followed by a frame that is both
        // of the wrong type (the preface must be completed by a settings
        // frame) and larger than the maximum permitted frame size.
        int payloadSize = ConnectionSettingsBase.DEFAULT_MAX_FRAME_SIZE + 1;
        byte[] frame = new byte[9 + payloadSize];
        // Header
        // Length
        ByteUtil.setThreeBytes(frame, 0, payloadSize);
        // Type
        frame[3] = FrameType.PING.getIdByte();
        // No flags
        // Stream 0
        // Payload (all zero)
        try {
            os.write(Http2Parser.CLIENT_PREFACE_START);
            os.write(frame);
            os.flush();
        } catch (IOException ignore) {
            // The server may close the connection before the complete frame
            // has been written.
        }

        // The oversized frame must trigger a connection error. It must not
        // trigger an endless read loop that leaves the connection open.
        try {
            parser.readFrame();
            Assert.assertTrue(output.getTrace(), output.getTrace().startsWith("0-Goaway-[1]-[1]-["));
        } catch (SocketTimeoutException ste) {
            Assert.fail("The connection was not closed after an oversized frame was received in place of the " +
                    "settings frame of the client preface");
        } catch (IOException ioe) {
            // Ignore
            // This is expected on some platforms and depends on timing. Once
            // the server closes the connection the client may see an exception
            // when trying to read the GOAWAY frame.
        }
    }


    @Test
    public void testConnectionPrefaceOversizedFrameValidation() throws Exception {
        Http2Parser.Input input = new Http2Parser.Input() {

            @Override
            public boolean fill(boolean block, byte[] data, int offset, int length) {
                return false;
            }

            @Override
            public int getMaxFrameSize() {
                return ConnectionSettingsBase.DEFAULT_MAX_FRAME_SIZE;
            }
        };
        Http2Parser http2Parser = new TesterHttp2Parser("-1", input, new TestOutput(true));

        // A frame that is both of an unexpected type and too large must be
        // rejected with the (more serious) connection error rather than the
        // stream error for the unexpected type.
        try {
            http2Parser.validateFrame(FrameType.SETTINGS, FrameType.PING, 0, 0,
                    ConnectionSettingsBase.DEFAULT_MAX_FRAME_SIZE + 1);
            Assert.fail("Oversized frame was not rejected");
        } catch (ConnectionException ce) {
            Assert.assertEquals(Http2Error.FRAME_SIZE_ERROR, ce.getError());
        }
    }
}
