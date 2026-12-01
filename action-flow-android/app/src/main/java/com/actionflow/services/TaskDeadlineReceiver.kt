package com.actionflow.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlin.math.abs

class TaskDeadlineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(EXTRA_TASK_ID).orEmpty()
        val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty()
        val label = intent.getStringExtra(EXTRA_REMINDER_LABEL).orEmpty()
        val priority = intent.getStringExtra(EXTRA_TASK_PRIORITY).orEmpty()

        if (taskTitle.isBlank()) return

        val title = if (label.isNotBlank()) "Deadline Approaching ($label)" else "Task Deadline Approaching"
        val body = buildString {
            append(taskTitle)
            if (priority.isNotBlank()) {
                append(" • Priority: ")
                append(priority.uppercase())
            }
        }

        Log.d("ActionFlowDeadline", "Firing deadline reminder for task=$taskId ($label): $taskTitle")

        NotificationHelper.showNotification(
            context = context.applicationContext,
            title = title,
            body = body,
            destinationType = "task",
            destinationId = taskId.ifBlank { null },
            explicitNotificationId = abs("deadline_${taskId}_$label".hashCode()),
        )
    }

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_REMINDER_LABEL = "extra_reminder_label"
        const val EXTRA_TASK_PRIORITY = "extra_task_priority"
    }
}
