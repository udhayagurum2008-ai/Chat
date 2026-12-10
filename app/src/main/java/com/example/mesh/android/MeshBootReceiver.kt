package com.example.mesh.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.prefs.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Resumes Campus Mesh after reboot if enabled. On Android 14+ where starting a
 * connectedDevice foreground service from BOOT_COMPLETED may be restricted by the OS,
 * gracefully posts a "Tap to resume Campus Mesh" notification instead.
 */
class MeshBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(context.applicationContext).userPrefsFlow.first()
                if (prefs.onboardingCompleted && prefs.liveMeshEnabled && prefs.resumeOnBoot) {
                    val started = MeshForegroundService.startSafely(context.applicationContext)
                    if (!started) {
                        MeshForegroundService.postTapToResumeNotification(context.applicationContext)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
