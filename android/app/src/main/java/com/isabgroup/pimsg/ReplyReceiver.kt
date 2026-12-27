package com.isabgroup.pimsg

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.isabgroup.pimsg.data.Api
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

const val REPLY_KEY = "pimsg_reply"

/** Envia a resposta escrita na própria notificação. */
class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val conversationId = intent.getStringExtra("conversation_id") ?: return
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY_KEY)?.toString()?.trim()
        if (text.isNullOrEmpty()) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val sent = runCatching {
                withTimeout(9_000L) {
                    Api.post("/v1/chats/$conversationId/messages", JSONObject().put("kind", "text").put("body", text))
                }
            }.isSuccess
            if (sent) runCatching { withTimeout(3_000L) { Api.post("/v1/chats/$conversationId/read", JSONObject()) } }

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val id = conversationId.hashCode()
            manager.activeNotifications.firstOrNull { it.id == id }?.notification?.let { current ->
                val old = current.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.toList().orEmpty()
                val line = if (sent) "Tu: $text" else "Não enviada. Toca para abrir a conversa."
                // Reaproveita a notificação (mantém o botão Responder) e fecha o indicador de envio.
                val updated = Notification.Builder.recoverBuilder(context, current)
                    .setContentText(line)
                    .setStyle(Notification.InboxStyle().also { s -> (old + line).takeLast(6).forEach { s.addLine(it) } })
                    .setOnlyAlertOnce(true)
                    .build()
                manager.notify(id, updated)
            }
            pending.finish()
        }
    }
}
