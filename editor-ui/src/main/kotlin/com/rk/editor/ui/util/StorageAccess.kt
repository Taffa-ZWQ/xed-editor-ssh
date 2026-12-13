package com.rk.editor.ui.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * Helpers around the "all files access" permission that lets the editor browse shared storage.
 *
 * Android 11 replaced the storage runtime permission with a special app access, so granting it always goes through a
 * system settings screen rather than a dialog.
 */
public object StorageAccess {
    /** True when the app may read and write arbitrary folders on shared storage. */
    public fun hasAllFilesAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    /** Opens the system screen where the user can grant [hasAllFilesAccess]. */
    public fun requestAllFilesAccess(context: Context): Unit {
        val intent =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.fromParts("package", context.packageName, null),
                )
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            }

        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Directory browsing starts here; it is where user-visible folders live. */
    @Suppress("DEPRECATION")
    public fun sharedStorageRoot(): String = Environment.getExternalStorageDirectory().absolutePath
}
