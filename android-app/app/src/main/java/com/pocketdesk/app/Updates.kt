package com.pocketdesk.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

const val DOWNLOAD_PAGE = "https://github.com/Hridoy75754/PocketDesk/releases/latest"
private const val LATEST = "https://api.github.com/repos/Hridoy75754/PocketDesk/releases/latest"

/** Compares dotted versions numerically, so 0.10.0 is newer than 0.9.0. */
fun isNewer(candidate: String, installed: String): Boolean {
    fun parts(v: String) = v.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
    val a = parts(candidate)
    val b = parts(installed)
    for (i in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}

fun downloadPage() = Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD_PAGE))

/** Returns the newer version name, or null. Blocking; call off the main thread. */
fun findUpdate(context: Context): String? = runCatching {
    val installed = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: return null
    val http = URL(LATEST).openConnection() as HttpURLConnection
    http.connectTimeout = 5000
    http.readTimeout = 5000
    val tag = try {
        JSONObject(http.inputStream.bufferedReader().readText()).getString("tag_name")
    } finally {
        http.disconnect()
    }
    tag.removePrefix("v").takeIf { isNewer(it, installed) }
}.getOrNull()

/** One notification per new version. Does nothing without permission. */
fun notifyUpdate(context: Context, version: String) {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return
    val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    if (prefs.getString("notified", null) == version) return

    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel("updates", "Updates", NotificationManager.IMPORTANCE_DEFAULT))
    val open = PendingIntent.getActivity(context, 0, downloadPage(), PendingIntent.FLAG_IMMUTABLE)
    manager.notify(
        1,
        Notification.Builder(context, "updates")
            .setSmallIcon(R.drawable.ic_update)
            .setContentTitle("PocketDesk $version এসেছে")
            .setContentText("ডাউনলোড করতে চাপুন")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build(),
    )
    prefs.edit().putString("notified", version).apply()
}
