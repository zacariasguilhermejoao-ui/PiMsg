package com.isabgroup.pimsg.chat

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Flag
import com.isabgroup.pimsg.ui.PiBackButton

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Done
import androidx.compose.foundation.lazy.itemsIndexed
import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.util.Log
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Build
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.ErrorOutline
import com.isabgroup.pimsg.ui.PiText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import com.isabgroup.pimsg.data.Api
import com.isabgroup.pimsg.data.PiMsgMedia
import com.isabgroup.pimsg.data.decodeBitmapUri
import org.json.JSONObject
import com.isabgroup.pimsg.ui.PiColors
import com.isabgroup.pimsg.ui.PiIcons
import com.isabgroup.pimsg.ui.playClick
import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Calendar

data class ChatRef(val id: String, val title: String, val otherId: String?, val inviteCode: String?)
private data class ForwardTarget(val id: String, val title: String)

@Composable
fun ChatScreen(
    ref: ChatRef,
    onBack: () -> Unit,
    pendingShare: com.isabgroup.pimsg.ShareIncoming? = null,
    onShareConsumed: () -> Unit = {},
    onOpenBots: () -> Unit = {},
) {
    val convId = ref.id
    val title = ref.title
    val context = LocalContext.current
    val vm: ChatViewModel = viewModel(key = convId, factory = viewModelFactory { initializer { ChatViewModel(context.applicationContext, convId) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val cr = context.contentResolver
    val view = LocalView.current
    var text by remember { mutableStateOf("") }
    var pendingAttachments by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
    var attachmentCaption by remember { mutableStateOf("") }
    var attachmentConfirmOpen by remember { mutableStateOf(false) }
    LaunchedEffect(pendingShare) {
        val share = pendingShare ?: return@LaunchedEffect
        if (!share.text.isNullOrBlank() && text.isEmpty()) {
            text = share.text
        }
        if (share.uris.isNotEmpty()) {
            pendingAttachments = share.uris
            attachmentCaption = text
            attachmentConfirmOpen = true
        }
    }
    var attachOpen by remember { mutableStateOf(false) }
    var optionsOpen by remember { mutableStateOf(false) }
    var scheduleDialogOpen by remember { mutableStateOf(false) }
    var scheduledListOpen by remember { mutableStateOf(false) }
    var scheduledItems by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var scheduling by remember { mutableStateOf(false) }
    var scheduledError by remember { mutableStateOf<String?>(null) }
    var scheduledAt by remember { mutableStateOf(System.currentTimeMillis() + 3600000L) }
    var reportOpen by remember { mutableStateOf(false) }
    var disappearingOpen by remember { mutableStateOf(false) }
    var disappearingSeconds by remember { mutableStateOf(0) }
    var info by remember { mutableStateOf<String?>(null) }
    var peerProfileOpen by remember { mutableStateOf(false) }
    var groupProfileOpen by remember { mutableStateOf(false) }
    var groupInfo by remember(ref.id) { mutableStateOf<org.json.JSONObject?>(null) }
    var groupRefresh by remember { mutableStateOf(0) }
    var peerProfileLoading by remember { mutableStateOf(false) }
    var peerProfile by remember { mutableStateOf<JSONObject?>(null) }
    var peerAvatar by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var forwardMessage by remember { mutableStateOf<Message?>(null) }
    var forwardTargets by remember { mutableStateOf<List<ForwardTarget>>(emptyList()) }
    var forwardLoading by remember { mutableStateOf(false) }
    var forwardError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val isGroup = ref.inviteCode != null
    LaunchedEffect(ref.id, groupRefresh, groupProfileOpen) {
        if (isGroup) runCatching { Api.get("/v1/groups/${ref.id}/profile") }.onSuccess { groupInfo = it }
    }
    val groupPhoto = rememberMediaBitmap(groupInfo?.takeIf { !it.isNull("avatar_key") }?.optString("avatar_key")?.takeIf { it.isNotBlank() })
    val openProfile = {
        if (isGroup) groupProfileOpen = true
        else if (!ref.otherId.isNullOrBlank()) peerProfileOpen = true
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var recording by remember { mutableStateOf(false) }
    var voiceRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var voiceFile by remember { mutableStateOf<File?>(null) }
    var voiceStartedAt by remember { mutableStateOf(0L) }
    var voiceElapsedMs by remember { mutableStateOf(0L) }
    var voiceLevel by remember { mutableStateOf(0) }

    fun startVoiceRecording() {
        stopActiveVoice?.invoke()
        try {
            val directory = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(directory, "voice_${System.currentTimeMillis()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(44100)
            recorder.setAudioEncodingBitRate(32000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            voiceFile = file
            voiceRecorder = recorder
            voiceStartedAt = System.currentTimeMillis()
            voiceElapsedMs = 0L
            voiceLevel = 0
            recording = true
            Log.i("PiMsgVoice", "recording_started path=${file.absolutePath}")
        } catch (error: Exception) {
            Log.e("PiMsgVoice", "recording_start_failed error=${error.message}", error)
            recording = false
            voiceRecorder?.release()
            voiceRecorder = null
            voiceFile?.delete()
            voiceFile = null
            vm.showError("Não foi possível iniciar a gravação. Verifique o microfone.")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { voiceRecorder?.release() }
            voiceRecorder = null
        }
    }

    fun stopVoiceRecording() {
        val recorder = voiceRecorder
        val file = voiceFile
        val elapsed = (System.currentTimeMillis() - voiceStartedAt).coerceAtLeast(0L)
        voiceRecorder = null
        recording = false
        voiceFile = null
        val stopped = try {
            recorder?.stop()
            true
        } catch (error: Exception) {
            Log.e("PiMsgVoice", "recording_stop_failed error=${error.message}", error)
            false
        } finally {
            runCatching { recorder?.release() }
        }
        if (!stopped || file == null || !file.exists() || file.length() <= 0L) {
            Log.e("PiMsgVoice", "recording_validation_failed stopped=$stopped exists=${file?.exists()} size=${file?.length()}")
            file?.delete()
            vm.showError("Não foi possível gravar")
            return
        }
        val durationMs = runCatching {
            val metadata = MediaMetadataRetriever()
            try {
                metadata.setDataSource(file.absolutePath)
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                metadata.release()
            }
        }.getOrElse { error ->
            Log.e("PiMsgVoice", "recording_duration_read_failed path=${file.absolutePath}", error)
            0L
        }
        Log.i("PiMsgVoice", "recording_stopped size=${file.length()} durationMs=$durationMs elapsedMs=$elapsed")
        if (durationMs <= 0L) {
            file.delete()
            vm.showError("Não foi possível gravar")
            return
        }
        vm.sendVoice(file, durationMs)
    }

    fun cancelVoiceRecording() {
        val recorder = voiceRecorder
        val file = voiceFile
        voiceRecorder = null
        voiceFile = null
        recording = false
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        file?.delete()
        Log.i("PiMsgVoice", "recording_cancelled")
    }

    LaunchedEffect(recording) {
        while (recording) {
            voiceElapsedMs = (System.currentTimeMillis() - voiceStartedAt).coerceAtLeast(0L)
            voiceLevel = runCatching { voiceRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            delay(100)
        }
    }

    val requestMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoiceRecording() else vm.showError("Permita o acesso ao microfone para enviar mensagens de voz.")
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { voiceRecorder?.stop() }
            runCatching { voiceRecorder?.release() }
            voiceFile?.delete()
        }
    }

    LaunchedEffect(ref.otherId) {
        val otherId = ref.otherId ?: return@LaunchedEffect
        if (isGroup) return@LaunchedEffect
        try {
            val profileCache = context.getSharedPreferences("pimsg_public_profiles", Context.MODE_PRIVATE)
            val cached = profileCache.getString(otherId, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (cached != null) peerProfile = cached
            val cachedKey = cached?.optString("avatar_key")?.takeIf { !it.isNullOrBlank() && it != "null" }
            if (cachedKey != null) {
                PiMsgMedia.findCached(context, cachedKey)?.let { peerAvatar = android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
            }
            val profile = Api.get("/v1/users/$otherId")
            peerProfile = profile
            profileCache.edit().putString(otherId, profile.toString()).apply()
            val avatarKey = profile.optString("avatar_key").takeIf { it.isNotBlank() && it != "null" }
            if (avatarKey == null) peerAvatar = null
            else {
                PiMsgMedia.findCached(context, avatarKey)?.let { peerAvatar = android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
                if (Api.hasInternet(context)) {
                    val downloaded = Api.download("/v1/media/$avatarKey")
                    val file = PiMsgMedia.store(context, avatarKey, downloaded.mime, "avatar", downloaded.bytes)
                    peerAvatar = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                }
            }
        } catch (_: Exception) { }
    }

    LaunchedEffect(convId) {
        runCatching {
            disappearingSeconds = Api.get("/v1/chats/$convId/disappearing").optInt("seconds", 0)
        }
    }

    LaunchedEffect(convId) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            com.isabgroup.pimsg.ActiveChat.id = convId
            androidx.core.app.NotificationManagerCompat.from(context).cancel(convId.hashCode())
            try {
                while (true) {
                    if (Api.hasInternet(context)) vm.refresh()
                    delay(5000)
                }
            } finally {
                if (com.isabgroup.pimsg.ActiveChat.id == convId) com.isabgroup.pimsg.ActiveChat.id = null
            }
        }
    }

    LaunchedEffect(convId) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                if (Api.hasInternet(context)) vm.refreshTyping()
                delay(3000)
            }
        }
    }

    LaunchedEffect(text, convId) {
        if (text.isBlank()) {
            vm.setTyping(false)
            return@LaunchedEffect
        }
        vm.setTyping(true)
        delay(5000)
        vm.setTyping(false)
    }
    DisposableEffect(convId) {
        onDispose { vm.setTyping(false) }
    }
    DisposableEffect(convId) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val incomingId = intent?.getStringExtra("conversation_id")
                if (incomingId == null || incomingId == convId) {
                    if (Api.hasInternet(context)) scope.launch { vm.refresh() }
                }
            }
        }
        val filter = IntentFilter("com.isabgroup.pimsg.MESSAGE_RECEIVED")
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) {
            attachOpen = false
            pendingAttachments = uris
            attachmentConfirmOpen = true
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            attachOpen = false
            pendingAttachments = uris
            attachmentConfirmOpen = true
        }
    }
    val pickMusic = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            attachOpen = false
            pendingAttachments = uris
            attachmentConfirmOpen = true
        }
    }

    Column(Modifier.fillMaxSize().background(PiColors.Background).systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PiBackButton(onBack)
            if (!isGroup && !ref.otherId.isNullOrBlank()) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(PiColors.SurfaceHigh)
                        .clickable { view.playClick(); peerProfileOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    if (peerAvatar != null) {
                        Image(peerAvatar!!.asImageBitmap(), contentDescription = "Fotografia de perfil de ${title}",
                            modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                    } else {
                        Image(painterResource(com.isabgroup.pimsg.R.drawable.default_avatar), contentDescription = "Perfil de ${title}", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                Spacer(Modifier.size(9.dp))
            }
            if (isGroup) {
                Avatar(groupPhoto, com.isabgroup.pimsg.R.drawable.default_group,
                    Modifier.size(40.dp).clip(CircleShape).clickable { view.playClick(); openProfile() })
                Spacer(Modifier.size(9.dp))
            }
            Column(Modifier.weight(1f).clickable { view.playClick(); openProfile() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = PiColors.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    if (peerProfile?.optBoolean("verified_badge") == true) {
                        Box(Modifier.padding(start = 5.dp).size(16.dp).clip(CircleShape).background(Color(0xFF0A6CF0)), contentAlignment = Alignment.Center) {
                            Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(
                    if (state.typingName != null) (if (isGroup) "${state.typingName} está a escrever…" else "a escrever…") else if (isGroup) "Grupo" else "Toque na foto para ver o perfil",
                    color = if (state.typingName != null) Color(0xFF5AA2FF) else PiColors.TextSecondary, fontSize = 11.sp, maxLines = 1,
                )
            }
            IconButton(onClick = { view.playClick(); optionsOpen = true }) { Icon(PiIcons.More, "Mais opções", tint = PiColors.White) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(PiColors.Surface))

        DisableSelection {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                reverseLayout = true,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(state.messages, key = { _, item -> item.id }) { index, m ->
                    val older = state.messages.getOrNull(index + 1)
                    if (older == null || dayOf(older.createdAt) != dayOf(m.createdAt)) DateChip(m.createdAt)
                    Bubble(
                        m,
                        mine = m.pending || m.senderId == state.myId,
                        vm = vm,
                        members = if (isGroup) state.members else emptyList(),
                        myId = state.myId,
                        onForward = { message ->
                            forwardMessage = message
                            forwardLoading = true
                            forwardError = null
                            scope.launch {
                                try {
                                    val chats = Api.get("/v1/chats?tab=all").getJSONArray("chats")
                                    forwardTargets = (0 until chats.length()).mapNotNull { index ->
                                        val item = chats.optJSONObject(index) ?: return@mapNotNull null
                                        val id = item.optString("id")
                                        if (id.isBlank() || id == convId) return@mapNotNull null
                                        val isGroupTarget = item.optString("type") == "group"
                                        val label = if (isGroupTarget) item.optString("name") else item.optString("other_name")
                                        ForwardTarget(id, label.ifBlank { "Conversa" })
                                    }
                                } catch (_: Exception) {
                                    forwardError = "Não foi possível carregar as conversas."
                                } finally {
                                    forwardLoading = false
                                }
                            }
                        },
                    )
                }
            }
        }

        if (state.busy && !state.voiceSending) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PiColors.White)
                Text("A preparar e enviar ficheiro...", color = PiColors.TextSecondary, fontSize = 12.sp)
            }
        }
        if (state.receivingMedia) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = PiColors.Gray)
                Text("A receber ficheiros...", color = PiColors.TextSecondary, fontSize = 11.sp)
            }
        }
        val online by com.isabgroup.pimsg.data.rememberIsOnline()
        LaunchedEffect(online, convId) { if (online) vm.refresh() }
        if (!online) com.isabgroup.pimsg.ui.OfflineBanner()
        info?.let {
            Text(it, color = PiColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { info = null }.padding(horizontal = 20.dp, vertical = 6.dp))
        }
        state.error?.let {
            Text(it, color = PiColors.Danger, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { vm.clearError() }.padding(horizontal = 20.dp, vertical = 6.dp))
        }

        if (recording) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconButton(onClick = { view.playClick(); cancelVoiceRecording() }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Filled.DeleteOutline, "Cancelar gravação", tint = PiColors.Danger, modifier = Modifier.size(25.dp))
                }
                Row(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(26.dp))
                        .background(Color(0xFF202329)).padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF4D55)))
                    val seconds = (voiceElapsedMs / 1000L).toInt()
                    Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", color = PiColors.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.weight(1f).height(27.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        val heights = listOf(8, 13, 19, 11, 22, 15, 9, 18, 24, 13, 20, 10, 16, 23, 12, 18, 9, 21, 14, 19)
                        heights.forEachIndexed { index, height ->
                            val boost = (voiceLevel / 12000).coerceIn(0, 12)
                            val animatedHeight = (height + if (index % 3 == (voiceElapsedMs / 100L % 3).toInt()) boost else 0).coerceAtMost(27)
                            Box(Modifier.weight(1f).height(animatedHeight.dp).clip(CircleShape)
                                .background(if (index >= heights.size - 4) Color(0xFFFF5962) else Color(0xFF9BAF9F)))
                        }
                    }
                }
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(PiColors.White)
                        .clickable { view.playClick(); stopVoiceRecording() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Send, "Parar e enviar áudio", tint = Color.Black, modifier = Modifier.size(21.dp)) }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(PiColors.Surface),
                    verticalAlignment = Alignment.Bottom,
                ) {
                IconButton(onClick = { view.playClick(); attachOpen = true }, enabled = !state.busy) {
                    Icon(PiIcons.Plus, "Anexar", tint = Color(0xFF5AA2FF))
                }
                Box(Modifier.weight(1f).padding(end = 12.dp, top = 13.dp, bottom = 13.dp)) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = TextStyle(color = PiColors.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(PiColors.White),
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        decorationBox = { inner ->
                            if (text.isEmpty()) Text("Mensagem", color = PiColors.Gray, fontSize = 16.sp)
                            inner()
                        },
                    )
                }
                }
                if (isGroup) {
                    IconButton(onClick = {
                        view.playClick()
                        scheduledAt = System.currentTimeMillis() + 3600000L
                        scheduleDialogOpen = true
                        scheduledError = null
                    }, enabled = text.isNotBlank() && !state.busy) {
                        Icon(Icons.Filled.Schedule, "Agendar mensagem", tint = if (text.isNotBlank()) PiColors.White else PiColors.Gray)
                    }
                }
                Spacer(Modifier.size(8.dp))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF0A6CF0))
                        .clickable(enabled = !state.busy) {
                            view.playClick()
                            if (text.isNotBlank()) {
                                vm.sendText(text)
                                text = ""
                                onShareConsumed()
                            } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startVoiceRecording()
                            else requestMicrophone.launch(Manifest.permission.RECORD_AUDIO)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (text.isNotBlank()) Icon(PiIcons.Send, "Enviar", tint = Color.White)
                    else Icon(Icons.Filled.Mic, "Gravar mensagem de voz", tint = Color.White)
                }
            }
        }
    }

    if (scheduleDialogOpen) {
        AlertDialog(
            onDismissRequest = { if (!scheduling) scheduleDialogOpen = false },
            containerColor = PiColors.Surface,
            title = { Text("Agendar mensagem", color = PiColors.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("A mensagem será enviada automaticamente para este grupo na data e hora escolhidas.", color = PiColors.TextSecondary, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = scheduledAt }
                            DatePickerDialog(context, { _, y, m, d ->
                                scheduledAt = Calendar.getInstance().apply {
                                    timeInMillis = scheduledAt
                                    set(Calendar.YEAR, y); set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, d)
                                }.timeInMillis
                            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                        }) { Text(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(scheduledAt)), color = PiColors.White) }
                        TextButton(onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = scheduledAt }
                            TimePickerDialog(context, { _, h, min ->
                                scheduledAt = Calendar.getInstance().apply {
                                    timeInMillis = scheduledAt
                                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
                        }) { Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(scheduledAt)), color = PiColors.White) }
                    }
                    scheduledError?.let { Text(it, color = PiColors.Danger, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(enabled = !scheduling, onClick = {
                    scheduling = true
                    scope.launch {
                        try {
                            Api.post("/v1/chats/$convId/scheduled", JSONObject().put("body", text.trim()).put("scheduled_at", scheduledAt))
                            text = ""
                            onShareConsumed()
                            scheduleDialogOpen = false
                            info = "Mensagem agendada com sucesso."
                        } catch (e: Exception) {
                            scheduledError = e.message ?: "Não foi possível agendar a mensagem."
                        } finally { scheduling = false }
                    }
                }) { Text(if (scheduling) "A agendar..." else "Agendar", color = PiColors.White) }
            },
            dismissButton = { TextButton(enabled = !scheduling, onClick = { scheduleDialogOpen = false }) { Text("Cancelar", color = PiColors.TextSecondary) } },
        )
    }
    if (scheduledListOpen) {
        LaunchedEffect(scheduledListOpen) {
            if (scheduledListOpen) runCatching {
                val response = Api.get("/v1/chats/$convId/scheduled")
                val rows = response.getJSONArray("scheduled")
                scheduledItems = (0 until rows.length()).map { rows.getJSONObject(it) }
            }.onFailure { scheduledError = it.message ?: "Não foi possível carregar os agendamentos." }
        }
        AlertDialog(
            onDismissRequest = { scheduledListOpen = false },
            containerColor = PiColors.Surface,
            title = { Text("Mensagens agendadas", color = PiColors.White) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val pending = scheduledItems.filter { it.optString("status") == "pending" }
                    if (pending.isEmpty()) Text("Ainda não tens mensagens agendadas neste grupo.", color = PiColors.TextSecondary)
                    pending.forEach { item ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PiColors.SurfaceHigh).padding(12.dp)) {
                            Text(item.optString("body"), color = PiColors.White, fontSize = 14.sp)
                            Text(SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.getDefault()).format(Date(item.optLong("scheduled_at"))), color = PiColors.TextSecondary, fontSize = 12.sp)
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching {
                                        Api.delete("/v1/chats/$convId/scheduled/${item.optString("id")}")
                                        scheduledItems = scheduledItems.filterNot { it.optString("id") == item.optString("id") }
                                    }.onFailure { scheduledError = it.message ?: "Não foi possível cancelar." }
                                }
                            }) { Text("Cancelar agendamento", color = PiColors.Danger) }
                        }
                    }
                    scheduledError?.let { Text(it, color = PiColors.Danger, fontSize = 12.sp) }
                }
            },
            confirmButton = { TextButton(onClick = { scheduledListOpen = false }) { Text("Fechar", color = PiColors.White) } },
        )
    }

    if (groupProfileOpen) {
        GroupProfileDialog(
            groupId = ref.id,
            title = title,
            info = groupInfo,
            photo = groupPhoto,
            onPhotoChanged = { groupRefresh++ },
            onDismiss = { groupProfileOpen = false },
        )
    }

    if (peerProfileOpen) {
        val profile = peerProfile
        Dialog(
            onDismissRequest = { peerProfileOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Column(
                Modifier.fillMaxSize().padding(8.dp).clip(RoundedCornerShape(22.dp))
                    .background(PiColors.Surface).verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Perfil", color = PiColors.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { peerProfileOpen = false }) { Text("Fechar", color = PiColors.White) }
                }
                if (peerAvatar != null) Image(peerAvatar!!.asImageBitmap(), "Fotografia de perfil", Modifier.size(112.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                else Box(Modifier.size(112.dp).clip(CircleShape).background(PiColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Person, "Avatar", tint = PiColors.Gray, modifier = Modifier.size(54.dp))
                }
                Text(profile?.optString("name")?.takeIf { !it.isNullOrBlank() } ?: title, color = PiColors.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                if (peerProfileLoading) Text("A actualizar perfil…", color = PiColors.TextSecondary)
                else if (profile == null) Text("Perfil indisponível neste momento.", color = PiColors.TextSecondary)
                else {
                    val bio = profile.optString("bio")
                    if (bio.isNotBlank() && bio != "null") Text(bio, color = PiColors.TextSecondary, fontSize = 15.sp)
                    val phone = profile.optString("phone")
                    if (phone.isNotBlank() && phone != "null") Text("Contacto: $phone", color = PiColors.White)
                    val links = profile.optJSONArray("social_links") ?: org.json.JSONArray()
                    for (i in 0 until links.length()) {
                        val link = links.optJSONObject(i) ?: continue
                        val url = link.optString("url")
                        if (url.startsWith("https://")) Text(link.optString("label", "Abrir ligação"), color = PiColors.White,
                            modifier = Modifier.fillMaxWidth().clickable { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }.padding(vertical = 6.dp))
                    }
                    val video = profile.optString("intro_video_key")
                    if (video.isNotBlank() && video != "null") Text("Ver vídeo de apresentação", color = PiColors.White,
                        modifier = Modifier.fillMaxWidth().clickable { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://pimsg.tchilopop.com/public-media/$video"))) }.padding(vertical = 6.dp))
                }
            }
        }
    }
    if (optionsOpen) {
        var section by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        val close = { optionsOpen = false }
        androidx.activity.compose.BackHandler(onBack = close)

        @Composable
        fun Item(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, detail: String? = null, danger: Boolean = false, action: () -> Unit) {
            val tint = if (danger) PiColors.Danger else Color(0xFF5AA2FF)
            Row(
                Modifier.fillMaxWidth().clickable { view.playClick(); action() }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(label, color = if (danger) PiColors.Danger else PiColors.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    detail?.let { Text(it, color = PiColors.TextSecondary, fontSize = 12.sp) }
                }
            }
        }
        val card = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(PiColors.Surface)

        Column(
            Modifier.fillMaxSize().background(PiColors.Background)
                .pointerInput(Unit) { detectTapGestures { } }
                .systemBarsPadding().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                PiBackButton(close)
                Text("Opções da conversa", color = PiColors.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.size(88.dp).clip(CircleShape).background(PiColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                val photo = peerAvatar
                if (photo != null && !isGroup) Image(photo.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Avatar(if (isGroup) groupPhoto else null, if (isGroup) com.isabgroup.pimsg.R.drawable.default_group else com.isabgroup.pimsg.R.drawable.default_avatar, Modifier.fillMaxSize())
            }
            Text(title, color = PiColors.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

            Column(card) {
                if (!isGroup && !ref.otherId.isNullOrBlank()) Item(Icons.Filled.Person, "Ver perfil") { close(); peerProfileOpen = true }
                if (isGroup) Item(Icons.Filled.Person, "Perfil do grupo") { close(); groupProfileOpen = true }
                val current = when (disappearingSeconds) { 86400 -> "24 horas"; 604800 -> "7 dias"; 7776000 -> "90 dias"; else -> "Desativadas" }
                Item(Icons.Filled.AccessTime, "Mensagens temporárias", current) { section = if (section == "time") "" else "time" }
                if (section == "time") {
                    listOf(0 to "Desativadas", 86400 to "24 horas", 604800 to "7 dias", 7776000 to "90 dias").forEach { (seconds, label) ->
                        Text(
                            (if (disappearingSeconds == seconds) "●  " else "○  ") + label,
                            color = PiColors.White, fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().clickable {
                                scope.launch {
                                    try {
                                        Api.put("/v1/chats/$convId/disappearing", JSONObject().put("seconds", seconds))
                                        disappearingSeconds = seconds
                                        section = ""
                                    } catch (_: Exception) { info = "Não foi possível alterar esta definição."; close() }
                                }
                            }.padding(start = 68.dp, top = 10.dp, bottom = 10.dp),
                        )
                    }
                }
                if (isGroup) {
                    Item(Icons.Filled.Schedule, "Mensagens agendadas") { close(); scheduledError = null; scheduledListOpen = true }
                    Item(Icons.Filled.Link, "Convidar para o grupo") {
                        val link = "https://pimsg.tchilopop.com/g/${ref.inviteCode}"
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "Entre no grupo ${ref.title} no PiMsg. Código de convite: ${ref.inviteCode}\n$link")
                        context.startActivity(Intent.createChooser(send, "Convidar"))
                    }
                }
            }

            Column(card.padding(bottom = 0.dp)) {
                Item(Icons.Filled.ErrorOutline, if (isGroup) "Denunciar grupo" else "Denunciar", danger = true) { close(); reportOpen = true }
                if (isGroup) {
                    Item(Icons.Filled.DeleteOutline, "Sair do grupo", if (confirm == "leave") "Toque outra vez para confirmar" else null, danger = true) {
                        if (confirm != "leave") confirm = "leave" else scope.launch {
                            try { Api.post("/v1/chats/$convId/leave", JSONObject()); onBack() }
                            catch (e: Exception) { info = "Não foi possível sair do grupo."; close() }
                        }
                    }
                } else if (ref.otherId != null) {
                    Item(Icons.Filled.Lock, "Bloquear", if (confirm == "block") "Toque outra vez para confirmar" else null, danger = true) {
                        if (confirm != "block") confirm = "block" else scope.launch {
                            try { Api.put("/v1/blocks/${ref.otherId}", JSONObject()); onBack() }
                            catch (e: Exception) { info = "Não foi possível bloquear."; close() }
                        }
                    }
                }
            }
            Spacer(Modifier.size(12.dp))
        }
    }

    if (disappearingOpen) {
        val durations = listOf(
            0 to "Desativadas",
            86400 to "24 horas",
            604800 to "7 dias",
            7776000 to "90 dias",
        )
        AlertDialog(
            onDismissRequest = { disappearingOpen = false },
            containerColor = PiColors.Surface,
            title = { Text("Mensagens temporárias", color = PiColors.White) },
            text = {
                Column {
                    Text(
                        "As novas mensagens desta conversa serão eliminadas para todos após o período escolhido.",
                        color = PiColors.Gray,
                        fontSize = 14.sp,
                    )
                    durations.forEach { (seconds, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                scope.launch {
                                try {
                                    Api.put(
                                        "/v1/chats/$convId/disappearing",
                                        JSONObject().put("seconds", seconds),
                                    )
                                    disappearingSeconds = seconds
                                    info = if (seconds == 0) "Mensagens temporárias desativadas."
                                        else "Mensagens temporárias ativadas: $label."
                                } catch (_: Exception) {
                                    info = "Não foi possível alterar esta definição."
                                }
                                    disappearingOpen = false
                                }
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.AccessTime, contentDescription = "Mensagens temporárias", tint = if (disappearingSeconds == seconds) PiColors.White else PiColors.Gray)
                            Text(label, color = PiColors.White, fontSize = 17.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { disappearingOpen = false }) {
                    Text("Fechar", color = PiColors.White)
                }
            },
        )
    }

    if (reportOpen) {
        val reasons = listOf(
            "spam" to "Spam", "scam" to "Golpe", "harassment" to "Assédio", "inappropriate" to "Conteúdo impróprio",
            "illegal" to "Conteúdo ilegal", "impersonation" to "Falsificação de identidade", "other" to "Outro motivo",
        )
        AlertDialog(
            onDismissRequest = { reportOpen = false },
            containerColor = PiColors.Surface,
            title = { Text("Motivo da denúncia", color = PiColors.White) },
            text = {
                Column {
                    reasons.forEach { (key, label) ->
                        OptionRow(label) {
                            reportOpen = false
                            scope.launch {
                                try {
                                    Api.post(
                                        "/v1/reports",
                                        JSONObject().put("target_type", if (isGroup) "group" else "user")
                                            .put("target_id", if (isGroup) convId else ref.otherId).put("reason", key),
                                    )
                                    info = "Denúncia enviada. Obrigado."
                                } catch (e: Exception) { info = "Não foi possível enviar a denúncia." }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { reportOpen = false }) { Text("Cancelar", color = PiColors.Gray) } },
        )
    }

    if (forwardMessage != null) {
        AlertDialog(
            onDismissRequest = { forwardMessage = null; forwardTargets = emptyList() },
            containerColor = PiColors.Surface,
            title = { Text("Reencaminhar mensagem", color = PiColors.White) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    if (forwardLoading) Text("A carregar conversas…", color = PiColors.TextSecondary)
                    forwardError?.let { Text(it, color = PiColors.Danger) }
                    forwardTargets.forEach { target ->
                        OptionRow(target.title) {
                            val message = forwardMessage ?: return@OptionRow
                            forwardMessage = null
                            scope.launch {
                                try {
                                    val newMediaId = if (message.mediaId != null) {
                                        val downloaded = Api.download("/v1/media/${message.mediaId}")
                                        Api.upload(
                                            { java.io.ByteArrayInputStream(downloaded.bytes) },
                                            downloaded.bytes.size.toLong(),
                                            downloaded.mime,
                                        )
                                    } else null
                                    val payload = JSONObject().put("kind", message.kind)
                                        .put("body", message.body ?: "")
                                    if (newMediaId != null) payload.put("media_id", newMediaId)
                                    Api.post("/v1/chats/${target.id}/messages", payload)
                                    info = "Mensagem reencaminhada para ${target.title}."
                                } catch (_: Exception) {
                                    info = "Não foi possível reencaminhar esta mensagem."
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { forwardMessage = null; forwardTargets = emptyList() }) { Text("Fechar", color = PiColors.White) } },
        )
    }

    if (attachmentConfirmOpen && pendingAttachments.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = {
                attachmentConfirmOpen = false
                pendingAttachments = emptyList()
                attachmentCaption = ""
                onShareConsumed()
            },
            containerColor = PiColors.Surface,
            title = { Text("Pré-visualizar envio", color = PiColors.White) },
            text = {
                Column(
                    Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("${pendingAttachments.size} ficheiro(s) seleccionado(s).", color = PiColors.TextSecondary)
                    pendingAttachments.take(5).forEach { uri ->
                        val name = runCatching {
                            cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0) else null
                            }
                        }.getOrNull() ?: uri.lastPathSegment ?: "Ficheiro"
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AttachmentPreview(context, uri)
                            Text(name, color = PiColors.White, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    if (pendingAttachments.size > 5) Text("E mais ${pendingAttachments.size - 5} ficheiro(s)…", color = PiColors.Gray, fontSize = 12.sp)
                    OutlinedTextField(
                        value = attachmentCaption,
                        onValueChange = { attachmentCaption = it.take(500) },
                        label = { Text("Descrição (opcional)") },
                        placeholder = { Text("Escreva uma descrição para a fotografia ou vídeo") },
                        minLines = 2,
                        colors = com.isabgroup.pimsg.ui.piFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val selected = pendingAttachments
                    val caption = attachmentCaption
                    attachmentConfirmOpen = false
                    pendingAttachments = emptyList()
                    attachmentCaption = ""
                    onShareConsumed()
                    vm.sendMediaBatch(cr, selected, caption)
                }) { Text("Enviar", color = PiColors.White) }
            },
            dismissButton = {
                TextButton(onClick = {
                    attachmentConfirmOpen = false
                    pendingAttachments = emptyList()
                    attachmentCaption = ""
                    onShareConsumed()
                }) { Text("Cancelar", color = PiColors.TextSecondary) }
            },
        )
    }

    if (attachOpen) {
        AttachSheet(
            onDismiss = { attachOpen = false },
            onPickMedia = {
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onPickFile = { pickFile.launch(arrayOf("*/*")) },
            onPickMusic = { pickMusic.launch(arrayOf("audio/*")) },
        )
    }
}

private fun dayOf(value: Long): String = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(value))

@Composable
private fun DateChip(value: Long) {
    val label = when (dayOf(value)) {
        dayOf(System.currentTimeMillis()) -> "Hoje"
        dayOf(System.currentTimeMillis() - 86_400_000L) -> "Ontem"
        else -> SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(value))
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(label, color = PiColors.TextSecondary, fontSize = 11.sp,
            modifier = Modifier.clip(CircleShape).background(PiColors.Surface).padding(horizontal = 12.dp, vertical = 4.dp))
    }
}

private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

@Composable
private fun AttachmentPreview(context: Context, uri: android.net.Uri) {
    var preview by remember(uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    val mime = remember(uri) { context.contentResolver.getType(uri).orEmpty() }
    LaunchedEffect(uri) {
        preview = withContext(Dispatchers.IO) {
            runCatching {
                if (mime.startsWith("image/")) {
                    decodeBitmapUri(context.contentResolver, uri)
                } else if (mime.startsWith("video/")) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } finally {
                        runCatching { retriever.release() }
                    }
                } else null
            }.getOrNull()
        }
    }
    if (preview != null) {
        Image(
            preview!!.asImageBitmap(),
            contentDescription = "Pré-visualização do anexo",
            modifier = Modifier.fillMaxWidth().heightIn(max = 170.dp).clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop,
        )
    } else if (mime.startsWith("image/") || mime.startsWith("video/")) {
        Box(
            Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(12.dp)).background(PiColors.SurfaceHigh),
            contentAlignment = Alignment.Center,
        ) { Text(if (mime.startsWith("video/")) "A preparar pré-visualização do vídeo…" else "A carregar fotografia…", color = PiColors.TextSecondary, fontSize = 12.sp) }
    }
}


@Composable
private fun Bubble(
    m: Message,
    mine: Boolean,
    vm: ChatViewModel,
    members: List<GroupReader>,
    myId: String?,
    onForward: (Message) -> Unit,
) {
    val inGroup = members.isNotEmpty() && m.kind != "system"
    val sender = members.firstOrNull { it.id == m.senderId }
    val seenBy = if (inGroup && !m.pending) {
        members.filter { it.id != m.senderId && it.id != myId && it.lastReadAt >= m.createdAt }
    } else emptyList()
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var actionsOpen by remember(m.id) { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        if (inGroup && !mine) {
            Avatar(rememberMediaBitmap(sender?.avatarKey), com.isabgroup.pimsg.R.drawable.default_avatar,
                Modifier.align(Alignment.Bottom).padding(end = 6.dp).size(30.dp))
        }
        Column(
            Modifier.widthIn(max = if (inGroup) 260.dp else 300.dp).clip(shape)
                .onHold(m.id) {
                    if (m.kind != "system") {
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        actionsOpen = true
                    }
                }
                .background(if (mine) Color(0xFF0A6CF0) else Color(0xFF0E7A2A))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val fg = Color.White
            val sub = if (mine) Color(0xFFDCEAFF) else Color(0xFFD6F2DC)
            if (inGroup && !mine) {
                Text(sender?.name ?: "Participante", color = sub, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            when (m.kind) {
                "text", "system" -> {
                    Text(m.body.orEmpty(), color = fg, fontSize = 16.sp)
                    if (!mine && !m.translatedBody.isNullOrBlank()) {
                        Text("TR · Traduzido", color = sub, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp))
                        Text(m.translatedBody, color = fg, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                "image" -> ImageBody(m, vm, fg)
                "video" -> VideoBody(m, vm, fg)
                "audio" -> Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(8.dp)) { VoiceMessageBody(m, vm) }
                else -> FileBody(m, vm, fg, sub)
            }
            Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                Text(timeFormat.format(Date(m.createdAt)), color = sub, fontSize = 11.sp)
                if (mine && m.kind != "system") {
                    Spacer(Modifier.size(4.dp))
                    Icon(
                        if (m.pending) Icons.Filled.Schedule else if (m.readByPeer) Icons.Filled.DoneAll else Icons.Filled.Done,
                        contentDescription = if (m.pending) "A enviar" else if (m.readByPeer) "Lida" else "Enviada",
                        tint = if (m.readByPeer && !m.pending) Color(0xFF7FE7FF) else sub,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            if (seenBy.isNotEmpty()) {
                Box(Modifier.padding(vertical = 5.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.2f)))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                    seenBy.take(4).forEach { reader ->
                        Avatar(rememberMediaBitmap(reader.avatarKey), com.isabgroup.pimsg.R.drawable.default_avatar,
                            Modifier.size(22.dp))
                    }
                    if (seenBy.size > 4) Text("+${seenBy.size - 4}", color = sub, fontSize = 11.sp,
                        modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
    if (actionsOpen) {
        MessageActions(onDismiss = { actionsOpen = false }, preview = previewOf(m)) {
            fun run(action: () -> Unit) { actionsOpen = false; action() }
            if (m.kind == "text" && !m.body.isNullOrBlank()) {
                ActionRow(Icons.Filled.ContentCopy, "Copiar mensagem") {
                    run {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("Mensagem PiMsg", m.body))
                    }
                }
                ActionRow(Icons.Filled.Share, "Reencaminhar") { run { onForward(m) } }
            }
            if (m.mediaId != null) {
                ActionRow(Icons.Filled.Share, "Reencaminhar") { run { onForward(m) } }
                ActionRow(Icons.Filled.OpenInNew, "Abrir ficheiro") { run { scope.launch { openMedia(context, m, vm) } } }
            }
            ActionRow(Icons.Filled.Delete, "Apagar para mim") { run { vm.deleteForMe(m) } }
            if (mine && !m.pending) {
                ActionRow(Icons.Filled.DeleteForever, "Apagar para todos", PiColors.Danger) { run { vm.deleteMessage(m) } }
            } else if (!mine) {
                ActionRow(Icons.Filled.Flag, "Denunciar mensagem", PiColors.Danger) { run { vm.reportMessage(m) } }
            }
        }
    }
}

// Manter o dedo em qualquer parte do balão (texto, foto, vídeo, áudio) abre as opções.
private fun Modifier.onHold(key: Any, action: () -> Unit): Modifier = pointerInput(key) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
            true
        }
        if (released == null) {
            action()
            // Consome o resto do toque para não abrir a foto ou o vídeo ao levantar o dedo.
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

private fun previewOf(m: Message): String = when (m.kind) {
    "text" -> m.body.orEmpty()
    "image" -> "Foto"
    "video" -> "Vídeo"
    "audio" -> "Mensagem de voz"
    else -> "Ficheiro"
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MessageActions(onDismiss: () -> Unit, preview: String, rows: @Composable () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PiColors.SurfaceHigh) {
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 28.dp)) {
            androidx.compose.material3.Text(
                preview, color = PiColors.TextSecondary, fontSize = 14.sp, maxLines = 2,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
            rows()
        }
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(label, color = color, fontSize = 16.sp)
    }
}

@Composable
private fun ImageBody(m: Message, vm: ChatViewModel, fg: Color) {
    val scope = rememberCoroutineScope()
    val id = m.mediaId
    val vmState by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(id, vmState.mediaRevision) {
        if (id != null && vm.isMediaCached(id)) vm.loadImage(id)
    }
    val bmp = id?.let { vm.images[it] }
    if (bmp != null) {
        Column {
            Image(bmp.asImageBitmap(), null, Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.FillWidth)
            if (!m.body.isNullOrBlank()) Text(m.body, color = fg, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            if (PiMsgMedia.saveToGallery(LocalContext.current)) {
                Text("Guardar na galeria", color = fg, fontSize = 12.sp,
                    modifier = Modifier.clickable {
                        scope.launch {
                            val ok = runCatching { vm.saveMediaToGallery(m) }.getOrDefault(false)
                            vm.showError(if (ok) "Fotografia guardada na pasta PiMsg da galeria." else "Não foi possível guardar a fotografia.")
                        }
                    }.padding(top = 6.dp))
            }
        }
    } else {
        Column(
            Modifier.size(width = 220.dp, height = 150.dp).clip(RoundedCornerShape(12.dp)).background(PiColors.SurfaceHigh)
                .clickable(enabled = id != null) { scope.launch { vm.loadImage(id!!) } },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Foto", color = PiColors.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(if (id == null) "Indisponível" else "Toque para ver", color = PiColors.Gray, fontSize = 13.sp)
        }
    }
}

@Composable
private fun VideoBody(m: Message, vm: ChatViewModel, fg: Color) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val id = m.mediaId
    LaunchedEffect(id, state.mediaRevision) {
        if (id != null && vm.isMediaCached(id)) vm.loadVideoThumbnail(m)
    }
    val thumbnail = id?.let { vm.videoThumbnails[it] }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            Modifier.fillMaxWidth().height(164.dp).clip(RoundedCornerShape(12.dp))
                .background(PiColors.SurfaceHigh)
                .clickable(enabled = id != null) { scope.launch { openMedia(context, m, vm) } },
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) {
                Image(thumbnail.asImageBitmap(), "Pré-visualização do vídeo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text("Vídeo", color = fg, fontSize = 15.sp)
            }
            Icon(Icons.Filled.PlayArrow, "Reproduzir vídeo", tint = Color.White, modifier = Modifier.size(42.dp))
        }
        if (!m.body.isNullOrBlank()) Text(m.body, color = fg, fontSize = 14.sp)
        if (thumbnail == null && id != null) {
            Text("Toque para descarregar e pré-visualizar", color = fg, fontSize = 11.sp)
        }
    }
}

// Só um áudio toca de cada vez.
private var stopActiveVoice: (() -> Unit)? = null

@Composable
private fun VoiceMessageBody(m: Message, vm: ChatViewModel) {
    if (m.pending && !m.failed) {
        val millis = m.body?.toLongOrNull()?.toInt() ?: 0
        val seconds = (millis / 1000).coerceAtLeast(0)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFDDEBFF)).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF0A6CF0)), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = Color.White)
            }
            Row(Modifier.weight(1f).height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                val bars = listOf(8, 14, 21, 12, 25, 17, 10, 22, 15, 26, 12, 19, 9, 23, 16, 25, 11, 18)
                bars.forEach { h -> Box(Modifier.weight(1f).height(h.dp).clip(CircleShape).background(Color(0xFF8FB4EC))) }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(seconds.toString(), color = Color(0xFF26344F), fontSize = 11.sp)
                Text("A enviar", color = Color(0xFF55617A), fontSize = 10.sp)
            }
        }
        return
    }
    if (m.failed) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.retryVoice(m.id) }.padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Filled.ErrorOutline, "Falha no envio", tint = Color(0xFFE05A5A), modifier = Modifier.size(20.dp))
            Text("Falhou. Toca para reenviar", color = Color(0xFFE05A5A), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var player by remember(m.id) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(m.id) { mutableStateOf(false) }
    var loading by remember(m.id) { mutableStateOf(false) }
    var duration by remember(m.id) { mutableStateOf(m.body?.toLongOrNull()?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt() ?: 0) }
    var position by remember(m.id) { mutableStateOf(0) }
    var speedIndex by remember(m.id) { mutableStateOf(0) }
    val speeds = listOf(1f, 1.5f, 2f)
    val heard = Color(0xFF0A6CF0)
    val remaining = Color(0xFF9AA8BD)

    DisposableEffect(player) {
        onDispose {
            runCatching { player?.stop() }
            runCatching { player?.release() }
        }
    }
    LaunchedEffect(player, playing) {
        while (playing && player != null) {
            position = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
            delay(100)
        }
    }

    fun formatTime(ms: Int): String {
        val seconds = (ms / 1000).coerceAtLeast(0)
        return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF0A6CF0))
                    .clickable(enabled = !loading && m.mediaId != null) {
                        val current = player
                        if (current != null) {
                            if (current.isPlaying) {
                                current.pause()
                                playing = false
                            } else {
                                stopActiveVoice?.invoke()
                                stopActiveVoice = { runCatching { current.pause() }; playing = false }
                                current.start()
                                playing = true
                            }
                        } else {
                            scope.launch {
                                loading = true
                                try {
                                    Log.i("PiMsgVoice", "playback_start messageId=${m.id} mediaId=${m.mediaId}")
                                    val file = vm.downloadMedia(m)
                                    val mp = MediaPlayer()
                                    mp.setDataSource(file.absolutePath)
                                    if (!file.exists() || file.length() <= 0L) throw IllegalStateException("ficheiro local de áudio vazio")
                                    val metadata = MediaMetadataRetriever()
                                    try {
                                        metadata.setDataSource(file.absolutePath)
                                        duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0
                                    } finally { metadata.release() }
                                    val preparedResult = CompletableDeferred<Unit>()
                                    mp.setOnErrorListener { _, what, extra ->
                                        Log.e("PiMsgVoice", "player_error messageId=${m.id} what=$what extra=$extra")
                                        if (!preparedResult.isCompleted) preparedResult.completeExceptionally(IllegalStateException("MediaPlayer error $what/$extra"))
                                        loading = false
                                        playing = false
                                        true
                                    }
                                    mp.setOnPreparedListener { prepared ->
                                        duration = prepared.duration
                                        Log.i("PiMsgVoice", "playback_prepared messageId=${m.id} durationMs=${prepared.duration} fileSize=${file.length()}")
                                        runCatching { prepared.playbackParams = prepared.playbackParams.setSpeed(speeds[speedIndex]) }
                                        stopActiveVoice?.invoke()
                                        stopActiveVoice = { runCatching { prepared.pause() }; playing = false }
                                        prepared.start()
                                        playing = true
                                        loading = false
                                        if (!preparedResult.isCompleted) preparedResult.complete(Unit)
                                    }
                                    mp.setOnCompletionListener { playing = false; position = duration }
                                    player = mp
                                    Log.i("PiMsgVoice", "playback_prepare_started messageId=${m.id} path=${file.absolutePath} bytes=${file.length()}")
                                    mp.prepareAsync()
                                    withTimeout(15_000L) { preparedResult.await() }
                                } catch (error: Exception) {
                                    Log.e("PiMsgVoice", "playback_failed messageId=${m.id} mediaId=${m.mediaId} error=${error.message}", error)
                                    runCatching { player?.release() }
                                    player = null
                                    loading = false
                                    playing = false
                                    vm.showError("Não foi possível reproduzir esta mensagem de voz. Toca para tentar novamente.")
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "Pausar áudio" else "Reproduzir áudio",
                        tint = Color.White,
                        modifier = Modifier.size(25.dp),
                    )
                }
            }
            Row(
                Modifier.weight(1f).height(34.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val amplitudes = listOf(10, 17, 23, 14, 27, 19, 12, 25, 31, 18, 12, 23, 16, 28, 20, 11, 25, 18, 30, 14, 22, 17, 27, 12, 20, 28, 15, 23)
                amplitudes.forEachIndexed { index, height ->
                    val fraction = (index + 1).toFloat() / amplitudes.size
                    Box(
                        Modifier.weight(1f).height(height.dp).clip(CircleShape)
                            .background(if (fraction <= position.toFloat() / duration.coerceAtLeast(1)) heard else remaining),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(formatTime(if (duration > 0) duration else position), color = Color(0xFF536455), fontSize = 11.sp)
            Text(
                listOf("1x", "1,5x", "2x")[speedIndex],
                color = Color(0xFF0A6CF0),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFE2EEE4))
                    .clickable {
                        speedIndex = (speedIndex + 1) % speeds.size
                        player?.let { mp ->
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speeds[speedIndex]) }
                            }
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun FileBody(m: Message, vm: ChatViewModel, fg: Color, sub: Color) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val vmState by vm.state.collectAsStateWithLifecycle()
    val label = when (m.kind) { "video" -> "Vídeo"; "audio" -> "Áudio"; "music" -> "Música"; else -> "Ficheiro" }
    val cached = vmState.mediaRevision.let { vm.isMediaCached(m.mediaId) }
    Column(Modifier.padding(vertical = 2.dp)) {
        Text(label, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(
            if (m.mediaId == null) "Indisponível" else m.body?.takeIf { it.isNotBlank() } ?: if (cached) "Disponível offline" else "Ficheiro por descarregar",
            color = sub, fontSize = 13.sp, maxLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (cached) "Abrir" else "Descarregar", color = fg, fontSize = 12.sp,
                modifier = Modifier.clickable(enabled = m.mediaId != null) { scope.launch { openMedia(context, m, vm) } }.padding(top = 8.dp))
            if (cached && PiMsgMedia.saveToGallery(context)) Text(
                when (m.kind) {
                    "image", "video" -> "Guardar na galeria"
                    "audio", "music" -> "Guardar nas músicas"
                    else -> "Guardar nos ficheiros"
                },
                color = fg, fontSize = 12.sp,
                modifier = Modifier.clickable { scope.launch {
                    val ok = runCatching { vm.saveMediaToGallery(m) }.getOrDefault(false)
                    val destination = when (m.kind) {
                        "image", "video" -> "galeria"
                        "audio", "music" -> "músicas"
                        else -> "ficheiros"
                    }
                    vm.showError(if (ok) "Ficheiro guardado em PiMsg/$destination." else "Não foi possível guardar. Verifique o formato e o espaço disponível.")
                } }.padding(top = 8.dp))
        }
    }
}

private suspend fun openMedia(context: Context, m: Message, vm: ChatViewModel) {
    try {
        if (!vm.isMediaCached(m.mediaId) && !Api.hasInternet(context)) {
            vm.showError("Este ficheiro ainda não foi descarregado. Liga-te à Internet para o abrir.")
            return
        }
        val file = vm.downloadMedia(m)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension)
            ?: when (m.kind) {
                "image" -> "image/*"
                "video" -> "video/*"
                "audio", "music" -> "audio/*"
                else -> "*/*"
            }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: android.content.ActivityNotFoundException) {
        vm.showError("Não há uma app no telemóvel para abrir este ficheiro.")
    } catch (e: Exception) {
        vm.showError("Não foi possível abrir o ficheiro. Verifique a ligação à Internet.")
    }
}

@Composable
private fun OptionRow(label: String, onClick: () -> Unit) {
    Text(label, color = PiColors.White, fontSize = 17.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp))
}
