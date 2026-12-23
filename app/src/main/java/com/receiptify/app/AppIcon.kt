package com.receiptify.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** The home screen icon in the theme's colours. Each colour is an entry in the manifest, and only one is on. */
object AppIcon {
    private val all = listOf("light", "dark", "pink", "coastal")

    /** Shows the icon of [theme]; "system" keeps the light one, as swapping icons day and night would keep dropping it from the home screen. Does nothing when it's already shown. */
    fun show(context: Context, theme: String) {
        val want = if (theme in all) theme else "light"
        val packages = context.packageManager
        fun name(icon: String) = ComponentName(context.packageName, "com.receiptify.app.Icon" + icon.replaceFirstChar(Char::uppercase))
        fun on(icon: String) = when (packages.getComponentEnabledSetting(name(icon))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == "light"
            else -> false
        }
        fun set(icon: String, on: Boolean) = packages.setComponentEnabledSetting(
            name(icon), if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
        )
        // The new one first, so there's never a moment without any.
        runCatching {
            if (!on(want)) set(want, true)
            all.filter { it != want && on(it) }.forEach { set(it, false) }
        }
    }
}
