package com.isabgroup.pimsg.home

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.border
import com.isabgroup.pimsg.ui.PiBackButton
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.isabgroup.pimsg.ui.PiText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.isabgroup.pimsg.ui.PiColors
import com.isabgroup.pimsg.ui.PiIcons
import com.isabgroup.pimsg.ui.PiBotAvatar
import com.isabgroup.pimsg.ui.playClick
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.launch

private data class MenuEntry(val key: String, val label: String, val description: String? = null)

private val account = listOf(
    MenuEntry("qr", "Código QR", "Partilhe o seu perfil de forma simples e rápida."),
    MenuEntry("links", "Meus links", "Crie links e acompanhe as respostas recebidas."),
    MenuEntry("plans", "Planos PiMsg", "Conheça os benefícios e escolha o plano ideal para si."),
    MenuEntry("payments", "Pedidos e Pagamentos", "Consulte as suas assinaturas e o histórico de compras."),
)
private val business = listOf(
    MenuEntry("business", "PiMsg Business", "Organize a comunicação e as ferramentas do seu negócio."),
)
private val create = listOf(
    MenuEntry("newgroup", "Criar grupo"),
)
private val app = listOf(
    MenuEntry("tools", "Ferramentas", "Aceda a recursos úteis para o seu dia a dia."),
    MenuEntry("accessibility", "Acessibilidade", "Adapte a aplicação às suas necessidades."),
    MenuEntry("bot", "PiBot", "Obtenha ajuda e respostas com o assistente do PiMsg."),
    MenuEntry("settings", "Definições", "Gira a sua conta, privacidade e preferências."),
)

// O menu principal mostra o perfil no topo. Termos e políticas ficam dentro de Definições.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(
    hasMyStory: Boolean,
    profileName: String,
    profileAvatar: Bitmap?,
    profileCover: Bitmap?,
    profilePlan: String,
    onPickCover: () -> Unit,
    onDismiss: () -> Unit,
    onItem: (String) -> Unit,
) {
    fun close(after: () -> Unit = {}) {
        onDismiss(); after()
    }
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    @Composable
    fun Heading(value: String) {
        Text(value, color = PiColors.Gray, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, top = 18.dp, bottom = 4.dp))
    }
    val view = LocalView.current
    @Composable
    fun Entry(entry: MenuEntry) {
        Row(
            Modifier.fillMaxWidth().clickable { view.playClick(); close { onItem(entry.key) } }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0A6CF0).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            when (entry.key) {
                "bot" -> PiBotAvatar(size = 25.dp)
                "plans" -> Icon(Icons.Filled.CardGiftcard, contentDescription = "Planos PiMsg", tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                "payments" -> Icon(Icons.Filled.CreditCard, contentDescription = "Pedidos e Pagamentos", tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                "business" -> Icon(Icons.Filled.Storefront, contentDescription = "PiMsg Business", tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                "settings" -> Icon(Icons.Filled.Settings, contentDescription = null, tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                "links" -> Icon(Icons.Filled.Link, contentDescription = "Meus links", tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                "newgroup" -> Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                "qr" -> Icon(Icons.Filled.QrCode2, contentDescription = "Código QR", tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                "tools" -> Icon(Icons.Filled.Build, contentDescription = "Ferramentas", tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                "accessibility" -> Icon(Icons.Filled.AccessibilityNew, contentDescription = "Acessibilidade", tint = Color(0xFF5AA2FF), modifier = Modifier.size(22.dp))
                else -> Spacer(Modifier.size(24.dp))
            }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(entry.label, color = PiColors.White, fontSize = 16.sp)
                entry.description?.let { description ->
                    Text(
                        description,
                        color = PiColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Text("›", color = PiColors.Gray, fontSize = 22.sp)
        }
    }
    @Composable
    fun Group(entries: List<MenuEntry>) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(PiColors.Surface)) {
            entries.forEach { Entry(it) }
        }
    }
    Column(
        Modifier.fillMaxSize().background(PiColors.Background)
            .pointerInput(Unit) { detectTapGestures { } }
            .systemBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PiBackButton(onDismiss)
            Text("Menu", color = PiColors.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            val language = java.util.Locale.getDefault().language
            val planLabel = when {
                profilePlan.startsWith("business") -> "Business"
                profilePlan.startsWith("pro") -> "Pro"
                profilePlan.startsWith("plus") -> "Plus"
                else -> when (language) {
                    "en" -> "Free"
                    "es" -> "Gratis"
                    "fr" -> "Gratuit"
                    else -> "Grátis"
                }
            }
            Box(Modifier.fillMaxWidth().height(190.dp)) {
                if (profileCover != null) {
                    Image(profileCover.asImageBitmap(), contentDescription = "Capa do perfil",
                        modifier = Modifier.fillMaxSize().clickable { view.playClick(); onPickCover() }, contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize().background(PiColors.SurfaceHigh).clickable { view.playClick(); onPickCover() })
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)))
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDFF6E3))
                        .clickable { view.playClick(); close { onItem("plans") } }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF238447), modifier = Modifier.size(14.dp))
                    Text("Plano $planLabel", color = Color(0xFF176B35), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { view.playClick(); onPickCover() }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = "Alterar capa", tint = PiColors.White)
                }
                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .clickable { view.playClick(); close { onItem("profile") } }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(Modifier.size(72.dp).border(3.dp, Color(0xFF0A6CF0), CircleShape).padding(5.dp).clip(CircleShape).background(PiColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                        if (profileAvatar != null) {
                            Image(profileAvatar.asImageBitmap(), contentDescription = "A minha fotografia de perfil",
                                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Filled.Person, contentDescription = "Perfil", tint = PiColors.Gray, modifier = Modifier.size(36.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(profileName.ifBlank { "O meu perfil" }, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("Ver e editar perfil", color = Color(0xFF9CC5FF), fontSize = 13.sp)
                    }
                    Text("›", color = Color.White, fontSize = 26.sp)
                }
            }
            if (hasMyStory) Group(listOf(MenuEntry("mystory", "Ver o meu story")))
            Heading("A MINHA CONTA")
            Group(account)
            Heading("NEGÓCIOS")
            Group(business)
            Heading("CRIAR")
            Group(create)
            Heading("APLICAÇÃO")
            Group(app)
            Spacer(Modifier.size(12.dp))
        }
    }
}
