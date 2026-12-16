package com.mhrahmankwoshik.passwd.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.mhrahmankwoshik.passwd.termux.PassError

object TermuxUtils {
    const val PACKAGE_TERMUX = "com.termux"
    const val PERMISSION_RUN_COMMAND = "com.termux.permission.RUN_COMMAND"
    const val INSTALL_COMMAND = "pkg install -y pass"
    const val ALLOW_EXTERNAL_APPS_COMMAND = PassError.ALLOW_EXTERNAL_APPS_COMMAND
    const val FDROID_TERMUX_URL = "https://f-droid.org/packages/com.termux/"

    fun isTermuxInstalled(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(PACKAGE_TERMUX, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(PACKAGE_TERMUX, 0)
        }
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun hasRunCommandPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION_RUN_COMMAND) == PackageManager.PERMISSION_GRANTED

    fun openAppPermissionSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            Toast.makeText(
                context,
                "Permissions → Additional permissions → Run commands in Termux environment → Allow",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open settings: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /** Opens Termux, or its F-Droid page (in the browser, not in Passwd) when it isn't installed. */
    fun openOrInstallTermux(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(PACKAGE_TERMUX)
        val intent = launch ?: Intent(Intent.ACTION_VIEW, Uri.parse(FDROID_TERMUX_URL))
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open Termux: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
