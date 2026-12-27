package com.isabgroup.pimsg.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.isabgroup.pimsg.R
import com.isabgroup.pimsg.data.Api
import com.isabgroup.pimsg.data.PiMsgMedia
import com.isabgroup.pimsg.data.decodeBitmapUri
import com.isabgroup.pimsg.data.uploadBitmap
import com.isabgroup.pimsg.ui.PiBackButton
import com.isabgroup.pimsg.ui.PiColors
import com.isabgroup.pimsg.ui.components.ImageCropDialog
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.isabgroup.pimsg.ui.PiText as Text

/** Carrega uma fotografia (cache primeiro, depois servidor). */
@Composable
internal fun rememberMediaBitmap(key: String?): Bitmap? {
    val context = LocalContext.current
    var bitmap by remember(key) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        PiMsgMedia.findCached(context, key)?.let { bitmap = BitmapFactory.decodeFile(it.absolutePath) }
        if (bitmap == null) runCatching {
            val data = Api.download("/v1/media/$key")
            val file = PiMsgMedia.store(context, key, data.mime, "avatar", data.bytes)
            bitmap = BitmapFactory.decodeFile(file.absolutePath)
        }
    }
    return bitmap
}

@Composable
internal fun Avatar(bitmap: Bitmap?, fallback: Int, modifier: Modifier) {
    val shape = modifier.clip(CircleShape)
    if (bitmap != null) Image(bitmap.asImageBitmap(), contentDescription = null, modifier = shape, contentScale = ContentScale.Crop)
    else Image(painterResource(fallback), contentDescription = null, modifier = shape, contentScale = ContentScale.Crop)
}

@Composable
internal fun GroupProfileDialog(
    groupId: String,
    title: String,
    info: JSONObject?,
    photo: Bitmap?,
    onPhotoChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var saving by remember { mutableStateOf(false) }
    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            source = runCatching { decodeBitmapUri(context.contentResolver, uri) }.getOrNull()
            if (source == null) toast("Não foi possível abrir esta fotografia.")
        }
    }
    val canEdit = info?.optBoolean("can_edit") == true
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val members = info?.optJSONArray("members")
    val list = (0 until (members?.length() ?: 0)).map { members!!.getJSONObject(it) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LazyColumn(
            Modifier.fillMaxSize().background(PiColors.Background).systemBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PiBackButton(onDismiss)
                    Text("Perfil do grupo", color = PiColors.White, fontSize = 18.sp)
                }
                Avatar(photo, R.drawable.default_group,
                    Modifier.size(120.dp).clickable(enabled = canEdit && !saving) { pick() })
                if (canEdit) TextButton(onClick = { pick() }, enabled = !saving) {
                    Text(if (saving) "A guardar..." else "Mudar foto do grupo", color = PiColors.White)
                }
                Text(title, color = PiColors.White, fontSize = 22.sp, modifier = Modifier.padding(16.dp))
                val description = info?.optString("description").orEmpty()
                if (description.isNotBlank() && description != "null") {
                    Text(description, color = PiColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 24.dp))
                }
                if (info == null) Text("A carregar...", color = PiColors.Gray, fontSize = 14.sp)
                else Text("Membros: ${list.size}", color = PiColors.Gray, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp))
            }
            items(list, key = { it.getString("id") }) { member ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val key = member.optString("avatar_key").takeIf { !member.isNull("avatar_key") && it.isNotBlank() }
                    Avatar(rememberMediaBitmap(key), R.drawable.default_avatar, Modifier.size(42.dp))
                    Text(member.optString("name"), color = PiColors.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    if (member.optString("role") != "member") Text("Admin", color = PiColors.Gray, fontSize = 12.sp)
                }
            }
            item { Spacer(Modifier.size(24.dp)) }
        }
    }

    source?.let { bitmap ->
        ImageCropDialog(
            bitmap = bitmap,
            circleGuide = true,
            aspectRatio = 1f,
            title = "Ajustar foto do grupo",
            onDismiss = { source = null },
            onConfirm = { cropped ->
                source = null
                scope.launch {
                    saving = true
                    try {
                        val uploaded = uploadBitmap(context, cropped, "group-avatar.jpg")
                        Api.put("/v1/groups/$groupId/avatar", JSONObject().put("media_id", uploaded.id))
                        onPhotoChanged()
                    } catch (_: Exception) {
                        toast("Não foi possível guardar a foto do grupo.")
                    } finally {
                        saving = false
                    }
                }
            },
        )
    }
}
