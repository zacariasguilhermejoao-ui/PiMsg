package com.isabgroup.pimsg.home

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.isabgroup.pimsg.data.Api
import com.isabgroup.pimsg.data.ApiException
import com.isabgroup.pimsg.data.uploadUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class Tab(val label: String, val key: String) {
    All("Bate Papo", "all"),
    New("Novas", "new"),
    Favorites("Favoritos", "favorites"),
    Groups("Grupos", "groups"),
}

data class ChatItem(
    val id: String,
    val title: String,
    val preview: String,
    val unread: Int,
    val isGroup: Boolean,
    val ringColor: String?,
    val avatarKey: String? = null,
    val hasStory: Boolean = false,
    val otherId: String? = null,
    val inviteCode: String? = null,
    val isTyping: Boolean = false,
    val typingName: String? = null,
    val isOnline: Boolean = false,
    val isFavorite: Boolean = false,
    val lastAt: Long = 0L,
)

data class UserItem(
    val id: String,
    val name: String,
    val ringColor: String?,
    val linkId: String? = null,
    val requestCode: String? = null,
    val linkSubject: String? = null,
    val avatarKey: String? = null,
    val bio: String? = null,
)
data class GroupItem(val id: String, val name: String, val description: String?)

data class StoryItem(
    val id: String,
    val userId: String,
    val userName: String,
    val mediaId: String,
    val caption: String?,
    val createdAt: Long,
    val mime: String?,
    val viewed: Boolean,
    val avatarKey: String? = null,
)

data class HomeState(
    val loading: Boolean = true,
    val tab: Tab = Tab.All,
    val chats: List<ChatItem> = emptyList(),
    val results: List<UserItem> = emptyList(),
    val groupResults: List<GroupItem> = emptyList(),
    val searching: Boolean = false,
    val searchPhone: String? = null,
    val myId: String? = null,
    val stories: Map<String, List<StoryItem>> = emptyMap(),
    val error: String? = null,
    val notice: String? = null,
)

private fun JSONObject.str(key: String): String? = if (isNull(key) || !has(key)) null else getString(key)

private fun previewOf(kind: String?, body: String?): String = when (kind) {
    null -> "Nova conversa"
    "text" -> body.orEmpty()
    "image" -> "Foto"
    "video" -> "Vídeo"
    "audio" -> "Áudio"
    "music" -> "Música"
    "file" -> "Ficheiro"
    else -> body.orEmpty()
}

class HomeViewModel : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()
    // Impede que uma pesquisa antiga substitua os resultados da consulta mais recente.
    private var searchRequestId = 0

    fun finishInitialLoading() {
        _state.update { if (it.loading) it.copy(loading = false) else it }
    }

    fun restoreCachedChats(chats: List<ChatItem>) {
        if (chats.isNotEmpty() && _state.value.chats.isEmpty()) {
            _state.update { it.copy(chats = chats, loading = false) }
        }
    }

    fun selectTab(tab: Tab, cachedChats: List<ChatItem> = emptyList(), syncOnline: Boolean = true) {
        // Online: mostrar Skeleton brevemente durante a confirmação do servidor.
        // Offline: apresentar imediatamente a cópia local, sem bloquear o histórico.
        val showSkeleton = syncOnline && cachedChats.isEmpty()
        _state.update { it.copy(tab = tab, chats = cachedChats, loading = showSkeleton, error = null) }
        if (syncOnline) load(silent = true, minimumSkeleton = showSkeleton)
    }

    fun load(silent: Boolean = false, minimumSkeleton: Boolean = false) {
        val tab = _state.value.tab
        val startedAt = System.currentTimeMillis()
        if (!silent) _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val json = Api.get("/v1/chats?tab=${tab.key}")
                if (minimumSkeleton) {
                    val remaining = 420L - (System.currentTimeMillis() - startedAt)
                    if (remaining > 0) kotlinx.coroutines.delay(remaining)
                }
                val arr = json.getJSONArray("chats")
                val list = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    val group = o.getString("type") == "group"
                    ChatItem(
                        id = o.getString("id"),
                        title = (if (group) o.str("name") else o.str("other_name")) ?: "Conversa",
                        preview = previewOf(o.str("last_kind"), o.str("last_body")),
                        unread = o.optInt("unread", 0),
                        isGroup = group,
                        ringColor = o.str("other_ring"),
                        avatarKey = o.str(if (group) "avatar_key" else "other_avatar"),
                        otherId = o.str("other_id"),
                        inviteCode = o.str("invite_code"),
                        isTyping = o.optInt("other_typing", 0) == 1 || o.optBoolean("other_typing"),
                        isOnline = o.optInt("other_online", 0) == 1 || o.optBoolean("other_online"),
                        typingName = o.str("typing_name"),
                        isFavorite = o.optInt("is_favorite", 0) == 1,
                        lastAt = o.optLong("last_message_at", 0L),
                    )
                }
                _state.update { it.copy(loading = false, chats = list) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = if (!silent) "Não foi possível carregar as conversas." else it.error,
                    )
                }
            }
            if (!silent) loadStories()
        }
    }

    fun refreshStories() {
        viewModelScope.launch { loadStories() }
    }

    private suspend fun loadStories() {
        try {
            val me = Api.get("/v1/me").getString("id")
            val array = Api.get("/v1/stories").getJSONArray("stories")
            val items = (0 until array.length()).map { index ->
                val story = array.getJSONObject(index)
                StoryItem(
                    id = story.getString("id"),
                    userId = story.getString("user_id"),
                    userName = story.optString("user_name", "PiMsg"),
                    mediaId = story.getString("media_id"),
                    caption = story.str("caption"),
                    createdAt = story.optLong("created_at"),
                    mime = story.str("mime"),
                    viewed = story.optBoolean("viewed"),
                    avatarKey = story.str("avatar_key"),
                )
            }
            _state.update { it.copy(myId = me, stories = items.groupBy { story -> story.userId }) }
        } catch (_: Exception) {
            // A lista de conversas continua utilizável se os stories estiverem indisponíveis.
        }
    }

    fun setFavorite(id: String, value: Boolean) = chatAction {
        Api.put("/v1/chats/$id/favorite", JSONObject().put("value", value))
    }

    fun markRead(id: String) = chatAction { Api.post("/v1/chats/$id/read", JSONObject()) }

    fun leaveGroup(id: String) = chatAction { Api.post("/v1/chats/$id/leave", JSONObject()) }

    private fun chatAction(request: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                request()
                load(silent = true)
            } catch (_: Exception) {
                _state.update { it.copy(notice = "Não foi possível concluir. Verifique a Internet.") }
            }
        }
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun postStory(contentResolver: ContentResolver, uri: Uri, context: android.content.Context) {
        viewModelScope.launch {
            _state.update { it.copy(notice = "A preparar e carregar o story...") }
            try {
                val uploaded = uploadUri(contentResolver, uri, context)
                if (!uploaded.mime.startsWith("image/") && !uploaded.mime.startsWith("video/")) {
                    throw ApiException(400, "story exige imagem ou vídeo")
                }
                Api.post("/v1/stories", JSONObject().put("media_id", uploaded.id))
                loadStories()
                _state.update { it.copy(notice = "Story publicado.") }
            } catch (_: Exception) {
                _state.update { it.copy(notice = "Não foi possível publicar o story. Verifique o ficheiro e tente novamente.") }
            }
        }
    }

    // Abre (ou cria) a conversa direta com um utilizador encontrado na pesquisa.
    fun openDirect(user: UserItem, onOpen: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val body = JSONObject().put("user_id", user.id)
                user.linkId?.let { body.put("link_id", it) }
                user.requestCode?.let { body.put("request_code", it) }
                val json = Api.post("/v1/chats/direct", body)
                _state.update { it.copy(notice = null) }
                onOpen(json.getString("id"))
            } catch (e: ApiException) {
                val msg = when {
                    e.code == 402 && e.reason == "limit_contacts" ->
                        "Não foi possível abrir a conversa. Tente novamente."
                    e.code == 403 -> "Não é possível conversar com este utilizador."
                    else -> "Não foi possível abrir a conversa."
                }
                _state.update { it.copy(notice = msg) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = "Não foi possível abrir a conversa.") }
            }
        }
    }

    fun openRequestCode(code: String, onOpen: (String, UserItem) -> Unit) {
        viewModelScope.launch {
            try {
                val result = Api.get("/v1/links/requests/${Api.encode(code.uppercase())}")
                val o = result.getJSONObject("user")
                val user = UserItem(
                    o.getString("id"), o.getString("name"), o.str("ring_color"),
                    result.getString("link_id"), result.getString("request_code"), result.str("subject"),
                )
                openDirect(user) { id -> onOpen(id, user) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = "Não foi possível recuperar o destino deste link.") }
            }
        }
    }

    fun openContactSlug(slug: String, onOpen: (String, UserItem) -> Unit) {
        viewModelScope.launch {
            try {
                val result = Api.post("/v1/links/${Api.encode(slug)}/open", JSONObject())
                val u = result.getJSONObject("user")
                val user = UserItem(
                    u.getString("id"), u.getString("name"), null,
                    result.getString("link_id"), result.getString("request_code"), result.str("subject"),
                )
                openDirect(user) { id -> onOpen(id, user) }
            } catch (e: Exception) {
                _state.update { it.copy(notice = "Não foi possível abrir este link. Pode estar expirado ou indisponível.") }
            }
        }
    }

    fun joinGroup(code: String, seeHistory: Boolean, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val result = Api.post(
                    "/v1/groups/join",
                    JSONObject().put("code", code).put("see_history", seeHistory),
                )
                onJoined(result.getString("id"))
            } catch (e: Exception) {
                _state.update { it.copy(notice = "Não foi possível entrar neste grupo. Verifique o convite.") }
            }
        }
    }

    fun joinGroupCode(code: String, onOpen: (String, String, String) -> Unit) {
        viewModelScope.launch {
            try {
                val preview = Api.get("/v1/groups/preview/${Api.encode(code)}")
                val result = Api.post(
                    "/v1/groups/join",
                    JSONObject().put("code", code).put("see_history", false),
                )
                onOpen(result.getString("id"), preview.getString("name"), code.uppercase())
            } catch (e: Exception) {
                _state.update { it.copy(notice = "O convite do grupo expirou ou já não está disponível.") }
            }
        }
    }

    fun createGroup(name: String, onCreated: (String, String) -> Unit) {
        viewModelScope.launch {
            try {
                val result = Api.post("/v1/groups", JSONObject().put("name", name))
                onCreated(result.getString("id"), result.getString("invite_code"))
            } catch (e: Exception) {
                _state.update { it.copy(notice = "Não foi possível criar o grupo.") }
            }
        }
    }

    fun search(query: String, phoneQuery: String? = null) {
        val q = query.trim()
        val requestId = ++searchRequestId
        if (q.length < 2) {
            _state.update { it.copy(results = emptyList(), groupResults = emptyList(), searching = false, searchPhone = null) }
            return
        }
        _state.update { it.copy(searching = true, searchPhone = null) }
        viewModelScope.launch {
            try {
                val phoneParam = phoneQuery?.takeIf { it.matches(Regex("^\\+[1-9]\\d{7,14}$")) }
                val suffix = phoneParam?.let { "&phone=${Api.encode(it)}" }.orEmpty()
                val json = Api.get("/v1/search?q=${Api.encode(q)}$suffix")
                val arr = json.getJSONArray("users")
                val users = (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    UserItem(
                        o.getString("id"), o.getString("name"), o.str("ring_color"),
                        o.str("link_id"), o.str("request_code"), o.str("link_subject"),
                        o.str("avatar_key"), o.str("bio"),
                    )
                }
                val groupsJson = json.optJSONArray("groups")
                val groups = if (groupsJson == null) emptyList() else (0 until groupsJson.length()).map { i ->
                    val g = groupsJson.getJSONObject(i)
                    GroupItem(g.getString("id"), g.getString("name"), g.str("description"))
                }
                if (requestId == searchRequestId) {
                    _state.update { it.copy(results = users, groupResults = groups, searching = false, searchPhone = phoneParam) }
                }
            } catch (e: Exception) {
                if (requestId == searchRequestId) {
                    val message = when (e) {
                        is ApiException -> when (e.code) {
                            401 -> "A sessão expirou. Entra novamente para pesquisar pessoas."
                            404 -> "O serviço de pesquisa não está disponível. Atualiza o PiMsg e tenta novamente."
                            429 -> "Fizeste muitas pesquisas seguidas. Aguarda um pouco e tenta novamente."
                            else -> "A pesquisa falhou (erro ${e.code}). Tenta novamente."
                        }
                        else -> "Não foi possível ligar ao serviço de pesquisa. Verifica a Internet e tenta novamente."
                    }
                    _state.update { it.copy(results = emptyList(), groupResults = emptyList(), searching = false, searchPhone = null, notice = message) }
                }
            }
        }
    }
}
