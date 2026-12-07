package com.fortechz.apexdrive.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts trip logging when the head unit powers on, so nothing has to be tapped. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON" -> TrackingService.start(context)
        }
    }
}
