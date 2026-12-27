package com.isabgroup.pimsg

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.isabgroup.pimsg.data.Push
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Conversa visível no ecrã neste momento. */
object ActiveChat {
    @Volatile var id: String? = null
}

class PiMsgMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        if (FirebaseAuth.getInstance().currentUser == null) return
        CoroutineScope(Dispatchers.IO).launch { runCatching { Push.register(applicationContext) } }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        sendBroadcast(
            Intent("com.isabgroup.pimsg.MESSAGE_RECEIVED")
                .setPackage(packageName)
                .putExtra("conversation_id", data["conversation_id"])
        )
        val title = data["title"] ?: return
        val conversationId = data["conversation_id"]
        if (conversationId != null && conversationId == ActiveChat.id) return
        val notificationId = (conversationId ?: title).hashCode()
        val body = data["body"] ?: ""

        val prefs = getSharedPreferences("pimsg_notifications", MODE_PRIVATE)
        if (!prefs.getBoolean("push_enabled", true)) return
        val popupEnabled = data["popup_enabled"]?.toBooleanStrictOrNull()
            ?: prefs.getBoolean("popup_enabled", true)
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel("messages", "Mensagens", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel("messages_silent", "Mensagens silenciosas", NotificationManager.IMPORTANCE_LOW))

        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (conversationId != null) {
            intent.putExtra("open_chat_id", conversationId)
                .putExtra("open_chat_title", data["chat_title"] ?: title)
                .putExtra("open_chat_other", data["other_id"])
                .putExtra("open_chat_invite", data["invite_code"])
        }
        val open = PendingIntent.getActivity(
            this, notificationId, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Junta as mensagens da mesma conversa numa só notificação.
        val previous = manager.activeNotifications.firstOrNull { it.id == notificationId }
            ?.notification?.extras?.getCharSequenceArray(android.app.Notification.EXTRA_TEXT_LINES)?.toList().orEmpty()
        val lines = (previous + body).takeLast(6)
        val style = NotificationCompat.InboxStyle()
        lines.forEach { style.addLine(it) }
        val replyAction = conversationId?.let { id ->
            val replyIntent = Intent(this, ReplyReceiver::class.java).putExtra("conversation_id", id)
            val replyPending = PendingIntent.getBroadcast(
                this, notificationId, replyIntent,
                // O Android precisa de escrever o texto no intent: tem de ser mutável.
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            NotificationCompat.Action.Builder(R.drawable.ic_stat_notification, "Responder", replyPending)
                .addRemoteInput(androidx.core.app.RemoteInput.Builder(REPLY_KEY).setLabel("Escreve uma mensagem").build())
                .build()
        }
        val notification = NotificationCompat.Builder(this, if (popupEnabled) "messages" else "messages_silent")
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(open)
            .apply { replyAction?.let { addAction(it) } }
            .build()
        try {
            NotificationManagerCompat.from(this).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // sem permissao de notificacoes
        }
    }
}
