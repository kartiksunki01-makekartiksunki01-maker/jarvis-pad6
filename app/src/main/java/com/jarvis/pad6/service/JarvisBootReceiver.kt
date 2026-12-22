package com.jarvis.pad6.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.jarvis.pad6.JarvisApp

class JarvisBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val container = (context.applicationContext as? JarvisApp)?.container ?: return
            if (container.settings.startOnBoot && container.settings.alwaysOnEnabled) {
                val serviceIntent = Intent(context, JarvisForegroundService::class.java).apply {
                    this.action = JarvisForegroundService.ACTION_START
                }
                runCatching {
                    ContextCompat.startForegroundService(context, serviceIntent)
                    container.database.addLog("BOOT", "Auto-started JARVIS always-on service after reboot.")
                }
            }
        }
    }
}
