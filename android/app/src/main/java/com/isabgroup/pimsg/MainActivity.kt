package com.isabgroup.pimsg

import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.facebook.CallbackManager
import com.google.firebase.auth.FirebaseAuth
import com.isabgroup.pimsg.auth.AuthScreen
import com.isabgroup.pimsg.data.PiMsgMedia
import com.isabgroup.pimsg.chat.ChatRef
import com.isabgroup.pimsg.chat.ChatScreen
import com.isabgroup.pimsg.home.HomeScreen
import com.isabgroup.pimsg.home.StoryItem
import com.isabgroup.pimsg.home.StoryViewer
import com.isabgroup.pimsg.screens.LinksScreen
import com.isabgroup.pimsg.screens.PiBotScreen
import com.isabgroup.pimsg.screens.PiMsgBusinessScreen
import com.isabgroup.pimsg.screens.ProfileScreen
import com.isabgroup.pimsg.screens.QrScreen
import com.isabgroup.pimsg.screens.SecurityScreen
import com.isabgroup.pimsg.screens.SettingsScreen
import com.isabgroup.pimsg.screens.StorageDataScreen
import com.isabgroup.pimsg.screens.DesktopDevicesScreen
import com.isabgroup.pimsg.screens.ToolsScreen
import com.isabgroup.pimsg.screens.AccessibilityScreen
import com.isabgroup.pimsg.ui.PiI18n
import com.isabgroup.pimsg.ui.PiColors
import com.isabgroup.pimsg.ui.PiMsgTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.rememberCoroutineScope
import java.net.HttpURLConnection
import java.net.URL

data class PendingPiLink(val type: String, val value: String, val notifyOnOpen: Boolean = false)

class MainActivity : ComponentActivity() {

    // Atualização dentro da app (só funciona em instalações feitas pela Play Store).
    private val updateManager by lazy { AppUpdateManagerFactory.create(this) }
    private val updateLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }

    private fun checkForUpdate(onlyResume: Boolean) {
        updateManager.appUpdateInfo.addOnSuccessListener { info ->
            val interrupted = info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            val available = !onlyResume && info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
            if ((interrupted || available) && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                updateManager.startUpdateFlowForResult(
                    info, updateLauncher, AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build(),
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkForUpdate(onlyResume = true)
    }

    val facebookCallbackManager: CallbackManager by lazy { CallbackManager.Factory.create() }

    var pendingPiLink by mutableStateOf<PendingPiLink?>(null)
        private set

    private fun savePiLink(link: PendingPiLink) {
        pendingPiLink = link
        getSharedPreferences("pimsg_pilink", MODE_PRIVATE).edit()
            .putString("type", link.type)
            .putString("value", link.value)
            .putBoolean("notify_on_open", link.notifyOnOpen)
            .apply()
    }

    fun clearPendingPiLink() {
        pendingPiLink = null
        getSharedPreferences("pimsg_pilink", MODE_PRIVATE).edit()
            .remove("type")
            .remove("value")
            .remove("notify_on_open")
            .apply()
    }

    fun showPiLinkReminder(name: String, subject: String) {
        val prefs = getSharedPreferences("pimsg_pilink", MODE_PRIVATE)
        prefs.edit()
            .putString("reminder_name", name.take(80))
            .putString("reminder_subject", subject.take(180))
            .putBoolean("reminder_pending", true)
            .apply()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 741)
            return
        }
        postPiLinkReminder()
    }

    private fun postPiLinkReminder() {
        val prefs = getSharedPreferences("pimsg_pilink", MODE_PRIVATE)
        if (!prefs.getBoolean("reminder_pending", false)) return
        val name = prefs.getString("reminder_name", "alguém") ?: "alguém"
        val subject = prefs.getString("reminder_subject", "").orEmpty()
        prefs.edit().putBoolean("reminder_pending", false).apply()

        val channelId = "pimsg_link_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Lembretes de conversa",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "Lembretes de conversas iniciadas através de links PiMsg." }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openApp = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 741, openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val message = if (subject.isBlank()) "Abre o PiMsg para continuares a conversa." else "Assunto: $subject"
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle("Converse com $name")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(this).notify(741, notification)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 741) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                postPiLinkReminder()
            } else {
                getSharedPreferences("pimsg_pilink", MODE_PRIVATE).edit()
                    .putBoolean("reminder_pending", false).apply()
            }
        }
    }

    private fun parsePiLinkIntent(source: Intent?) {
        val uri = source?.data ?: return
        if (uri.scheme != "https" || uri.host != "pimsg.tchilopop.com") return
        getSharedPreferences("pimsg_pilink", MODE_PRIVATE).edit()
            .putBoolean("referrer_processed", true)
            .apply()
        val parts = uri.pathSegments
        if (parts.size != 2) return
        when (parts[0]) {
            "u" -> if (parts[1].matches(Regex("[a-z0-9]{6,16}"))) {
                savePiLink(PendingPiLink("contact_slug", parts[1]))
            }
            "g" -> if (parts[1].matches(Regex("[A-Za-z0-9]{4,12}"))) {
                savePiLink(PendingPiLink("group", parts[1]))
            }
        }
    }

    private fun readInstallReferrer() {
        val prefs = getSharedPreferences("pimsg_pilink", MODE_PRIVATE)
        if (pendingPiLink != null || prefs.getBoolean("referrer_processed", false)) return
        val client = InstallReferrerClient.newBuilder(this).build()
        try {
            client.startConnection(object : InstallReferrerStateListener {
                override fun onInstallReferrerSetupFinished(responseCode: Int) {
                    try {
                        if (responseCode == InstallReferrerClient.InstallReferrerResponse.OK) {
                            prefs.edit().putBoolean("referrer_processed", true).apply()
                        }
                        if (responseCode == InstallReferrerClient.InstallReferrerResponse.OK && pendingPiLink == null) {
                            val raw = client.installReferrer.installReferrer
                            val query = Uri.parse("https://referrer.invalid/?$raw")
                            val type = query.getQueryParameter("pimsg_type")
                            val code = query.getQueryParameter("pimsg_code")
                            if (!code.isNullOrBlank() && code.matches(Regex("[A-Za-z0-9]{4,16}"))) {
                                val route = when (type) {
                                    "contact" -> PendingPiLink("contact_code", code.uppercase(), true)
                                    "group" -> PendingPiLink("group", code.uppercase(), true)
                                    else -> null
                                }
                                route?.let { runOnUiThread { if (pendingPiLink == null) savePiLink(it) } }
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        runCatching { client.endConnection() }
                    }
                }

                override fun onInstallReferrerServiceDisconnected() = Unit
            })
        } catch (_: Exception) {
            runCatching { client.endConnection() }
        }
    }

    /** Conversa pedida ao tocar numa notificação. */
    var pendingChat by mutableStateOf<ChatRef?>(null)

    private fun parseChatIntent(intent: Intent) {
        val id = intent.getStringExtra("open_chat_id") ?: return
        pendingChat = ChatRef(
            id,
            intent.getStringExtra("open_chat_title").orEmpty(),
            intent.getStringExtra("open_chat_other")?.takeIf { it.isNotBlank() },
            intent.getStringExtra("open_chat_invite")?.takeIf { it.isNotBlank() },
        )
        intent.removeExtra("open_chat_id")
    }

    /** Conteúdo recebido via share (texto/ficheiros de outras apps). */
    var pendingShare by mutableStateOf<ShareIncoming?>(null)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        AppConfigSync.refresh(applicationContext)
        if (savedInstanceState == null) parseChatIntent(intent)
        if (savedInstanceState == null) checkForUpdate(onlyResume = false)
        PiI18n.init(this)
        runCatching { PiMsgMedia.ensureFolders(this) }
        // Evita zoom de sistema na interface
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        pendingShare = intent.parseShare()
        pendingPiLink = getSharedPreferences("pimsg_pilink", MODE_PRIVATE).let { prefs ->
            val type = prefs.getString("type", null)
            val value = prefs.getString("value", null)
            if (type != null && value != null) PendingPiLink(type, value, prefs.getBoolean("notify_on_open", false)) else null
        }
        parsePiLinkIntent(intent)
        readInstallReferrer()
        // Mantém permissão de leitura nos URIs partilhados enquanto a Activity existir
        intent?.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { uri ->
                    try {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    } catch (_: SecurityException) {
                        // Alguns providers só dão permissão temporária — ok
                    }
                }
            }
        }
        intent?.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)?.let { uri ->
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) { }
        }
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        setContent { PiMsgTheme { AppRoot(activity = this) } }
    }

    @Deprecated("Facebook SDK callback bridge")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        facebookCallbackManager.onActivityResult(requestCode, resultCode, data)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseChatIntent(intent)
        pendingShare = intent.parseShare()
        parsePiLinkIntent(intent)
    }

    fun clearShare() {
        pendingShare = null
    }
}

private sealed interface Screen {
    data object Home : Screen
    data object HomeMenu : Screen
    data class Chat(val ref: ChatRef) : Screen
    data object Profile : Screen
    data object QR : Screen
    data object Settings : Screen
    data object StorageData : Screen
    data object Security : Screen
    data object DesktopDevices : Screen
    data object Links : Screen
    data object PiBot : Screen
    data object Business : Screen
    data object Tools : Screen
    data object Accessibility : Screen
    data class Stories(val items: List<StoryItem>) : Screen
}

@Composable
private fun AppRoot(activity: MainActivity) {
    var signedIn by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser != null) }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var backStack by remember { mutableStateOf<List<Screen>>(emptyList()) }
    val remoteConfig by AppConfigSync.config.collectAsState()
    var announcementDismissed by remember { mutableStateOf(false) }

    fun navigateTo(destination: Screen) {
        if (destination != screen) {
            backStack = backStack + screen
            screen = destination
        }
    }

    // As opções do menu principal pertencem à Home. Ao abri-las,
    // garantimos que Voltar regressa à Home, sem recuperar um chat antigo.
    fun navigateFromHomeMenu(destination: Screen) {
        if (destination != screen) {
            backStack = backStack + Screen.HomeMenu
            screen = destination
        }
    }

    fun goBack() {
        if (backStack.isNotEmpty()) {
            screen = backStack.last()
            backStack = backStack.dropLast(1)
        } else {
            screen = Screen.Home
        }
    }
    var splash by remember { mutableStateOf(true) }
    var invalidClock by remember { mutableStateOf(false) }
    var checkingClock by remember { mutableStateOf(false) }
    var largeText by remember { mutableStateOf(activity.getSharedPreferences("pimsg_accessibility", android.content.Context.MODE_PRIVATE).getBoolean("large_text", false)) }
    val scope = rememberCoroutineScope()

    suspend fun verifyClock() {
        // Sem Internet não há como comparar a hora: abre logo as conversas guardadas (como o WhatsApp).
        if (!com.isabgroup.pimsg.data.Api.hasInternet(activity)) {
            invalidClock = false
            return
        }
        checkingClock = true
        invalidClock = withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("https://www.google.com/generate_204").openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 5000
                    readTimeout = 5000
                    useCaches = false
                }
                connection.connect()
                val serverDate = connection.getHeaderFieldDate("Date", -1L)
                serverDate > 0L && kotlin.math.abs(System.currentTimeMillis() - serverDate) > 5 * 60 * 1000L
            } catch (_: Exception) {
                false
            } finally {
                connection?.disconnect()
            }
        }
        checkingClock = false
    }

    LaunchedEffect(Unit) { delay(1600); splash = false }
    LaunchedEffect(splash) {
        if (!splash) verifyClock()
    }
    LaunchedEffect(activity.pendingChat, signedIn) {
        val chat = activity.pendingChat
        if (chat != null && signedIn) {
            navigateTo(Screen.Chat(chat))
            activity.pendingChat = null
        }
    }
    LaunchedEffect(activity.pendingPiLink, signedIn) {
        if (activity.pendingPiLink != null && signedIn) { screen = Screen.Home; backStack = emptyList() }
    }

    fun signOut() {
        FirebaseAuth.getInstance().signOut()
        activity.getSharedPreferences("pimsg_local", android.content.Context.MODE_PRIVATE).edit().remove("my_id").apply()
        activity.getSharedPreferences("pimsg_offline", android.content.Context.MODE_PRIVATE).edit().clear().apply()
        activity.getSharedPreferences("pimsg_home_profile", android.content.Context.MODE_PRIVATE).edit().clear().apply()
        activity.getSharedPreferences("pimsg_profile_cache", android.content.Context.MODE_PRIVATE).edit().clear().apply()
        activity.getSharedPreferences("pimsg_public_profiles", android.content.Context.MODE_PRIVATE).edit().clear().apply()
        signedIn = false
        screen = Screen.Home
        backStack = emptyList()
        activity.clearShare()
    }

    val baseDensity = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, if (largeText) baseDensity.fontScale * 1.15f else baseDensity.fontScale)) {
    Crossfade(targetState = splash, label = "splash") { showing ->
        when {
            showing -> SplashScreen()
            checkingClock -> Box(Modifier.fillMaxSize().background(PiColors.Background))
            invalidClock -> TelaDataIncorreta(
                onVerificarNovamente = { scope.launch { verifyClock() } }
            )
            !signedIn -> AuthScreen(onSignedIn = { signedIn = true })
            else -> {
                BackHandler(enabled = screen != Screen.Home || backStack.isNotEmpty()) { goBack() }
                when (val s = screen) {
                    is Screen.Home, is Screen.HomeMenu -> HomeScreen(
                        openMenuOnStart = s is Screen.HomeMenu,
                        // O ecrã atual acompanha o menu: ao fechar, deixa de ser o destino do Voltar.
                        onMenuVisibility = { open -> screen = if (open) Screen.HomeMenu else Screen.Home },
                        onOpenBots = { navigateTo(Screen.PiBot) },
                        onSignOut = ::signOut,
                        onOpenChat = { navigateTo(Screen.Chat(it)) },
                        onOpenStories = { navigateTo(Screen.Stories(it)) },
                        onNavigate = { key ->
                            when (key) {
                                "profile" -> navigateFromHomeMenu(Screen.Profile)
                                "qr" -> navigateFromHomeMenu(Screen.QR)
                                "settings" -> navigateFromHomeMenu(Screen.Settings)
                                "devices" -> navigateFromHomeMenu(Screen.DesktopDevices)
                                "links" -> navigateFromHomeMenu(Screen.Links)
                                "bot" -> navigateFromHomeMenu(Screen.PiBot)
                                "business" -> navigateFromHomeMenu(Screen.Business)
                                "tools" -> navigateFromHomeMenu(Screen.Tools)
                                "accessibility" -> navigateFromHomeMenu(Screen.Accessibility)
                            }
                        },
                        initialContactCode = activity.pendingPiLink?.takeIf { it.type == "contact_code" }?.value,
                        initialContactSlug = activity.pendingPiLink?.takeIf { it.type == "contact_slug" }?.value,
                        initialGroupCode = activity.pendingPiLink?.takeIf { it.type == "group" }?.value,
                        notifyAfterLinkInstall = activity.pendingPiLink?.notifyOnOpen == true,
                        onPiLinkReminder = activity::showPiLinkReminder,
                        onPiLinkConsumed = activity::clearPendingPiLink,
                    )
                    is Screen.Chat -> ChatScreen(
                        ref = s.ref,
                        onBack = {
                            goBack()
                            activity.clearShare()
                        },
                        pendingShare = activity.pendingShare,
                        onShareConsumed = { activity.clearShare() },
                        onOpenBots = { navigateTo(Screen.PiBot) },
                    )
                    is Screen.Profile -> ProfileScreen(
                        onBack = { goBack() },
                        onOpenChat = { navigateTo(Screen.Chat(it)) },
                    )
                    is Screen.QR -> QrScreen(
                        onBack = { goBack() },
                        onOpenChat = { navigateTo(Screen.Chat(it)) },
                    )
                    is Screen.Settings -> SettingsScreen(onBack = { goBack() }, onSignOut = ::signOut, onSecurity = { navigateTo(Screen.Security) }, onStorageData = { navigateTo(Screen.StorageData) }, onDevices = { navigateTo(Screen.DesktopDevices) })
                    is Screen.StorageData -> StorageDataScreen(onBack = { goBack() })
                    is Screen.DesktopDevices -> DesktopDevicesScreen(onBack = { goBack() })
                    is Screen.Security -> SecurityScreen(onBack = { goBack() })
                    is Screen.Links -> LinksScreen(onBack = { goBack() })
                    is Screen.PiBot -> PiBotScreen(onBack = { goBack() }, onPlans = { Unit })
                    is Screen.Business -> PiMsgBusinessScreen(
                        onBack = { goBack() },
                        onPlans = { Unit },
                        onLinks = { navigateTo(Screen.Links) },
                        onBots = { navigateTo(Screen.PiBot) },
                    )
                    is Screen.Tools -> ToolsScreen(
                        onBack = { goBack() },
                        onQr = { navigateTo(Screen.QR) },
                        onPiBot = { navigateTo(Screen.PiBot) },
                        onLinks = { navigateTo(Screen.Links) },
                        onPlans = { Unit },
                    )
                    is Screen.Accessibility -> AccessibilityScreen(
                        onBack = { goBack() },
                        onLargeTextChanged = { largeText = it },
                    )
                    is Screen.Stories -> StoryViewer(stories = s.items, onClose = { goBack() })
                }
            }
        }
    }
    }
    val announcement = remoteConfig?.optJSONObject("presentation")?.optJSONObject("announcement")
    val announcementTitle = announcement?.optString("title")?.takeIf { !it.isNullOrBlank() }
    val announcementMessage = announcement?.optString("message")?.takeIf { !it.isNullOrBlank() }
    if (!announcementDismissed && announcementTitle != null && announcementMessage != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { announcementDismissed = true },
            title = { androidx.compose.material3.Text(announcementTitle) },
            text = { androidx.compose.material3.Text(announcementMessage) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { announcementDismissed = true }) {
                    androidx.compose.material3.Text("Entendi")
                }
            },
        )
    }
}

@Composable
private fun SplashScreen() {
    Box(Modifier.fillMaxSize().background(PiColors.Background)) {
        Image(
            painterResource(R.drawable.splash),
            contentDescription = "PiMsg",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
    }
}
