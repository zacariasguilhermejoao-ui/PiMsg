package com.isabgroup.pimsg.home

import android.content.Context

/** Conversas fixadas e apagadas neste telefone. */
internal object ChatListPrefs {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("pimsg_chat_list", Context.MODE_PRIVATE)

    fun pinned(context: Context): Set<String> =
        prefs(context).getStringSet("pinned", emptySet()).orEmpty().toSet()

    fun setPinned(context: Context, id: String, value: Boolean) {
        val next = if (value) pinned(context) + id else pinned(context) - id
        prefs(context).edit().putStringSet("pinned", next).apply()
    }

    /** Momento (do servidor) até onde o histórico foi apagado; -1 se nunca foi. */
    fun clearedAt(context: Context, id: String): Long = prefs(context).getLong("cleared_$id", -1L)

    fun delete(context: Context, id: String, lastAt: Long) {
        setPinned(context, id, false)
        prefs(context).edit().putLong("cleared_$id", lastAt).apply()
    }

    /** Esconde as apagadas (voltam com mensagem nova) e põe as fixadas no topo. */
    fun arrange(context: Context, chats: List<ChatItem>): List<ChatItem> {
        val pins = pinned(context)
        return chats.filter { it.lastAt > clearedAt(context, it.id) }
            .sortedByDescending { it.id in pins }
    }
}
