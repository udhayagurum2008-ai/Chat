package com.example.mesh.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

data class OemBatteryGuideInfo(
    val brandTitle: String,
    val summary: String,
    val steps: List<String>,
)

object OemBatteryGuide {

    fun forCurrentDevice(manufacturer: String = Build.MANUFACTURER.orEmpty()): OemBatteryGuideInfo {
        val m = manufacturer.trim().lowercase()
        return when {
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> OemBatteryGuideInfo(
                brandTitle = "Xiaomi / Redmi / POCO (MIUI & HyperOS)",
                summary = "HyperOS & MIUI aggressively pause background Bluetooth scans unless set to No restrictions.",
                steps = listOf(
                    "Open App Info → Battery saver → choose \"No restrictions\".",
                    "Enable \"Autostart\" so the mesh radio can wake after reboot.",
                    "In Recents, long-press Campus Mesh and tap the Lock icon to keep the service alive.",
                ),
            )
            m.contains("samsung") -> OemBatteryGuideInfo(
                brandTitle = "Samsung Galaxy (One UI)",
                summary = "One UI puts idle apps into Deep Sleep, which stops store-and-forward relaying.",
                steps = listOf(
                    "Open App Info → Battery → select \"Unrestricted\".",
                    "In Settings → Battery → Background usage limits → add Campus Mesh to \"Never auto sleeping apps\".",
                ),
            )
            m.contains("oneplus") || m.contains("oppo") || m.contains("realme") -> OemBatteryGuideInfo(
                brandTitle = "OnePlus / OPPO / realme (OxygenOS & ColorOS)",
                summary = "OxygenOS & ColorOS limit background Bluetooth activity unless background activity is allowed.",
                steps = listOf(
                    "Open App Info → Battery usage → enable \"Allow background activity\".",
                    "Enable \"Allow auto-launch\" if listed in App Management.",
                ),
            )
            m.contains("vivo") || m.contains("iqoo") -> OemBatteryGuideInfo(
                brandTitle = "vivo / iQOO (Funtouch OS)",
                summary = "Funtouch OS needs high background power usage enabled for continuous BLE mesh links.",
                steps = listOf(
                    "Open App Info → Battery → select \"Unrestricted\" or \"High background power consumption\".",
                    "In iManager → App manager → Autostart → enable Campus Mesh.",
                ),
            )
            m.contains("huawei") || m.contains("honor") -> OemBatteryGuideInfo(
                brandTitle = "Huawei / Honor (EMUI & MagicOS)",
                summary = "Switch App launch to manual management so background mesh connections stay open.",
                steps = listOf(
                    "Open Settings → Battery → App launch → find Campus Mesh.",
                    "Turn off \"Manage automatically\" and enable Auto-launch, Secondary launch, and Run in background.",
                ),
            )
            else -> OemBatteryGuideInfo(
                brandTitle = "${manufacturer.ifBlank { "Android" }} (Standard Android)",
                summary = "Allow unrestricted battery use so Bluetooth & Wi-Fi Direct store-and-forward stays reliable in your pocket.",
                steps = listOf(
                    "Open App Info → App battery usage → choose \"Unrestricted\".",
                    "Keep the quiet \"Campus Mesh active\" notification enabled so Android never kills the relay service.",
                ),
            )
        }
    }

    fun openBatterySettings(context: Context) {
        val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(batteryIntent) }.isSuccess
        if (!opened) {
            openAppDetailsSettings(context)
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
