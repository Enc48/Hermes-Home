package com.example.data.hermes

import android.Manifest
import android.app.*
import android.content.pm.PackageManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class ChatReplyService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lease: PowerManager.WakeLock? = null
    private var waiter: Job? = null
    private var promoted = false
    private var lastStart = 0

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        val running = ChatReplies.shared.running
        // Android still requires foreground promotion when a reply beats service startup.
        // Reuse the current result silently or immediately remove a neutral status.
        val late = running.value == null
        val manager = getSystemService(NotificationManager::class.java)
        val result = if (late && unreadSession != null) runCatching {
            manager.activeNotifications.firstOrNull {
                it.id == ID && it.tag == null && it.notification.flags and Notification.FLAG_ONGOING_EVENT == 0
            }?.notification?.clone()?.apply { this.flags = this.flags or Notification.FLAG_ONLY_ALERT_ONCE }
        }.getOrNull() else null
        try {
            val status = result?.clone() ?: notification(this, actionNeeded = needsInput(running.value), idle = late)
            ServiceCompat.startForeground(this, ID, status,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
            if (late) {
                stopForeground(if (result == null) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
                if (result != null && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                    manager.notify(ID, result)
                }
                stopSelfResult(startId)
                return START_NOT_STICKY
            }
            lastAction = needsInput(running.value)
            promoted = true
            owner = this
        } catch (_: RuntimeException) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        waiter?.cancel()
        waiter = scope.launch {
            launch {
                running.collectLatest { turn ->
                    if (turn == null) return@collectLatest
                    val needsAction = turn.checks?.review?.map { it != null }
                        ?: turn.progress?.state?.map { it.approval != null || it.question != null || it.needsReview }
                    if (needsAction == null) updateProgress(false)
                    else needsAction.distinctUntilChanged().collect { needed ->
                            if (running.value === turn && owner === this@ChatReplyService) updateProgress(needed)
                        }
                }
            }
            val lock = lease ?: (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:chat").also {
                    it.setReferenceCounted(false)
                    lease = it
                }
            while (running.value != null) {
                lock.acquire(240_000L)
                withTimeoutOrNull(180_000L) { running.first { it == null } }
            }
        }
        return START_NOT_STICKY
    }

    private var lastAction = false
    private fun updateProgress(needed: Boolean) {
        if (lastAction == needed) return
        lastAction = needed
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        runCatching { getSystemService(NotificationManager::class.java).notify(ID, notification(this, actionNeeded = needed)) }
    }

    private fun releaseTransfer() {
        waiter?.cancel()
        waiter = null
        lease?.let { if (it.isHeld) it.release() }
        if (owner === this) owner = null
        if (promoted) {
            stopForeground(STOP_FOREGROUND_DETACH)
            promoted = false
        }
        stopSelfResult(lastStart)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        ChatReplies.shared.running.value?.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        lease?.let { if (it.isHeld) it.release() }
        if (owner === this) owner = null
        if (promoted) stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    internal companion object {
        const val OPEN = "com.example.OPEN_HERMES_CHAT"
        const val ID = 7410
        private const val CHANNEL = "chat_reply"
        // All transitions run on Main. Session IDs stay in memory, never in a notification.
        private var owner: ChatReplyService? = null
        private var unreadSession: String? = null
        private fun needsInput(turn: PendingReply?) = turn?.checks?.review?.value != null || turn?.progress?.state?.value?.let {
            it.approval != null || it.question != null || it.needsReview
        } == true

        fun begin(context: Context) {
            unreadSession = null
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.cancel(ID + 1)
            manager.cancel(ID)
        }

        fun finished(context: Context, session: String, success: Boolean?, actionNeeded: Boolean = false) {
            if (ChatReplies.shared.running.value != null) return
            owner?.releaseTransfer()
            unreadSession = session.takeIf { success != null }
            val manager = context.getSystemService(NotificationManager::class.java)
            // A muted or disabled result channel must not leave the previous progress item behind.
            manager.cancel(ID)
            if (success != null) runCatching { ready(context, success, actionNeeded) }.onFailure { manager.cancel(ID) }
        }

        fun opened(context: Context, session: String? = null) {
            if (session != null && unreadSession != null && unreadSession != session) return
            unreadSession = null
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.cancel(ID + 1)
            if (ChatReplies.shared.running.value == null) manager.cancel(ID)
        }

        fun protect(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, ChatReplyService::class.java))
            } catch (_: IllegalStateException) { /* App may have just lost foreground eligibility. */ }
            catch (_: SecurityException) { /* Keep the current transfer, never enqueue a retry. */ }
        }

        fun ready(context: Context, success: Boolean = true, actionNeeded: Boolean = false) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                context.getSystemService(NotificationManager::class.java).notify(ID, notification(context, complete = true, success = success, actionNeeded = actionNeeded))
            } else context.getSystemService(NotificationManager::class.java).cancel(ID)
        }

        fun notification(context: Context, complete: Boolean = false, success: Boolean = true, actionNeeded: Boolean = false, idle: Boolean = false): Notification {
            val localized = AppLanguage.context(context)
            val channel = if (complete) "chat_reply_result" else CHANNEL
            if (Build.VERSION.SDK_INT >= 26) context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(channel, localized.getString(
                    if (complete) R.string.chat_reply_results else R.string.chat_reply_channel),
                    if (complete) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(context, ID, Intent(context, MainActivity::class.java)
                .setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return NotificationCompat.Builder(context, channel)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle(localized.getString(when {
                    idle -> R.string.chat_reply_channel
                    actionNeeded -> R.string.chat_reply_input
                    !complete -> R.string.chat_reply_title
                    success -> R.string.chat_reply_ready
                    else -> R.string.chat_reply_failed
                }))
                .setContentText(localized.getString(if (complete || idle) R.string.chat_reply_read else R.string.chat_reply_open))
                .setContentIntent(open).setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setSilent(!complete).setOnlyAlertOnce(!complete).setOngoing(!complete).setAutoCancel(complete).build()
        }
    }
}
