package com.isabgroup.pimsg.home

import androidx.lifecycle.repeatOnLifecycle
import com.isabgroup.pimsg.ui.PiBackButton
import android.Manifest
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.telephony.TelephonyManager
import java.util.Locale
import com.google.i18n.phonenumbers.PhoneNumberUtil
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.OutlinedTextField
import com.isabgroup.pimsg.ui.PiText as Text
import androidx.compose.material3.TextButton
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.isabgroup.pimsg.R
import com.isabgroup.pimsg.chat.ChatRef
import com.isabgroup.pimsg.data.Api
import com.isabgroup.pimsg.data.uploadBitmap
import com.isabgroup.pimsg.data.decodeBitmapUri
import com.isabgroup.pimsg.data.PiMsgMedia
import com.isabgroup.pimsg.data.Push
import com.isabgroup.pimsg.ui.ChatRowSkeleton
import com.isabgroup.pimsg.ui.PiColors
import com.isabgroup.pimsg.ui.VerifiedBadge
import com.isabgroup.pimsg.ui.PiIcons
import com.isabgroup.pimsg.ui.openUrl
import com.isabgroup.pimsg.ui.playClick
import com.isabgroup.pimsg.ui.components.PresenteAnimado
import com.isabgroup.pimsg.ui.components.ImageCropDialog
import com.isabgroup.pimsg.data.rememberIsOnline
import com.isabgroup.pimsg.ui.OfflineBanner
import com.isabgroup.pimsg.ui.components.RoboMascoteAnimado
import com.isabgroup.pimsg.ui.piFieldColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val SITE = "https://pimsg.tchilopop.com"

private fun normalizeSearchPhone(context: android.content.Context, raw: String): String? {
    val input = raw.trim()
    if (input.isEmpty() || input.any { !it.isDigit() && it !in "+ ()-." }) return null
    val compact = input.replace(Regex("[\\s().-]"), "")
    val util = PhoneNumberUtil.getInstance()

    // Aceita indicativo internacional com + ou 00.
    val explicitInternational = when {
        compact.startsWith("+") -> compact
        compact.startsWith("00") -> "+${compact.drop(2)}"
        else -> null
    }
    if (explicitInternational != null) {
        val parsed = runCatching { util.parse(explicitInternational, "ZZ") }.getOrNull() ?: return null
        return explicitInternational.takeIf { util.isValidNumber(parsed) }
            ?.let { util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164) }
    }

    val digits = compact.filter(Char::isDigit)
    if (digits.length !in 7..15) return null

    // Se escrever apenas o indicativo (ex.: 244...), reconhece-o mesmo sem +.
    val withCountryCode = runCatching { util.parse("+$digits", "ZZ") }.getOrNull()
    if (withCountryCode != null && util.isValidNumber(withCountryCode)) {
        return util.format(withCountryCode, PhoneNumberUtil.PhoneNumberFormat.E164)
    }

    // Usa exatamente a mesma identificação de país da criação de conta:
    // rede móvel, SIM e, por último, país definido no dispositivo.
    val telephony = runCatching {
        context.getSystemService(TelephonyManager::class.java)
    }.getOrNull()
    val candidates = listOf(
        runCatching { telephony?.networkCountryIso }.getOrNull(),
        runCatching { telephony?.simCountryIso }.getOrNull(),
        Locale.getDefault().country,
    )
    val region = candidates.firstNotNullOfOrNull { candidate ->
        candidate?.uppercase(Locale.ROOT)?.takeIf { it.length == 2 }
            ?.takeIf { runCatching { util.getCountryCodeForRegion(it) > 0 }.getOrDefault(false) }
    } ?: return null

    val parsedNational = runCatching { util.parse(digits, region) }.getOrNull() ?: return null
    return parsedNational.takeIf { util.isValidNumber(it) }
        ?.let { util.format(it, PhoneNumberUtil.PhoneNumberFormat.E164) }
}

private fun openSmsInvite(context: android.content.Context, phone: String, inviterName: String) {
    val message = "Olá, aqui é $inviterName. Estou a usar o PiMsg para mensagens e chamadas, de forma simples e segura, e gostava de te ter lá. Podes instalar aqui: https://play.google.com/store/apps/details?id=com.pimsg.isabstudio"
    val normalizedPhone = phone.trim().replace(Regex("[^+0-9]"), "")
    val uri = Uri.fromParts("smsto", normalizedPhone, null)
    val intent = Intent(Intent.ACTION_SENDTO, uri).putExtra("sms_body", message)
    runCatching { context.startActivity(intent) }
        .onFailure {
            android.widget.Toast.makeText(context, "Não foi possível abrir a aplicação de SMS.", android.widget.Toast.LENGTH_SHORT).show()
        }
}

private fun readCachedChats(context: android.content.Context, tab: Tab): List<ChatItem> {
    return runCatching {
        val raw = context.getSharedPreferences("pimsg_offline", android.content.Context.MODE_PRIVATE)
            .getString("chats_${tab.key}", null) ?: return@runCatching emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            ChatItem(
                id = item.getString("id"),
                title = item.optString("title", "Conversa"),
                preview = item.optString("preview", ""),
                unread = item.optInt("unread", 0),
                isGroup = item.optBoolean("isGroup", false),
                ringColor = item.optString("ringColor").takeIf { it.isNotBlank() },
                avatarKey = item.optString("avatarKey").takeIf { it.isNotBlank() && it != "null" },
                otherId = item.optString("otherId").takeIf { it.isNotBlank() },
                inviteCode = item.optString("inviteCode").takeIf { it.isNotBlank() },
                isOnline = item.optBoolean("isOnline", false),
                isFavorite = item.optBoolean("isFavorite", false),
                lastAt = item.optLong("lastAt", 0L),
            )
        }
    }.getOrDefault(emptyList())
}

@Composable
private fun EmptyTabState(tab: Tab, onOpenBots: () -> Unit) {
    val image = when (tab) {
        Tab.All -> R.drawable.icone_sem_conversas
        Tab.New -> R.drawable.icone_novas_pro
        Tab.Favorites -> R.drawable.icone_favoritos_estrela
        Tab.Groups -> R.drawable.icone_grupos_pro
    }
    val message = when (tab) {
        Tab.All -> "Ainda não tens conversas. Pesquisa uma pessoa para começar."
        Tab.New -> "Não tens novas conversas por enquanto."
        Tab.Favorites -> "As tuas conversas favoritas aparecerão aqui."
        Tab.Groups -> "Ainda não participas em nenhum grupo."
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Image(
            painter = painterResource(image),
            contentDescription = null,
            modifier = Modifier.size(190.dp),
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFF0A6CF0)),
            contentScale = ContentScale.Fit,
        )
        Text(
            message,
            color = PiColors.TextSecondary,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun parseColor(hex: String?): Color =
    try { Color(android.graphics.Color.parseColor(hex)) } catch (e: Exception) { PiColors.Gray }

@Composable
fun HomeScreen(
    onSignOut: () -> Unit,
    onOpenChat: (ChatRef) -> Unit,
    onOpenStories: (List<StoryItem>) -> Unit,
    onNavigate: (String) -> Unit,
    openMenuOnStart: Boolean = false,
    onMenuVisibility: (Boolean) -> Unit = {},
    onOpenBots: () -> Unit = {},
    initialContactCode: String? = null,
    initialContactSlug: String? = null,
    initialGroupCode: String? = null,
    notifyAfterLinkInstall: Boolean = false,
    onPiLinkReminder: (String, String) -> Unit = { _, _ -> },
    onPiLinkConsumed: () -> Unit = {},
    vm: HomeViewModel = viewModel(),
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(openMenuOnStart) }
    LaunchedEffect(openMenuOnStart) { if (openMenuOnStart) menuOpen = true }
    var joinTarget by remember { mutableStateOf<GroupItem?>(null) }
    var profileTarget by remember { mutableStateOf<UserItem?>(null) }
    var publicProfile by remember { mutableStateOf<JSONObject?>(null) }
    var publicAvatar by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var publicCover by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var publicSocialIcons by remember { mutableStateOf<Map<String, android.graphics.Bitmap>>(emptyMap()) }
    var ownProfileName by remember { mutableStateOf("O meu perfil") }
    var ownPlan by remember { mutableStateOf("free") }
    var ownProfileAvatar by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var ownProfileCover by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var coverCropSource by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var profileLoading by remember { mutableStateOf(false) }
    var initialSkeleton by remember { mutableStateOf(false) }
    var newGroupOpen by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var lastUserInteractionAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var robotIdleTrigger by remember { mutableStateOf(0) }
    var giftIdleTrigger by remember { mutableStateOf(0) }
    val focus = remember { FocusRequester() }
    var actionChat by remember { mutableStateOf<ChatItem?>(null) }
    var pinnedIds by remember { mutableStateOf(ChatListPrefs.pinned(context)) }
    var listVersion by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        var triggerRobot = true
        while (true) {
            delay(15_000)
            val idleFor = System.currentTimeMillis() - lastUserInteractionAt
            if (idleFor >= 15_000) {
                if (triggerRobot) robotIdleTrigger++ else giftIdleTrigger++
                triggerRobot = !triggerRobot
            }
        }
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val pickStory = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.postStory(context.contentResolver, uri, context.applicationContext)
    }
    val pickProfileCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val selected = runCatching { decodeBitmapUri(context.contentResolver, uri) }.getOrNull()
            if (selected == null) {
                android.widget.Toast.makeText(context, "Não foi possível abrir esta fotografia.", android.widget.Toast.LENGTH_SHORT).show()
            } else coverCropSource = selected
        }
    }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("pimsg_home_profile", android.content.Context.MODE_PRIVATE)
        prefs.getString("profile_cover_key", null)?.let { key ->
            PiMsgMedia.findCached(context, key)?.let { ownProfileCover = android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
        }
    }

    LaunchedEffect(Unit) {
        delay(550)
        initialSkeleton = false
        vm.finishInitialLoading()
    }

    LaunchedEffect(Unit) {
        // Recupera a lista anterior antes de tentar ligar ao servidor.
        runCatching {
            val saved = context.getSharedPreferences("pimsg_offline", android.content.Context.MODE_PRIVATE)
                .getString("chats", null)
            val tabKey = "chats_${state.tab.key}"
            val cachedJson = context.getSharedPreferences("pimsg_offline", android.content.Context.MODE_PRIVATE)
                .getString(tabKey, null) ?: saved
            if (!cachedJson.isNullOrBlank()) {
                val array = JSONArray(cachedJson)
                val cached = (0 until array.length()).map { index ->
                    val item = array.getJSONObject(index)
                    ChatItem(
                        id = item.getString("id"),
                        title = item.optString("title", "Conversa"),
                        preview = item.optString("preview", ""),
                        unread = item.optInt("unread", 0),
                        isGroup = item.optBoolean("isGroup", false),
                        ringColor = item.optString("ringColor").takeIf { it.isNotBlank() },
                        avatarKey = item.optString("avatarKey").takeIf { it.isNotBlank() && it != "null" },
                        otherId = item.optString("otherId").takeIf { it.isNotBlank() },
                        inviteCode = item.optString("inviteCode").takeIf { it.isNotBlank() },
                        isOnline = item.optBoolean("isOnline", false),
                        isFavorite = item.optBoolean("isFavorite", false),
                        lastAt = item.optLong("lastAt", 0L),
                    )
                }
                vm.restoreCachedChats(cached)
            }
        }
        if (Api.hasInternet(context)) vm.load(silent = true)
        runCatching {
            val prefs = Api.get("/v1/me/notifications")
            context.getSharedPreferences("pimsg_notifications", android.content.Context.MODE_PRIVATE).edit()
                .putBoolean("push_enabled", prefs.optBoolean("push_enabled", true))
                .putBoolean("popup_enabled", prefs.optBoolean("popup_enabled", true))
                .apply()
        }
        val pushEnabled = context.getSharedPreferences("pimsg_notifications", android.content.Context.MODE_PRIVATE)
            .getBoolean("push_enabled", true)
        if (pushEnabled) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            runCatching { Push.register(context) }
        }
    }
    val listLifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(Unit) {
        listLifecycle.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                delay(3000)
                if (Api.hasInternet(context)) vm.load(silent = true)
            }
        }
    }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: Intent?) {
                if (Api.hasInternet(context)) vm.load(silent = true)
            }
        }
        val filter = IntentFilter("com.isabgroup.pimsg.MESSAGE_RECEIVED")
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(initialContactCode, initialContactSlug, initialGroupCode) {
        when {
            !initialContactCode.isNullOrBlank() -> vm.openRequestCode(initialContactCode) { id, user ->
                if (notifyAfterLinkInstall) onPiLinkReminder(user.name, user.linkSubject.orEmpty())
                onOpenChat(ChatRef(id, user.name, user.id, null))
                onPiLinkConsumed()
            }
            !initialContactSlug.isNullOrBlank() -> vm.openContactSlug(initialContactSlug) { id, user ->
                if (notifyAfterLinkInstall) onPiLinkReminder(user.name, user.linkSubject.orEmpty())
                onOpenChat(ChatRef(id, user.name, user.id, null))
                onPiLinkConsumed()
            }
            !initialGroupCode.isNullOrBlank() -> vm.joinGroupCode(initialGroupCode) { id, name, invite ->
                onOpenChat(ChatRef(id, name, null, invite))
                onPiLinkConsumed()
            }
        }
    }

    LaunchedEffect(state.chats, state.tab) {
        if (state.chats.isNotEmpty()) {
            val array = JSONArray()
            state.chats.forEach { item ->
                array.put(JSONObject().put("id", item.id).put("title", item.title)
                    .put("preview", item.preview).put("unread", item.unread)
                    .put("isGroup", item.isGroup).put("ringColor", item.ringColor).put("avatarKey", item.avatarKey)
                    .put("otherId", item.otherId).put("inviteCode", item.inviteCode).put("isOnline", item.isOnline)
                    .put("isFavorite", item.isFavorite).put("lastAt", item.lastAt))
            }
            context.getSharedPreferences("pimsg_offline", android.content.Context.MODE_PRIVATE)
                .edit().putString("chats_${state.tab.key}", array.toString()).putString("chats", array.toString()).apply()
        }
    }

    LaunchedEffect(Unit) {
        val homeProfile = context.getSharedPreferences("pimsg_home_profile", android.content.Context.MODE_PRIVATE)
        val profilePrefs = context.getSharedPreferences("pimsg_profile_cache", android.content.Context.MODE_PRIVATE)
        runCatching {
            val cached = profilePrefs.getString("profile", null)?.let { JSONObject(it) }
            val cachedName = cached?.optString("name").orEmpty().ifBlank { homeProfile.getString("name", "O meu perfil") ?: "O meu perfil" }
            ownProfileName = cachedName
            val encoded = cached?.optString("avatar_jpeg").orEmpty()
            if (encoded.isNotBlank()) {
                val bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
                ownProfileAvatar = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else {
                val cachedKey = homeProfile.getString("avatar_key", null)
                if (!cachedKey.isNullOrBlank()) PiMsgMedia.findCached(context, cachedKey)?.let {
                    ownProfileAvatar = android.graphics.BitmapFactory.decodeFile(it.absolutePath)
                }
            }
        }
        if (!Api.hasInternet(context)) return@LaunchedEffect
        runCatching {
            val me = Api.get("/v1/me")
            ownProfileName = me.optString("name", "O meu perfil")
            val key = me.optString("avatar_key").takeIf { it.isNotBlank() && it != "null" }
            val coverKey = me.optString("profile_cover_key").takeIf { it.isNotBlank() && it != "null" }
            homeProfile.edit().putString("name", ownProfileName).putString("avatar_key", key).putString("profile_cover_key", coverKey).apply()
            if (coverKey != null) {
                val cachedCover = PiMsgMedia.findCached(context, coverKey)
                val coverFile = cachedCover ?: run {
                    val downloadedCover = Api.download("/v1/media/" + coverKey)
                    PiMsgMedia.store(context, coverKey, downloadedCover.mime, "profile-cover", downloadedCover.bytes)
                }
                ownProfileCover = android.graphics.BitmapFactory.decodeFile(coverFile.absolutePath)
            } else {
                ownProfileCover = null
            }
            if (key != null) {
                val cachedFile = PiMsgMedia.findCached(context, key)
                val file = cachedFile ?: run {
                    val downloaded = Api.download("/v1/media/$key")
                    PiMsgMedia.store(context, key, downloaded.mime, "avatar", downloaded.bytes)
                }
                ownProfileAvatar = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            }
        }
    }
    LaunchedEffect(profileTarget?.id) {
        val target = profileTarget ?: run { publicProfile = null; publicAvatar = null; publicCover = null; return@LaunchedEffect }
        profileLoading = true
        publicProfile = null
        publicAvatar = null
        publicCover = null
        publicSocialIcons = emptyMap()
        val publicCache = context.getSharedPreferences("pimsg_public_profiles", android.content.Context.MODE_PRIVATE)
        runCatching {
            val cached = publicCache.getString(target.id, null)?.let { JSONObject(it) }
            if (cached != null) {
                publicProfile = cached
                val key = cached.optString("avatar_key").takeIf { it.isNotBlank() && it != "null" }
                if (key != null) PiMsgMedia.findCached(context, key)?.let { publicAvatar = android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
                val coverKey = cached.optString("profile_cover_key").takeIf { it.isNotBlank() && it != "null" }
                if (coverKey != null) PiMsgMedia.findCached(context, coverKey)?.let { publicCover = android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
            }
        }
        if (!Api.hasInternet(context)) {
            profileLoading = false
            return@LaunchedEffect
        }
        try {
            val profile = Api.get("/v1/users/${target.id}")
            publicProfile = profile
            publicCache.edit().putString(target.id, profile.toString()).apply()
            val socialLinks = profile.optJSONArray("social_links") ?: JSONArray()
            val icons = mutableMapOf<String, android.graphics.Bitmap>()
            for (index in 0 until socialLinks.length()) {
                val link = socialLinks.optJSONObject(index)?.optString("url") ?: continue
                if (!link.startsWith("https://")) continue
                runCatching {
                    val data = Api.download("/v1/favicon?url=" + Api.encode(link))
                    android.graphics.BitmapFactory.decodeByteArray(data.bytes, 0, data.bytes.size)?.let { icons[link] = it }
                }
            }
            publicSocialIcons = icons
            val key = profile.optString("avatar_key").takeIf { it.isNotBlank() && it != "null" }
            if (key != null) runCatching {
                val downloaded = Api.download("/v1/media/$key")
                val file = PiMsgMedia.store(context, key, downloaded.mime, "avatar", downloaded.bytes)
                publicAvatar = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            }
            val coverKey = profile.optString("profile_cover_key").takeIf { it.isNotBlank() && it != "null" }
            if (coverKey != null) runCatching {
                val downloaded = Api.download("/v1/media/$coverKey")
                val file = PiMsgMedia.store(context, coverKey, downloaded.mime, "profile-cover", downloaded.bytes)
                publicCover = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            }
        } catch (_: Exception) { }
        profileLoading = false
    }
        LaunchedEffect(query) {
            delay(300)
            val phone = normalizeSearchPhone(context, query)
            vm.search(query, phone)
        }
    LaunchedEffect(searching) { if (searching) focus.requestFocus() }

    val myStories = state.myId?.let { state.stories[it] }.orEmpty()
    val otherStories = state.stories.entries
        .filter { it.key != state.myId && it.value.isNotEmpty() }
        .map { entry -> entry.value.sortedBy { it.createdAt } }
        .sortedByDescending { it.lastOrNull()?.createdAt ?: 0L }



    Column(
        Modifier.fillMaxSize().background(PiColors.Background).systemBarsPadding()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.pressed }) lastUserInteractionAt = System.currentTimeMillis()
                    }
                }
            }
    ) {
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { view.playClick(); menuOpen = true; onMenuVisibility(true) }) {
                Box(
                    Modifier.size(44.dp).border(
                        3.dp,
                        androidx.compose.ui.graphics.Brush.sweepGradient(
                            0.0f to Color(0xFFE5141F),
                            0.2f to Color(0xFFE5141F),
                            0.2f to Color(0xFFFF7A00),
                            0.4f to Color(0xFFFF7A00),
                            0.4f to Color(0xFFFFD600),
                            0.6f to Color(0xFFFFD600),
                            0.6f to Color(0xFF12A815),
                            0.8f to Color(0xFF12A815),
                            0.8f to Color(0xFF0A6CF0),
                            1.0f to Color(0xFF0A6CF0),
                        ),
                        CircleShape,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    val photo = ownProfileAvatar
                    if (photo != null) {
                        Image(
                            bitmap = photo.asImageBitmap(),
                            contentDescription = "Menu",
                            modifier = Modifier.size(36.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(PiColors.Surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                androidx.compose.material.icons.Icons.Filled.Person,
                                contentDescription = "Menu",
                                tint = PiColors.TextSecondary,
                            )
                        }
                    }
                }
            }
            if (!searching) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { view.playClick(); searching = true }) {
                    Icon(PiIcons.Search, contentDescription = "Pesquisar", tint = PiColors.White)
                }
            } else {
                Row(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp)).background(PiColors.Surface)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(PiIcons.Search, contentDescription = null, tint = PiColors.Gray, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = PiColors.White, fontSize = 16.sp),
                        cursorBrush = SolidColor(PiColors.White),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) Text("Nome, usuário, telefone ou código", color = PiColors.Gray, fontSize = 16.sp)
                                inner()
                            }
                        },
                    )
                }
                IconButton(onClick = { view.playClick(); searching = false; query = "" }) {
                    Icon(PiIcons.Close, contentDescription = "Fechar pesquisa", tint = PiColors.White)
                }
            }
        }

        val showResults = searching && query.trim().length >= 2

        val online by rememberIsOnline()
        LaunchedEffect(online) {
            if (online) {
                vm.load(silent = true)
                vm.refreshStories()
            }
        }
        if (!online) OfflineBanner()

        state.notice?.let {
            Text(
                it, color = PiColors.White, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().clickable { vm.clearNotice() }.background(PiColors.Surface).padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        if (!showResults) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Tab.values().forEach { tab ->
                    val selected = tab == state.tab
                    Column(
                        Modifier.clip(RoundedCornerShape(10.dp)).clickable { view.playClick(); vm.selectTab(tab, readCachedChats(context, tab), Api.hasInternet(context)) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            tab.label,
                            color = if (selected) PiColors.White else PiColors.Gray,
                            fontSize = 16.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.width(24.dp).height(3.dp).clip(CircleShape).background(if (selected) PiColors.White else Color.Transparent))
                    }
                }
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(state.tab, searching, showResults) {
                if (searching || showResults) return@pointerInput
                var horizontalDrag = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        horizontalDrag += dragAmount
                        change.consume()
                    },
                    onDragEnd = {
                        val tabs = Tab.values()
                        val currentIndex = tabs.indexOf(state.tab)
                        val nextIndex = when {
                            horizontalDrag <= -72f -> (currentIndex + 1).coerceAtMost(tabs.lastIndex)
                            horizontalDrag >= 72f -> (currentIndex - 1).coerceAtLeast(0)
                            else -> currentIndex
                        }
                        if (nextIndex != currentIndex) {
                            val nextTab = tabs[nextIndex]
                            vm.selectTab(nextTab, readCachedChats(context, nextTab), Api.hasInternet(context))
                        }
                        horizontalDrag = 0f
                    },
                    onDragCancel = { horizontalDrag = 0f },
                )
            }
        ) {
            val visibleChats = remember(state.chats, pinnedIds, listVersion) { ChatListPrefs.arrange(context, state.chats) }
            when {
                showResults -> LazyColumn(Modifier.fillMaxSize()) {
                    if (state.searching && state.results.isEmpty() && state.groupResults.isEmpty()) {
                        item { Hint("A pesquisar...") }
                    } else if (state.results.isEmpty() && state.groupResults.isEmpty() && state.searchPhone != null) {
                        item {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("Esta pessoa ainda não usa o PiMsg", color = PiColors.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                state.searchPhone?.let { phone ->
                                    TextButton(onClick = { openSmsInvite(context, phone, ownProfileName) }) {
                                        Text("Convidar", color = PiColors.White, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    } else if (state.results.isEmpty() && state.groupResults.isEmpty()) {
                        item { Hint("Nenhum resultado. Confira o nome ou o código.") }
                    }
                    items(state.results, key = { "u" + it.id }) { u ->
                        PersonRow(
                            title = u.name,
                            subtitle = u.bio?.takeIf { it.isNotBlank() } ?: (u.linkSubject?.let { "Assunto: $it" } ?: "Ver perfil"),
                            ring = null, unread = 0, avatarKey = u.avatarKey,
                            onClick = { profileTarget = u },
                        )
                    }
                    items(state.groupResults, key = { "g" + it.id }) { g ->
                        PersonRow(title = g.name, subtitle = "Grupo, toque para entrar", ring = null, unread = 0, isGroup = true, onClick = { joinTarget = g })
                    }
                }
                state.loading || (initialSkeleton && state.chats.isEmpty()) -> Column { repeat(8) { ChatRowSkeleton() } }
                state.error != null -> Hint(state.error!!)
                visibleChats.isEmpty() -> EmptyTabState(
                    tab = state.tab,
                    onOpenBots = onOpenBots,
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(visibleChats, key = { it.id }) { c ->
                        val stories = c.otherId?.let { state.stories[it] }.orEmpty()
                        PersonRow(
                            title = c.title, subtitle = when {
                                !c.isTyping -> c.preview
                                c.inviteCode != null && c.typingName != null -> "${c.typingName} está a escrever..."
                                else -> "A escrever..."
                            }, unread = c.unread,
                            ring = if (stories.isNotEmpty()) parseColor(c.ringColor) else null,
                            onAvatarClick = if (stories.isNotEmpty()) ({ onOpenStories(stories) }) else null,
                            isOnline = c.isOnline,
                            avatarKey = c.avatarKey,
                            isGroup = c.isGroup,
                            isPinned = c.id in pinnedIds,
                            onLongClick = { view.playClick(); actionChat = c },
                            onClick = { onOpenChat(ChatRef(c.id, c.title, c.otherId, c.inviteCode)) },
                        )
                    }
                }
            }
        }

        Box(
            Modifier.fillMaxWidth().padding(top = 2.dp, end = 16.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(PiColors.SurfaceHigh)
                        .clickable {
                            pickStory.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        }
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        androidx.compose.material.icons.Icons.Outlined.PhotoCamera,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                    Text("Story", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        val storyGroups = listOf(myStories).filter { it.isNotEmpty() } + otherStories
        Image(
            painterResource(R.drawable.pimsg_logo), contentDescription = "PiMsg",
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(top = if (storyGroups.isEmpty()) 14.dp else 6.dp, bottom = if (storyGroups.isEmpty()) 14.dp else 6.dp).height(26.dp),
        )
        if (storyGroups.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                storyGroups.forEach { group ->
                    val story = group.last()
                    val mine = story.userId == state.myId
                    val ring = if (!mine && group.any { !it.viewed }) Color(0xFF0A6CF0) else Color(0xFF55565C)
                    Column(
                        Modifier.width(68.dp).clip(RoundedCornerShape(10.dp)).clickable { view.playClick(); onOpenStories(group) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(60.dp).border(2.5.dp, ring, CircleShape).padding(5.dp)) {
                            CachedAvatar(avatarKey = story.avatarKey, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(if (mine) "O meu story" else story.userName, color = PiColors.White, fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    if (menuOpen) {
        MenuSheet(
            hasMyStory = myStories.isNotEmpty(),
            profileName = ownProfileName,
            profileAvatar = ownProfileAvatar,
            profileCover = ownProfileCover,
            profilePlan = ownPlan,
            onPickCover = { pickProfileCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onDismiss = { menuOpen = false; onMenuVisibility(false) },
            onItem = { key ->
                when (key) {
                    "terms", "privacy", "refund", "support" -> openUrl(context, "$SITE/$key")
                    "newstory" -> pickStory.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    "mystory" -> onOpenStories(myStories)
                    "newgroup" -> { newGroupName = ""; newGroupOpen = true }
                    "signout" -> onSignOut()
                    else -> onNavigate(key)
                }
            },
        )
    }

    actionChat?.let { chat ->
        ChatActionsDialog(
            chat = chat,
            pinned = chat.id in pinnedIds,
            onDismiss = { actionChat = null },
            onPin = {
                ChatListPrefs.setPinned(context, chat.id, chat.id !in pinnedIds)
                pinnedIds = ChatListPrefs.pinned(context)
                actionChat = null
            },
            onFavorite = { vm.setFavorite(chat.id, !chat.isFavorite); actionChat = null },
            onRead = { vm.markRead(chat.id); actionChat = null },
            onDelete = {
                ChatListPrefs.delete(context, chat.id, chat.lastAt)
                pinnedIds = ChatListPrefs.pinned(context)
                listVersion++
                actionChat = null
            },
            onLeave = { vm.leaveGroup(chat.id); actionChat = null },
        )
    }

    coverCropSource?.let { source ->
        ImageCropDialog(
            bitmap = source,
            aspectRatio = 16f / 9f,
            title = "Ajustar fotografia de capa",
            onDismiss = { coverCropSource = null },
            onConfirm = { cropped ->
                coverCropSource = null
                scope.launch {
                    try {
                        val uploaded = uploadBitmap(context, cropped, "profile-cover.jpg")
                        Api.patch("/v1/me/media", JSONObject().put("profile_cover_media_id", uploaded.id))
                        val downloaded = Api.download("/v1/media/${uploaded.id}")
                        val cached = PiMsgMedia.store(context, uploaded.id, downloaded.mime, "profile-cover", downloaded.bytes)
                        ownProfileCover = android.graphics.BitmapFactory.decodeFile(cached.absolutePath)
                        context.getSharedPreferences("pimsg_home_profile", android.content.Context.MODE_PRIVATE)
                            .edit().putString("profile_cover_key", uploaded.id).apply()
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, "Não foi possível guardar a fotografia de capa.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            },
        )
    }

    profileTarget?.let { target ->
        val profile = publicProfile
        fun field(key: String) = profile?.optString(key)?.takeIf { it.isNotBlank() && it != "null" }
        val azul = Color(0xFF0A6CF0)
        val cartao = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PiColors.Surface).padding(16.dp)
        androidx.activity.compose.BackHandler { profileTarget = null }
        Column(
            Modifier.fillMaxSize().background(PiColors.Background)
                .pointerInput(Unit) { detectTapGestures { } }
                .systemBarsPadding().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(208.dp)) {
                Box(Modifier.fillMaxWidth().height(156.dp).background(PiColors.SurfaceHigh)) {
                    publicCover?.let { Image(it.asImageBitmap(), contentDescription = "Fotografia de capa", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                PiBackButton({ profileTarget = null }, Modifier.align(Alignment.TopStart).padding(8.dp))
                Box(
                    Modifier.align(Alignment.BottomCenter).size(108.dp).clip(CircleShape)
                        .background(PiColors.Background).border(3.dp, azul, CircleShape).padding(7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val photo = publicAvatar
                    if (photo != null) Image(photo.asImageBitmap(), contentDescription = "Fotografia do perfil", modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                    else Icon(androidx.compose.material.icons.Icons.Filled.Person, contentDescription = "Avatar", tint = PiColors.Gray, modifier = Modifier.size(52.dp))
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(field("name") ?: target.name, color = PiColors.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (profile?.optBoolean("verified_badge") == true) VerifiedBadge()
                }
                if (profile?.optBoolean("professional_profile") == true) {
                    Text("Perfil profissional", color = Color(0xFF8AB4F8), fontSize = 12.sp,
                        modifier = Modifier.clip(CircleShape).background(azul.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 5.dp))
                }
                field("bio")?.let { Text(it, color = PiColors.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center) }
                TextButton(
                    enabled = !profileLoading && profile != null,
                    onClick = {
                        vm.openDirect(target) { id -> profileTarget = null; searching = false; query = ""; onOpenChat(ChatRef(id, target.name, target.id, null)) }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(azul),
                ) { Text("Adicionar contacto", color = Color.White, fontWeight = FontWeight.SemiBold) }
                if (profileLoading) Text("A carregar perfil...", color = PiColors.TextSecondary)
                else if (profile == null) Text("Não foi possível carregar as informações deste perfil. Verifique a ligação à internet e tente novamente.", color = PiColors.TextSecondary, textAlign = TextAlign.Center)
                else {
                    field("phone")?.let { phone ->
                        Column(cartao, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Contacto", color = PiColors.TextSecondary, fontSize = 12.sp)
                            Text(phone, color = PiColors.White, fontSize = 16.sp)
                        }
                    }
                    val links = profile.optJSONArray("social_links") ?: JSONArray()
                    val items = (0 until links.length()).mapNotNull { links.optJSONObject(it) }
                        .filter { it.optString("url").startsWith("https://") }
                    if (items.isNotEmpty()) {
                        Column(cartao, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Ligações", color = PiColors.TextSecondary, fontSize = 12.sp)
                            items.forEach { item ->
                                val link = item.optString("url")
                                Row(Modifier.fillMaxWidth().clickable { openUrl(context, link) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    publicSocialIcons[link]?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.size(22.dp).clip(CircleShape)) }
                                    Text(item.optString("label"), color = PiColors.White, fontSize = 15.sp)
                                }
                            }
                        }
                    }
                    field("intro_video_key")?.let { video ->
                        Text("Ver vídeo de apresentação", color = PiColors.White, textAlign = TextAlign.Center,
                            modifier = cartao.clickable { openUrl(context, "$SITE/public-media/$video") })
                    }
                }
            }
        }
    }
    joinTarget?.let { g ->
        AlertDialog(
            onDismissRequest = { joinTarget = null },
            containerColor = PiColors.Surface,
            title = { Text(g.name, color = PiColors.White) },
            text = {
                Text(
                    (g.description?.let { "$it\n\n" } ?: "") + "Quer ver as mensagens anteriores do grupo? Os ficheiros nunca são descarregados sozinhos.",
                    color = PiColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val code = query.trim()
                    joinTarget = null
                    vm.joinGroup(code, true) { id -> searching = false; query = ""; onOpenChat(ChatRef(id, g.name, null, code.uppercase())) }
                }) { Text("Com histórico", color = PiColors.White) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        val code = query.trim()
                        joinTarget = null
                        vm.joinGroup(code, false) { id -> searching = false; query = ""; onOpenChat(ChatRef(id, g.name, null, code.uppercase())) }
                    }) { Text("Sem histórico", color = PiColors.White) }
                    TextButton(onClick = { joinTarget = null }) { Text("Cancelar", color = PiColors.Gray) }
                }
            },
        )
    }

    if (newGroupOpen) {
        AlertDialog(
            onDismissRequest = { newGroupOpen = false },
            containerColor = PiColors.Surface,
            title = { Text("Novo grupo", color = PiColors.White) },
            text = {
                OutlinedTextField(
            shape = RoundedCornerShape(22.dp),
                    value = newGroupName, onValueChange = { newGroupName = it.take(60) }, singleLine = true,
                    label = { Text("Nome do grupo") }, colors = piFieldColors(),
                )
            },
            confirmButton = {
                TextButton(enabled = newGroupName.isNotBlank(), onClick = {
                    val name = newGroupName
                    newGroupOpen = false
                    vm.createGroup(name) { id, invite -> onOpenChat(ChatRef(id, name.trim(), null, invite)) }
                }) { Text("Criar", color = PiColors.White) }
            },
            dismissButton = { TextButton(onClick = { newGroupOpen = false }) { Text("Cancelar", color = PiColors.Gray) } },
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = PiColors.Gray, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(28.dp))
}

// Linha de conversa. O circulo colorido aparece quando a pessoa tem story ativo; tocar nele abre o story.
@Composable
private fun CachedAvatar(avatarKey: String?, modifier: Modifier = Modifier, isGroup: Boolean = false) {
    val context = LocalContext.current
    var bitmap by remember(avatarKey) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(avatarKey) {
        val key = avatarKey ?: return@LaunchedEffect
        val cached = PiMsgMedia.findCached(context, key)
        if (cached != null) bitmap = android.graphics.BitmapFactory.decodeFile(cached.absolutePath)
        if (Api.hasInternet(context)) {
            runCatching {
                val data = Api.download("/v1/media/$key")
                val file = PiMsgMedia.store(context, key, data.mime, "avatar", data.bytes)
                bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            }
        }
    }
    if (bitmap != null) {
        Image(bitmap!!.asImageBitmap(), contentDescription = "Fotografia do contacto",
            modifier = modifier.clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Image(painterResource(if (isGroup) R.drawable.default_group else R.drawable.default_avatar), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = modifier.clip(CircleShape))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonRow(
    title: String,
    subtitle: String,
    unread: Int,
    ring: Color?,
    onClick: () -> Unit,
    onAvatarClick: (() -> Unit)? = null,
    isOnline: Boolean = false,
    avatarKey: String? = null,
    isGroup: Boolean = false,
    isPinned: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var avatar = if (ring != null) Modifier.border(2.5.dp, ring, CircleShape).padding(4.dp) else Modifier.padding(4.dp)
        if (onAvatarClick != null) avatar = avatar.clip(CircleShape).clickable(onClick = onAvatarClick)
        Box(avatar) {
            CachedAvatar(avatarKey = avatarKey, modifier = Modifier.size(48.dp), isGroup = isGroup)
            if (isOnline) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape)
                        .background(Color(0xFF36A3FF)).border(2.dp, PiColors.Background, CircleShape)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = PiColors.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = PiColors.TextSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isPinned) {
            Icon(androidx.compose.material.icons.Icons.Filled.PushPin, contentDescription = "Fixada",
                tint = PiColors.Gray, modifier = Modifier.padding(end = 8.dp).size(16.dp))
        }
        if (unread > 0) {
            Box(
                Modifier.clip(CircleShape).background(PiColors.White).padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) { Text(unread.toString(), color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}
