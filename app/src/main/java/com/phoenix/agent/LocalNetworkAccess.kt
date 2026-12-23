// SPDX-License-Identifier: Apache-2.0

package com.phoenix.agent

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Whether Android lets this app reach devices on the local network.
 *
 * From Android 17 (API 37) that takes the runtime permission
 * `ACCESS_LOCAL_NETWORK`. Without it the system drops the traffic, so a
 * connection attempt times out as if the broker or Core were unreachable.
 * Earlier versions have no such permission, and `INTERNET` is enough.
 */
object LocalNetworkAccess {

    /** `Build.VERSION_CODES` value of Android 17, the first version to enforce the permission. */
    private const val API_ANDROID_17 = 37

    const val PERMISSION = Manifest.permission.ACCESS_LOCAL_NETWORK

    fun isAllowed(context: Context): Boolean =
        isAllowed(Build.VERSION.SDK_INT) {
            // Not Context.checkSelfPermission, which does not exist before API 23.
            context.packageManager.checkPermission(PERMISSION, context.packageName) ==
                PackageManager.PERMISSION_GRANTED
        }

    /** [isGranted] is asked only on versions that know the permission. */
    internal fun isAllowed(sdkInt: Int, isGranted: () -> Boolean): Boolean =
        sdkInt < API_ANDROID_17 || isGranted()
}
