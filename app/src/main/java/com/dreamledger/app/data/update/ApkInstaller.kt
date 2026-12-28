package com.dreamledger.app.data.update

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.dreamledger.app.core.logging.DreamLogger
import java.io.File

enum class ApkInstallLaunchResult {
    LAUNCHED,
    NEEDS_UNKNOWN_SOURCES_PERMISSION,
    FAILED
}

object ApkInstaller {

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun openUnknownSourcesSettings(context: Context): Boolean = runCatching {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            "package:${context.packageName}".toUri()
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.onFailure { err ->
        DreamLogger.w("Update", "Failed to open unknown app sources settings", err)
    }.getOrDefault(false)

    fun launchSystemInstaller(context: Context, apkFile: File): ApkInstallLaunchResult {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            DreamLogger.w("Update", "APK file missing when launching installer")
            return ApkInstallLaunchResult.FAILED
        }
        if (!canInstallPackages(context)) {
            return ApkInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION
        }

        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            DreamLogger.i("Update", "Launched system package installer for ${apkFile.name}", alwaysRecord = true)
            ApkInstallLaunchResult.LAUNCHED
        }.onFailure { err ->
            DreamLogger.e("Update", "Failed to launch system package installer", err)
        }.getOrDefault(ApkInstallLaunchResult.FAILED)
    }
}
