package com.isabgroup.pimsg.chat

import android.content.ContentResolver
import android.media.MediaMetadataRetriever
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isabgroup.pimsg.data.Api
import com.google.firebase.auth.FirebaseAuth
import com.isabgroup.pimsg.data.ApiException
import com.isabgroup.pimsg.data.PiMsgMedia
import com.isabgroup.pimsg.ui.PiI18n
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Message(
    val id: String,
    val senderId: String,
    val kind: String,
    val body: String?,
    val mediaId: String?,
    val createdAt: Long,
    val expiresAt: Long? = null,
    val pending: Boolean = false,
    val translatedBody: String? = null,
    val failed: Boolean = false,
    val readByPeer: Boolean = false,
)

data class GroupReader(val id: String, val name: String, val avatarKey: String?, val lastReadAt: Long)

data class ChatState(
    val members: List<GroupReader> = emptyList(),
    val messages: List<Message> = emptyList(),
    val myId: String? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: String? = null,
    val typingName: String? = null,
    val mediaRevision: Int = 0,
    val receivingMedia: Boolean = false,
    val voiceSending: Boolean = false,
)

private const val MAX_MEDIA = 50L * 1024 * 1024

private fun JSONObject.str(key: String): String? = if (!has(key) || isNull(key)) null else getString(key)

class ChatViewModel(context: Context, private val convId: String) : ViewModel() {
    private val appContext = context.applicationContext
    private val local = LocalChatStore(appContext)
    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()
    val images = mutableStateMapOf<String, Bitmap>()
    val videoThumbnails = mutableStateMapOf<String, Bitmap>()
    private var lastNewestId: String? = null
    private var syncing = false
    private var refreshing = false
    private var refreshAgain = false
    private var identityVerified = false
    private var verifiedFirebaseUid: String? = FirebaseAuth.getInstance().currentUser?.uid
    private val mediaInFlight = mutableSetOf<String>()
    private val voiceRetryFiles = mutableMapOf<String, File>()
    private val voiceRetryDurations = mutableMapOf<String, Long>()
    private var typingActive = false
    private var lastTypingPingAt = 0L
    private val translationCache = mutableMapOf<String, String?>()
    private val translationInFlight = mutableSetOf<String>()
    private fun translationQuotaBlockedToday(): Boolean {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return appContext.getSharedPreferences("pimsg_translation", Context.MODE_PRIVATE).getString("blocked_day", null) == today
    }

    init {
        // O histórico aparece imediatamente, mesmo sem rede.
        val savedMyId = appContext.getSharedPreferences("pimsg_local", Context.MODE_PRIVATE).getString("my_id", null)
        _state.update { it.copy(messages = local.read(convId), myId = savedMyId, loading = false) }
    }

    suspend fun refresh() {
        if (refreshing) {
            refreshAgain = true
            return
        }
        refreshing = true
        try {
        // Sempre mantém a cópia local visível se a rede falhar.
        _state.update { it.copy(messages = withLocalVoice(local.read(convId), it.messages)) }
        try {
            val activeFirebaseUid = FirebaseAuth.getInstance().currentUser?.uid
            if (!identityVerified || activeFirebaseUid != verifiedFirebaseUid) {
                val me = runCatching { Api.get("/v1/me") }.getOrNull()
                if (me != null) {
                    val currentUserId = me.getString("id")
                    appContext.getSharedPreferences("pimsg_local", Context.MODE_PRIVATE).edit().putString("my_id", currentUserId).apply()
                    _state.update { it.copy(myId = currentUserId) }
                    verifiedFirebaseUid = activeFirebaseUid
                    identityVerified = true
                } else if (_state.value.myId == null || activeFirebaseUid != verifiedFirebaseUid) {
                    // Sem identidade guardada não dá para sincronizar; com ela, segue offline-first.
                    throw ApiException(0, "identidade indisponivel")
                }
            }
            syncPending()
            val response = Api.get("/v1/chats/$convId/messages?limit=100")
            val membersJson = response.optJSONArray("members")
            val members = (0 until (membersJson?.length() ?: 0)).map {
                val o = membersJson!!.getJSONObject(it)
                GroupReader(o.getString("id"), o.optString("name"), o.str("avatar_key"), o.optLong("last_read_at"))
            }
            _state.update { it.copy(members = members) }
            val arr = response.getJSONArray("messages")
            val serverMessages = (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val messageId = o.getString("id")
                if (local.isHidden(convId, messageId)) return@mapNotNull null
                Message(messageId, o.getString("sender_id"), o.getString("kind"),
                    o.str("body"), o.str("media_id"), o.getLong("created_at"),
                    if (o.isNull("expires_at")) null else o.optLong("expires_at"),
                    readByPeer = o.optBoolean("read_by_peer"))
            }
            local.saveServer(convId, serverMessages)
            val mediaToReceive = serverMessages.filter { it.mediaId != null && !isMediaCached(it.mediaId) }.take(12)
            if (PiMsgMedia.shouldAutoDownload(appContext) && mediaToReceive.isNotEmpty()) {
                viewModelScope.launch {
                    _state.update { it.copy(receivingMedia = true) }
                    try {
                        mediaToReceive.forEach { message -> runCatching { downloadMedia(message) } }
                    } finally {
                        _state.update { it.copy(receivingMedia = false) }
                    }
                }
            }
            val combined = local.read(convId).sortedByDescending { it.createdAt }
            _state.update { it.copy(messages = withLocalVoice(combined, it.messages), loading = false) }
            val targetLanguage = PiI18n.language
            viewModelScope.launch {
                if (translationQuotaBlockedToday()) return@launch
                for (message in serverMessages.take(15)) {
                    if (message.senderId == _state.value.myId || message.kind != "text" || message.body.isNullOrBlank()) continue
                    val cacheKey = "${message.id}:$targetLanguage"
                    if (translationCache.containsKey(cacheKey) || !translationInFlight.add(cacheKey)) continue
                    try {
                        val response = Api.post("/v1/chats/$convId/messages/${message.id}/translate",
                            JSONObject().put("language", targetLanguage))
                        val translated = response.takeIf { it.optBoolean("translated") }
                            ?.optString("translation")?.takeIf { it.isNotBlank() }
                        translationCache[cacheKey] = translated
                        if (translated != null) {
                            _state.update { current ->
                                current.copy(messages = current.messages.map { item ->
                                    if (item.id == message.id) item.copy(translatedBody = translated) else item
                                })
                            }
                        }
                    } catch (error: Exception) {
                        // Ao esgotar as quatro traduções gratuitas, não repetir o pedido em cada sincronização.
                        if (error is ApiException && error.reason == "translation_daily_limit") {
                            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            appContext.getSharedPreferences("pimsg_translation", Context.MODE_PRIVATE).edit().putString("blocked_day", today).apply()
                            break
                        }
                    } finally {
                        translationInFlight.remove(cacheKey)
                    }
                }
            }
            val newest = serverMessages.firstOrNull()?.id
            if (newest != null && newest != lastNewestId) {
                lastNewestId = newest
                runCatching { Api.post("/v1/chats/$convId/read", JSONObject()) }
            }
        } catch (_: Exception) {
            _state.update { it.copy(messages = local.read(convId), loading = false) }
        }
        } finally {
            refreshing = false
            if (refreshAgain) {
                refreshAgain = false
                viewModelScope.launch { refresh() }
            }
        }
    }

    private suspend fun syncPending() {
        if (syncing) return
        syncing = true
        try {
            val sender = _state.value.myId ?: return
            for (message in local.pending(convId).sortedBy { it.createdAt }) {
                try {
                    val created = Api.post("/v1/chats/$convId/messages",
                        JSONObject().put("kind", "text").put("body", message.body.orEmpty()))
                    val sent = message.copy(id = created.optString("id").ifBlank { message.id }, pending = false)
                    local.markSent(message.id)
                    if (sent.id != message.id) local.saveServer(convId, listOf(sent))
                    _state.update { state ->
                        state.copy(messages = state.messages.map { if (it.id == message.id) sent else it }.distinctBy { it.id })
                    }
                } catch (e: Exception) {
                    if (e is ApiException && e.reason == "limit_link_replies") {
                        local.clearPending(convId)
                        _state.update { state ->
                            state.copy(
                                messages = state.messages.filterNot { it.pending },
                                error = errorText(e, upload = false),
                            )
                        }
                        break
                    } else {
                        // Mantém na fila para tentar novamente na próxima sincronização.
                        // Se foi o servidor a recusar, avisa a pessoa em vez de falhar em silêncio.
                        if (e is ApiException) _state.update { it.copy(error = errorText(e, upload = false)) }
                        break
                    }
                }
            }
        } finally {
            syncing = false
        }
    }

    private fun withLocalVoice(saved: List<Message>, current: List<Message>): List<Message> =
        (saved + current.filter { it.id.startsWith("voice-local-") }).sortedByDescending { it.createdAt }

    suspend fun refreshTyping() {
        val name = runCatching {
            val typing = Api.get("/v1/chats/$convId/typing").getJSONArray("typing")
            if (typing.length() > 0) typing.getJSONObject(0).optString("display_name").takeIf { it.isNotBlank() } else null
        }.getOrNull()
        _state.update { it.copy(typingName = name) }
    }

    fun setTyping(typing: Boolean) {
        val now = System.currentTimeMillis()
        if (typing) {
            if (typingActive && now - lastTypingPingAt < 2000L) return
            typingActive = true
            lastTypingPingAt = now
        } else {
            if (!typingActive) return
            typingActive = false
            lastTypingPingAt = 0L
        }
        viewModelScope.launch {
            runCatching {
                Api.post("/v1/chats/$convId/typing", JSONObject().put("typing", typing))
            }
        }
    }

    fun sendText(text: String) {
        setTyping(false)
        val body = text.trim()
        if (body.isEmpty()) return
        val message = Message(
            id = "local-" + java.util.UUID.randomUUID().toString(),
            senderId = _state.value.myId ?: "me",
            kind = "text",
            body = body,
            mediaId = null,
            createdAt = System.currentTimeMillis(),
            pending = true,
        )
        local.enqueue(convId, message)
        _state.update { it.copy(messages = (it.messages + message).sortedByDescending { m -> m.createdAt }, error = null) }
        viewModelScope.launch { refresh() }
    }

    // Os anexos são enviados quando há rede; mensagens de texto ficam em fila offline.
    fun sendMedia(cr: ContentResolver, uri: Uri, hint: String, caption: String? = null, onComplete: (() -> Unit)? = null) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                var mime = cr.getType(uri) ?: "application/octet-stream"
                var name: String? = null
                var size = -1L
                cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        name = c.getString(0)
                        if (!c.isNull(1)) size = c.getLong(1)
                    }
                }
                // Alguns fornecedores Android (Galeria, Documentos e nuvem) devolvem SIZE=-1.
                // Copiamos primeiro para cache e validamos o tamanho real, sem rejeitar esses URIs.
                if (size > MAX_MEDIA && !mime.startsWith("video/")) {
                    _state.update { it.copy(busy = false, error = "O ficheiro passa de 50 MB.") }
                    return@launch
                }
                // Vídeos: só seguem os primeiros 2 minutos.
                val video = if (mime.startsWith("video/")) com.isabgroup.pimsg.data.prepareVideo(appContext, uri) else null
                if (video != null) mime = "video/mp4"
                val staged = video ?: File(appContext.cacheDir, "pimsg_upload_${java.util.UUID.randomUUID()}")
                try {
                    if (video == null) {
                        cr.openInputStream(uri)?.use { input -> staged.outputStream().use { output -> input.copyTo(output) } }
                            ?: throw ApiException(400, "ficheiro ilegivel")
                    }
                    val actualSize = staged.length()
                    if (actualSize <= 0L) throw ApiException(400, "ficheiro vazio ou ilegivel")
                    if (actualSize > MAX_MEDIA) throw ApiException(413, "ficheiro invalido ou demasiado grande")
                    val mediaId = Api.upload({ FileInputStream(staged) }, actualSize, mime)
                    val cached = PiMsgMedia.storeFromFile(appContext, mediaId, mime, name ?: "ficheiro", staged)
                    if (mime.startsWith("image/")) {
                        BitmapFactory.decodeFile(cached.absolutePath)?.let { images[mediaId] = it }
                    }
                    _state.update { it.copy(mediaRevision = it.mediaRevision + 1) }
                    val kind = when {
                        hint == "music" -> "music"
                        mime.startsWith("image/") -> "image"
                        mime.startsWith("video/") -> "video"
                        mime.startsWith("audio/") -> "audio"
                        else -> "file"
                    }
                    val messageBody = if (kind == "image" || kind == "video") caption?.trim()?.take(500).orEmpty() else name ?: ""
                    Api.post("/v1/chats/$convId/messages", JSONObject().put("kind", kind)
                        .put("media_id", mediaId).put("body", messageBody))
                } finally {
                    staged.delete()
                }
                _state.update { it.copy(busy = false) }
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = errorText(e, upload = true)) }
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun sendMediaBatch(cr: ContentResolver, uris: List<Uri>, caption: String? = null) {
        viewModelScope.launch {
            for (uri in uris) {
                val completed = CompletableDeferred<Unit>()
                val mime = cr.getType(uri).orEmpty()
                sendMedia(cr, uri, if (mime.startsWith("audio/")) "music" else "file", onComplete = {
                    if (!completed.isCompleted) completed.complete(Unit)
                }, caption = caption)
                completed.await()
                if (_state.value.error != null) break
            }
        }
    }

    fun sendVoice(file: File, durationMs: Long) {
        if (!file.exists() || file.length() <= 0L || durationMs <= 0L) {
            Log.e("PiMsgVoice", "recording_validation_failed exists=${file.exists()} size=${file.length()} durationMs=$durationMs")
            file.delete()
            showError("Não foi possível gravar")
            return
        }
        val id = "voice-local-" + java.util.UUID.randomUUID().toString()
        voiceRetryFiles[id] = file
        voiceRetryDurations[id] = durationMs
        val pending = Message(
            id = id,
            senderId = _state.value.myId ?: "me",
            kind = "audio",
            body = durationMs.toString(),
            mediaId = null,
            createdAt = System.currentTimeMillis(),
            pending = true,
        )
        _state.update { it.copy(messages = (it.messages + pending).sortedByDescending { m -> m.createdAt }, error = null) }
        uploadVoice(id, file, durationMs)
    }

    fun retryVoice(messageId: String) {
        val file = voiceRetryFiles[messageId]
        if (file == null || !file.exists() || file.length() <= 0L) {
            Log.e("PiMsgVoice", "retry_file_missing messageId=$messageId")
            _state.update { state -> state.copy(messages = state.messages.filterNot { it.id == messageId }, error = "Não foi possível recuperar a gravação. Grava novamente.") }
            return
        }
        uploadVoice(messageId, file, voiceRetryDurations[messageId] ?: 1L)
    }

    private fun uploadVoice(messageId: String, file: File, durationMs: Long) {
        viewModelScope.launch {
            _state.update { state -> state.copy(voiceSending = true, error = null,
                messages = state.messages.map { if (it.id == messageId) it.copy(failed = false) else it }) }
            try {
                withTimeout(120_000L) {
                    if (!file.exists() || file.length() <= 0L) throw IllegalStateException("ficheiro de áudio vazio")
                    Log.i("PiMsgVoice", "send_started messageId=$messageId size=${file.length()} durationMs=$durationMs mime=audio/mp4")
                    val mediaId = Api.upload({ FileInputStream(file) }, file.length(), "audio/mp4", timeoutMillis = 120_000)
                    Log.i("PiMsgVoice", "upload_succeeded messageId=$messageId mediaId=$mediaId")
                    val cachedVoice = PiMsgMedia.storeFromFile(appContext, mediaId, "audio/mp4", "mensagem-de-voz.m4a", file)
                    Log.i("PiMsgVoice", "voice_saved mediaId=$mediaId size=${cachedVoice.length()} path=${cachedVoice.absolutePath}")
                    val created = Api.post("/v1/chats/$convId/messages", JSONObject()
                        .put("kind", "audio").put("media_id", mediaId).put("body", durationMs.toString()))
                    val serverMessageId = created.optString("id")
                    if (serverMessageId.isBlank()) throw IllegalStateException("servidor não devolveu o ID da mensagem")
                    Log.i("PiMsgVoice", "message_created messageId=$serverMessageId mediaId=$mediaId")
                    _state.update { state -> state.copy(messages = state.messages.map { item ->
                        if (item.id == messageId) item.copy(id = serverMessageId, mediaId = mediaId, body = durationMs.toString(), pending = false, failed = false) else item
                    }.distinctBy { it.id }.sortedByDescending { it.createdAt }) }
                }
                voiceRetryFiles.remove(messageId)
                voiceRetryDurations.remove(messageId)
                file.delete()
                refresh()
            } catch (error: Exception) {
                Log.e("PiMsgVoice", "send_failed messageId=$messageId size=${file.length()} error=${error.message}", error)
                _state.update { state -> state.copy(
                    messages = state.messages.map { if (it.id == messageId) it.copy(failed = true) else it },
                    error = null,
                ) }
            } finally {
                _state.update { it.copy(voiceSending = false) }
            }
        }
    }

    fun deleteForMe(message: Message) {
        // Esta acção remove apenas a cópia guardada neste telemóvel e não volta no próximo sync.
        local.hideMessage(convId, message.id)
        _state.update { it.copy(messages = it.messages.filterNot { item -> item.id == message.id }) }
    }

    fun deleteMessage(message: Message) {
        viewModelScope.launch {
            try {
                if (!message.pending) Api.delete("/v1/chats/${convId}/messages/${message.id}")
                local.deleteMessage(message.id)
                _state.update { it.copy(messages = it.messages.filterNot { item -> item.id == message.id }) }
            } catch (_: Exception) {
                _state.update { it.copy(error = "Não foi possível apagar esta mensagem.") }
            }
        }
    }

    fun reportMessage(message: Message) {
        viewModelScope.launch {
            try {
                Api.post("/v1/reports", JSONObject()
                    .put("target_type", "message")
                    .put("target_id", message.id)
                    .put("reason", "other"))
                _state.update { it.copy(error = "Denúncia da mensagem enviada.") }
            } catch (_: Exception) {
                _state.update { it.copy(error = "Não foi possível denunciar esta mensagem.") }
            }
        }
    }

    fun isMediaCached(mediaId: String?): Boolean =
        mediaId != null && PiMsgMedia.findCached(appContext, mediaId) != null

    suspend fun downloadMedia(message: Message): File {
        val mediaId = message.mediaId ?: throw IllegalStateException("Ficheiro indisponível.")
        PiMsgMedia.findCached(appContext, mediaId)?.let { return it }
        val acquired = synchronized(mediaInFlight) { mediaInFlight.add(mediaId) }
        if (!acquired) {
            PiMsgMedia.findCached(appContext, mediaId)?.let { return it }
            throw IllegalStateException("Este ficheiro já está a ser descarregado.")
        }
        try {
            PiMsgMedia.findCached(appContext, mediaId)?.let { return it }
            Log.i("PiMsgVoice", "receive_started mediaId=$mediaId")
            val data = withTimeout(30_000L) { Api.download("/v1/media/$mediaId") }
            if (message.kind == "audio" && data.bytes.isEmpty()) throw IllegalStateException("áudio recebido vazio")
            Log.i("PiMsgVoice", "receive_downloaded mediaId=$mediaId bytes=${data.bytes.size} mime=${data.mime}")
            val stored = PiMsgMedia.store(
                appContext, mediaId, data.mime,
                "mensagem-de-voz.m4a",
                data.bytes,
            )
            if (message.kind == "audio" && (!stored.exists() || stored.length() <= 0L)) {
                throw IllegalStateException("áudio recebido não foi guardado no cache")
            }
            _state.update { it.copy(mediaRevision = it.mediaRevision + 1) }
            if (message.kind == "audio") Log.i("PiMsgVoice", "receive_saved mediaId=$mediaId path=${stored.absolutePath} size=${stored.length()}")
            return stored
        } catch (error: Exception) {
            if (message.kind == "audio") Log.e("PiMsgVoice", "receive_failed mediaId=$mediaId error=${error.message}", error)
            throw error
        } finally {
            synchronized(mediaInFlight) { mediaInFlight.remove(mediaId) }
        }
    }

    private fun saveCachedMediaToGallery(message: Message, file: File): Boolean {
        val mediaId = message.mediaId ?: return false
        if (PiMsgMedia.wasSavedToGallery(appContext, mediaId)) return true
        val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension)
            ?: when (message.kind) {
                "image" -> "image/jpeg"
                "video" -> "video/mp4"
                "audio", "music" -> "audio/mpeg"
                else -> "application/octet-stream"
            }
        val saved = PiMsgMedia.saveToGallery(appContext, file, mime, message.body?.takeIf { it.isNotBlank() } ?: file.name)
        if (saved) PiMsgMedia.markSavedToGallery(appContext, mediaId)
        return saved
    }

    suspend fun saveMediaToGallery(message: Message): Boolean {
        if (!PiMsgMedia.saveToGallery(appContext)) return false
        val file = downloadMedia(message)
        return saveCachedMediaToGallery(message, file)
    }

    suspend fun loadImage(mediaId: String) {
        if (images.containsKey(mediaId)) return
        try {
            val file = PiMsgMedia.findCached(appContext, mediaId) ?: run {
                val data = Api.download("/v1/media/$mediaId")
                PiMsgMedia.store(appContext, mediaId, data.mime, mediaId, data.bytes)
            }
            BitmapFactory.decodeFile(file.absolutePath)?.let { images[mediaId] = it }
        } catch (_: Exception) {
            _state.update { it.copy(error = "Esta fotografia ainda não está guardada. Liga-te à Internet para a descarregar.") }
        }
    }

    suspend fun loadVideoThumbnail(message: Message) {
        val mediaId = message.mediaId ?: return
        if (videoThumbnails.containsKey(mediaId)) return
        try {
            val file = downloadMedia(message)
            val thumbnail = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    runCatching { retriever.release() }
                }
            }
            if (thumbnail != null) videoThumbnails[mediaId] = thumbnail
        } catch (_: Exception) {
            // A pré-visualização pode ser carregada novamente quando o utilizador tocar no vídeo.
        }
    }

    fun showError(text: String) = _state.update { it.copy(error = text) }
    fun clearError() = _state.update { it.copy(error = null) }

    private fun errorText(e: Exception, upload: Boolean): String = when {
        e is ApiException && e.code == 402 && e.reason == "limit_link_replies" ->
            "Atingiu as 500 respostas mensais através dos links personalizados. Poderá responder novamente no dia 1, às 00h00 (hora de Angola), ou ativar o Pro."
        e is ApiException && e.code == 402 && e.reason == "limit_messages" ->
            "Não foi possível enviar. Tente novamente."
        e is ApiException && e.code == 413 && e.reason == "storage_quota_exceeded" ->
            "O armazenamento da tua conta está cheio. Liberta espaço para continuar."
        e is ApiException && e.code == 413 -> "O ficheiro excede o limite permitido de 50 MB."
        e is ApiException -> {
            val detail = runCatching {
                JSONObject(e.message ?: "{}").optString("error").ifBlank { JSONObject(e.message ?: "{}").optString("message") }
            }.getOrNull().orEmpty()
            if (detail.isNotBlank()) "O servidor recusou o envio (${e.code}): $detail"
            else "O servidor recusou o envio (erro ${e.code})."
        }
        upload -> "Falha de rede ao enviar o ficheiro: ${e.message ?: "tente novamente"}."
        else -> "Mensagem guardada no telefone; será enviada quando a ligação voltar."
    }
}
