package com.isabgroup.pimsg.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ExitToApp
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.isabgroup.pimsg.ui.PiColors
import com.isabgroup.pimsg.ui.PiText as Text

@Composable
internal fun ChatActionsDialog(
    chat: ChatItem,
    pinned: Boolean,
    onDismiss: () -> Unit,
    onPin: () -> Unit,
    onFavorite: () -> Unit,
    onRead: () -> Unit,
    onDelete: () -> Unit,
    onLeave: () -> Unit,
) {
    // null = menu; "delete" ou "leave" = pedir confirmação.
    var confirm by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(PiColors.Surface).padding(vertical = 10.dp),
        ) {
            Text(chat.title, color = PiColors.White, fontSize = 18.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
            when (confirm) {
                null -> {
                    Action(Icons.Outlined.PushPin, if (pinned) "Desafixar" else "Fixar", onClick = onPin)
                    Action(
                        if (chat.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        if (chat.isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                        onClick = onFavorite,
                    )
                    if (chat.unread > 0) Action(Icons.Outlined.DoneAll, "Marcar como lida", onClick = onRead)
                    if (chat.isGroup) Action(Icons.Outlined.ExitToApp, "Sair do grupo", DANGER) { confirm = "leave" }
                    Action(Icons.Outlined.Delete, "Apagar conversa", DANGER) { confirm = "delete" }
                }
                else -> {
                    val leave = confirm == "leave"
                    Text(
                        if (leave) "Sair deste grupo?" else "Apagar esta conversa neste telefone?",
                        color = PiColors.TextSecondary, fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) { Text("Cancelar", color = PiColors.Gray) }
                        TextButton(onClick = if (leave) onLeave else onDelete) {
                            Text(if (leave) "Sair" else "Apagar", color = DANGER)
                        }
                    }
                }
            }
        }
    }
}

private val DANGER = Color(0xFFFF5A5F)

@Composable
private fun Action(icon: ImageVector, label: String, tint: Color = PiColors.White, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(label, color = tint, fontSize = 16.sp)
    }
}
