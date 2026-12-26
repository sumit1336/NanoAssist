package com.nanoassist.app.hardware

import android.Manifest
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.nanoassist.app.model.AppSearchResult
import com.nanoassist.app.model.ContactSearchResult
import com.nanoassist.app.model.FileSearchResult
import com.nanoassist.app.model.SystemSettingTarget
import java.net.URLEncoder

/**
 * Offline-first search across installed apps, contacts, and MediaStore files,
 * plus safe intent launchers for web search, settings, dialing, timers, and alarms.
 */
class DeviceSearchController(private val context: Context) {

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun hasMediaPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredMediaPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun searchApps(query: String, limit: Int = 8): List<AppSearchResult> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val normalized = query.trim().lowercase()

        val resolveInfos = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }

        return resolveInfos
            .map { info ->
                AppSearchResult(
                    label = info.loadLabel(pm).toString().ifBlank { info.activityInfo.packageName },
                    packageName = info.activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .filter { app ->
                normalized.isEmpty() ||
                    app.label.lowercase().contains(normalized) ||
                    app.packageName.lowercase().contains(normalized)
            }
            .sortedWith(
                compareByDescending<AppSearchResult> { normalized.isNotEmpty() && it.label.lowercase().startsWith(normalized) }
                    .thenBy { it.label.lowercase() }
            )
            .take(limit)
    }

    fun launchApp(packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun searchContacts(query: String, limit: Int = 8): List<ContactSearchResult> {
        if (!hasContactsPermission()) return emptyList()
        val normalized = query.trim()
        val results = mutableListOf<ContactSearchResult>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = if (normalized.isNotEmpty()) {
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR " +
                "${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
        } else null
        val selectionArgs = if (normalized.isNotEmpty()) {
            arrayOf("%$normalized%", "%$normalized%")
        } else null
        val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"

        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val phoneCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val seen = mutableSetOf<String>()
                while (cursor.moveToNext() && results.size < limit) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val phone = if (phoneCol >= 0) cursor.getString(phoneCol).orEmpty() else ""
                    val key = "$name|${phone.filter { it.isDigit() }}"
                    if (name.isNotBlank() && phone.isNotBlank() && seen.add(key)) {
                        results.add(ContactSearchResult(name = name, phoneNumber = phone))
                    }
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return results
    }

    fun dialNumber(phoneNumber: String): Boolean {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phoneNumber)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun smsNumber(phoneNumber: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phoneNumber)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun searchFiles(query: String, limit: Int = 10): List<FileSearchResult> {
        val normalized = query.trim()
        val results = mutableListOf<FileSearchResult>()

        val sources = listOf(
            Triple(MediaStore.Files.getContentUri("external"), "File", MediaStore.Files.FileColumns.DISPLAY_NAME),
            Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "Photo", MediaStore.MediaColumns.DISPLAY_NAME),
            Triple(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "Audio", MediaStore.MediaColumns.DISPLAY_NAME),
            Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Video", MediaStore.MediaColumns.DISPLAY_NAME)
        )

        val seenUris = mutableSetOf<String>()
        for ((uri, category, nameColumn) in sources) {
            if (results.size >= limit) break
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                nameColumn,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.SIZE
            )
            val selection = if (normalized.isNotEmpty()) "$nameColumn LIKE ?" else null
            val selectionArgs = if (normalized.isNotEmpty()) arrayOf("%$normalized%") else null
            val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"

            try {
                context.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val dispCol = cursor.getColumnIndex(nameColumn)
                    val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)

                    while (cursor.moveToNext() && results.size < limit) {
                        val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                        val name = if (dispCol >= 0) cursor.getString(dispCol).orEmpty() else continue
                        val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty().ifBlank { "*/*" } else "*/*"
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        val itemUri = ContentUris.withAppendedId(uri, id).toString()
                        if (name.isNotBlank() && seenUris.add(itemUri)) {
                            results.add(
                                FileSearchResult(
                                    name = name,
                                    mimeType = mime,
                                    sizeBytes = size,
                                    contentUri = itemUri,
                                    category = category
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Continue querying other collections if one is restricted
            }
        }
        return results
    }

    fun openFile(file: FileSearchResult): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(file.contentUri), file.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openWebSearch(query: String): Boolean {
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(webSearchIntent)
            true
        } catch (_: ActivityNotFoundException) {
            val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=$encoded")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(browserIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun openSystemSetting(target: SystemSettingTarget): Boolean {
        val intent = Intent(target.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            val fallback = Intent(android.provider.Settings.ACTION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun startTimer(seconds: Int, label: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
