package com.mcloudmusic.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

/**
 * Quark app handoff for one-tap QR confirmation, adapted from Tingyu
 * (MIT). Package visibility on Android 11+ is provided by the <queries>
 * entries in AndroidManifest.xml.
 */
object QuarkAppPackages {
    const val CLOUD_DRIVE = "com.quark.clouddrive"
    const val BROWSER = "com.quark.browser"
    val CANDIDATES: List<String> = listOf(CLOUD_DRIVE, BROWSER)

    fun preferred(installedPackages: Collection<String>): String? =
        CANDIDATES.firstOrNull { it in installedPackages }
}

fun findInstalledQuarkPackage(context: Context): String? {
    val packageManager = context.packageManager
    val installed = QuarkAppPackages.CANDIDATES.filter { packageName ->
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
    return QuarkAppPackages.preferred(installed)
}

fun openQuarkAppLogin(context: Context, qrContent: String, packageName: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(qrContent)).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        setPackage(packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}
