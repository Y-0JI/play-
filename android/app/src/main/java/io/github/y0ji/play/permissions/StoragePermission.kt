package io.github.y0ji.play.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

object StoragePermission {
    fun hasAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun requestIntent(context: Context): Intent {
        val appIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return if (appIntent.resolveActivity(context.packageManager) != null) {
            appIntent
        } else {
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        }
    }

    fun storageRoots(context: Context): List<String> {
        val paths = mutableListOf<String>()
        Environment.getExternalStorageDirectory()?.let { paths.add(it.absolutePath) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val storageManager =
                context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            storageManager?.storageVolumes?.forEach { volume ->
                if (volume.state == Environment.MEDIA_MOUNTED) {
                    volume.directory?.absolutePath?.let { paths.add(it) }
                }
            }
        }

        return Roots.dedupe(paths).filter { File(it).canRead() }
    }
}
