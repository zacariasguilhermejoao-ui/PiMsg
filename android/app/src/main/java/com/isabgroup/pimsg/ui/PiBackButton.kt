package com.isabgroup.pimsg.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

// Seta de voltar unica, usada em todos os ecras.
@Composable
fun PiBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    Box(
        modifier.padding(4.dp).size(40.dp).clip(CircleShape).background(Color(0xFF1F2128))
            .clickable { view.playClick(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(PiIcons.Back, contentDescription = "Voltar", tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
