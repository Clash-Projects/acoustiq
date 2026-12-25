package com.clashprojects.acoustiq.playback

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process

private const val CAR_APP = "com.google.android.projection.gearhead"

/**
 * Whether an app may read the library through the media browser. Without this, any installed app could
 * list the user's music without asking for the permission to. Android passes a verified name and uid.
 */
fun Context.isTrustedMediaClient(packageName: String, uid: Int): Boolean {
    if (uid == Process.myUid() || uid == Process.SYSTEM_UID) return true
    // Before Android 10 the car app came from the store instead of with the system.
    if (packageName == CAR_APP) return true
    val app = try {
        packageManager.getApplicationInfo(packageName, 0)
    } catch (_: PackageManager.NameNotFoundException) {
        return false
    }
    return app.uid == uid && app.flags and ApplicationInfo.FLAG_SYSTEM != 0
}
