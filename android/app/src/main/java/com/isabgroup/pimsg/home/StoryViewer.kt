package com.isabgroup.pimsg.home

import com.isabgroup.pimsg.ui.PiBackButton
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.isabgroup.pimsg.ui.PiText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.isabgroup.pimsg.data.Api
import com.isabgroup.pimsg.data.openRemoteMedia
import com.isabgroup.pimsg.ui.PiColors
import com.isabgroup.pimsg.ui.PiIcons
import kotlinx.coroutines.launch
import org.json.JSONObject
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import com.isabgroup.pimsg.R
import com.isabgroup.pimsg.chat.Avatar
import com.isabgroup.pimsg.chat.rememberMediaBitmap

private data class Viewer(val id: String, val name: String, val avatarKey: String?)

// Toque à direita avança, à esquerda volta, manter o dedo pausa. O dono vê quem viu e pode apagar.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewer(stories: List<StoryItem>, onClose: () -> Unit) {
    if (stories.isEmpty()) { onClose(); return }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var index by remember { mutableIntStateOf(0) }
    val story = stories[index]
    val isVideo = story.mime?.startsWith("video/") == true
    var bitmap by remember(story.id) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(story.id) { mutableStateOf(false) }
    val progress = remember(story.id) { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var viewers by remember(story.id) { mutableStateOf<List<Viewer>?>(null) }
    var showViewers by remember(story.id) { mutableStateOf(false) }
    var confirmDelete by remember(story.id) { mutableStateOf(false) }
    val paused = holding || showViewers || confirmDelete

    fun next() { if (index < stories.lastIndex) index++ else onClose() }
    fun previous() { if (index > 0) index-- }

    LaunchedEffect(story.id) {
        runCatching { Api.post("/v1/stories/${story.id}/view", JSONObject()) }
        // Só responde ao dono do story.
        runCatching {
            val array = Api.get("/v1/stories/${story.id}/views").getJSONArray("viewers")
            viewers = (0 until array.length()).map {
                val o = array.getJSONObject(it)
                Viewer(o.getString("id"), o.optString("name"), if (o.isNull("avatar_key")) null else o.optString("avatar_key"))
            }
        }
    }
    LaunchedEffect(story.id) {
        if (!isVideo) {
            try {
                val d = Api.download("/v1/media/${story.mediaId}")
                bitmap = BitmapFactory.decodeByteArray(d.bytes, 0, d.bytes.size)
                if (bitmap == null) failed = true
            } catch (e: Exception) {
                failed = true
            }
        }
    }
    LaunchedEffect(story.id, bitmap, paused) {
        if (bitmap != null && !paused) {
            progress.animateTo(1f, tween(((1f - progress.value) * 6000).toInt(), easing = LinearEasing))
            next()
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().pointerInput(Unit) {
            detectTapGestures(
                onPress = { holding = true; tryAwaitRelease(); holding = false },
                onLongPress = {},
                onTap = { if (it.x < size.width / 3) previous() else next() },
            )
        },
    ) {
        bitmap?.let {
            Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        if (isVideo) {
            Text(
                "Abrir vídeo", color = Color.Black, fontSize = 16.sp,
                modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(24.dp)).background(PiColors.White)
                    .clickable { scope.launch { runCatching { openRemoteMedia(context, story.mediaId, story.userName) } } }
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            )
        }
        if (failed) Text("Não foi possível abrir o story.", color = PiColors.Gray, modifier = Modifier.align(Alignment.Center))

        Column(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth()) {
                stories.forEachIndexed { i, _ ->
                    Box(Modifier.weight(1f).padding(horizontal = 2.dp).height(3.dp).clip(CircleShape).background(PiColors.GrayDark)) {
                        val fill = when { i < index -> 1f; i == index -> progress.value; else -> 0f }
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(PiColors.White))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                PiBackButton(onClose)
                Avatar(rememberMediaBitmap(story.avatarKey), R.drawable.default_avatar, Modifier.size(38.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (viewers != null) "O meu story" else story.userName, color = PiColors.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        android.text.format.DateUtils.getRelativeTimeSpanString(
                            story.createdAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS,
                        ).toString(),
                        color = PiColors.Gray, fontSize = 12.sp,
                    )
                }
                if (viewers != null) TextButton(onClick = { confirmDelete = true }) { Text("Apagar", color = PiColors.White) }
            }
        }

        Column(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            story.caption?.takeIf { it.isNotBlank() }?.let { Text(it, color = PiColors.White, fontSize = 16.sp) }
            viewers?.let { list ->
                TextButton(onClick = { showViewers = true }) {
                    Text("Visto por ${list.size}", color = PiColors.White, fontSize = 15.sp)
                }
            }
        }
    }

    if (showViewers) {
        ModalBottomSheet(onDismissRequest = { showViewers = false }, containerColor = PiColors.Surface) {
            val list = viewers.orEmpty()
            Text(if (list.isEmpty()) "Ainda ninguém viu" else "Visto por ${list.size}", color = PiColors.White,
                fontSize = 17.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                items(list, key = { it.id }) { person ->
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(rememberMediaBitmap(person.avatarKey), R.drawable.default_avatar, Modifier.size(40.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(person.name, color = PiColors.White, fontSize = 16.sp)
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Apagar este story?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { Api.delete("/v1/stories/${story.id}") }
                            .onSuccess { onClose() }
                            .onFailure { confirmDelete = false }
                    }
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}
