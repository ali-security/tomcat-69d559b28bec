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
package org.apache.tomcat.util.http;

import org.junit.Assert;
import org.junit.Test;

/*
 * Normalization of a path with a long run of '/' or with many '.' / '..' segments must not be O(n^2). The inputs are
 * large enough that a quadratic implementation takes far longer than the timeout.
 */
public class TestRequestUtilNormalizeLongInput {

    private static final int COUNT = 500_000;
    private static final long TIMEOUT = 10000;


    @Test(timeout = TIMEOUT)
    public void testLongRunOfSlashes() {
        Assert.assertEquals("/a/b", RequestUtil.normalize("/a" + "/".repeat(COUNT) + "b"));
    }


    @Test(timeout = TIMEOUT)
    public void testLongRunOfSlashesTrailing() {
        Assert.assertEquals("/a/", RequestUtil.normalize("/a" + "/".repeat(COUNT)));
    }


    @Test(timeout = TIMEOUT)
    public void testManyCurrentDirectorySegments() {
        Assert.assertEquals("/a/b", RequestUtil.normalize("/a" + "/.".repeat(COUNT) + "/b"));
    }


    @Test(timeout = TIMEOUT)
    public void testManyParentDirectorySegments() {
        Assert.assertEquals("/b", RequestUtil.normalize("/a".repeat(COUNT) + "/..".repeat(COUNT) + "/b"));
    }


    @Test(timeout = TIMEOUT)
    public void testManyParentDirectorySegmentsEscapeRoot() {
        Assert.assertNull(RequestUtil.normalize("/a".repeat(COUNT) + "/..".repeat(COUNT + 1) + "/b"));
    }


    @Test(timeout = TIMEOUT)
    public void testManyMixedSegments() {
        Assert.assertEquals("/a/c", RequestUtil.normalize("/a" + "//./b/..".repeat(COUNT) + "/c"));
    }
}
