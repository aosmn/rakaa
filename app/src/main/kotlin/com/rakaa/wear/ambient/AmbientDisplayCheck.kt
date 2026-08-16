package com.rakaa.wear.ambient

import android.content.Context
import android.provider.Settings

/**
 * Best-effort read of the watch's system-level Always-On Display setting
 * (m4-06). `ambient_enabled` is **not** a documented, stable AndroidX/framework
 * constant — it's an undocumented Wear-OS-internal `Settings.Global` key,
 * verified only against this project's one real test device (Samsung Galaxy
 * Watch, `SM-R900`). It may not exist, or may mean something different, on
 * other OEMs' Wear OS builds — the same device-fragmentation risk `PLAN.md`
 * §6 already carries for this whole project, not a new one.
 *
 * Deliberately fails open: a missing key or unreadable value is treated as
 * "enabled" (default `1`), so an OEM that doesn't use this key never gets
 * wrongly nagged — silence is the safe failure mode here, not a false
 * warning.
 */
object AmbientDisplayCheck {
    private const val SETTING_KEY = "ambient_enabled"

    fun isEnabled(context: Context): Boolean = Settings.Global.getInt(context.contentResolver, SETTING_KEY, 1) != 0
}
