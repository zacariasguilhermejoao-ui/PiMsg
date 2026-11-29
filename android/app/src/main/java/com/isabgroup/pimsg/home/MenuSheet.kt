package com.isabgroup.pimsg.home

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import com.isabgroup.pimsg.ui.PiText as Text
import androidx.compose.material3.rememberModalBottomSheetState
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
    MenuEntry("newstory", "Criar story"),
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
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(after: () -> Unit = {}) {
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); after() }
    }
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
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (entry.key) {
                "bot" -> PiBotAvatar(size = 25.dp)
                "plans" -> Icon(Icons.Filled.CardGiftcard, contentDescription = "Planos PiMsg", tint = PiColors.White, modifier = Modifier.size(24.dp))
                "payments" -> Icon(Icons.Filled.CreditCard, contentDescription = "Pedidos e Pagamentos", tint = PiColors.White, modifier = Modifier.size(24.dp))
                "business" -> Icon(Icons.Filled.Storefront, contentDescription = "PiMsg Business", tint = PiColors.White, modifier = Modifier.size(24.dp))
                "settings" -> Icon(PiIcons.More, contentDescription = null, tint = PiColors.White, modifier = Modifier.size(24.dp))
                "links" -> Icon(Icons.Filled.Link, contentDescription = "Meus links", tint = PiColors.White, modifier = Modifier.size(24.dp))
                "newstory" -> Icon(Icons.Filled.AddAPhoto, contentDescription = null, tint = PiColors.White, modifier = Modifier.size(24.dp))
                "newgroup" -> Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = PiColors.White, modifier = Modifier.size(24.dp))
                "qr" -> Icon(Icons.Filled.QrCode2, contentDescription = "Código QR", tint = PiColors.White, modifier = Modifier.size(24.dp))
                "tools" -> Icon(Icons.Filled.Build, contentDescription = "Ferramentas", tint = PiColors.White, modifier = Modifier.size(24.dp))
                "accessibility" -> Icon(Icons.Filled.AccessibilityNew, contentDescription = "Acessibilidade", tint = PiColors.White, modifier = Modifier.size(24.dp))
                else -> Spacer(Modifier.size(24.dp))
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
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = PiColors.Surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = PiColors.GrayDark) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())) {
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
                Column(Modifier.align(Alignment.Center).clickable { view.playClick(); close { onItem("profile") } }.padding(top = 10.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.size(78.dp).clip(CircleShape).background(PiColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                        if (profileAvatar != null) {
                            Image(profileAvatar.asImageBitmap(), contentDescription = "A minha fotografia de perfil",
                                modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Filled.Person, contentDescription = "Perfil", tint = PiColors.Gray, modifier = Modifier.size(42.dp))
                        }
                    }
                    Text(profileName.ifBlank { "O meu perfil" }, color = PiColors.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Ver e editar perfil", color = PiColors.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (hasMyStory) Entry(MenuEntry("mystory", "Ver o meu story"))
            Heading("A MINHA CONTA")
            account.forEach { Entry(it) }
            Heading("NEGÓCIOS")
            business.forEach { Entry(it) }
            Heading("CRIAR")
            create.forEach { Entry(it) }
            Heading("APLICAÇÃO")
            app.forEach { Entry(it) }
            Spacer(Modifier.size(12.dp))
        }
    }
}
