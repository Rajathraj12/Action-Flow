package com.actionflow.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduledMessageReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_SCHEDULED_ID = "extra_scheduled_message_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getStringExtra(EXTRA_SCHEDULED_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScheduledMessageScheduler.deliverScheduledMessage(context.applicationContext, messageId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
