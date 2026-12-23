// SPDX-License-Identifier: Apache-2.0

package com.phoenix.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkAccessTest {

    @Test
    fun versionsBeforeAndroid17NeverAskForThePermission() {
        for (sdkInt in 21..36) {
            assertTrue(
                "API $sdkInt",
                LocalNetworkAccess.isAllowed(sdkInt) { throw AssertionError("checked on API $sdkInt") }
            )
        }
    }

    @Test
    fun android17AndLaterNeedThePermission() {
        for (sdkInt in listOf(37, 38)) {
            assertFalse("API $sdkInt", LocalNetworkAccess.isAllowed(sdkInt) { false })
            assertTrue("API $sdkInt", LocalNetworkAccess.isAllowed(sdkInt) { true })
        }
    }
}
