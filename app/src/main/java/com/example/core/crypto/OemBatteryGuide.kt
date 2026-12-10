package com.example.core.crypto

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

data class BatteryTip(
    val brandDisplay: String,
    val steps: String,
)

object OemBatteryGuide {

    fun tipForCurrentDevice(): BatteryTip {
        val raw = Build.MANUFACTURER.orEmpty().trim()
        val lower = raw.lowercase()
        return when {
            lower.contains("samsung") -> BatteryTip(
                brandDisplay = "Samsung",
                steps = "Open App info → Battery → select Unrestricted, and remove Campus Mesh from Sleeping apps in Device Care.",
            )
            lower.contains("xiaomi") || lower.contains("redmi") || lower.contains("poco") -> BatteryTip(
                brandDisplay = "Xiaomi / Redmi",
                steps = "Enable Autostart in App info, set Battery saver to No restrictions, and lock Campus Mesh in Recents.",
            )
            lower.contains("vivo") || lower.contains("iqoo") -> BatteryTip(
                brandDisplay = "Vivo",
                steps = "Open Battery → Background power consumption management → allow High background power usage for Campus Mesh.",
            )
            lower.contains("oppo") || lower.contains("realme") -> BatteryTip(
                brandDisplay = if (lower.contains("realme")) "Realme" else "Oppo",
                steps = "Open App info → Battery usage → enable Allow background activity and Allow auto-launch.",
            )
            lower.contains("oneplus") -> BatteryTip(
                brandDisplay = "OnePlus",
                steps = "Open App info → Battery usage → turn on Allow background activity and disable Optimize battery use.",
            )
            else -> BatteryTip(
                brandDisplay = raw.ifBlank { "Android" },
                steps = "Open App info → Battery → set to Unrestricted so the mesh service stays reachable in your pocket.",
            )
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
