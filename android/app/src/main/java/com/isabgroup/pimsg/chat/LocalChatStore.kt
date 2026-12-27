package com.isabgroup.pimsg.chat

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Cache persistente de mensagens e fila de envio local.
 * A base fica no armazenamento privado da aplicação e sobrevive ao fecho/reinício do telefone.
 */
internal class LocalChatStore(private val context: Context) :
    SQLiteOpenHelper(context.applicationContext, "pimsg_local.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE messages (
                id TEXT PRIMARY KEY,
                conversation_id TEXT NOT NULL,
                sender_id TEXT NOT NULL,
                kind TEXT NOT NULL,
                body TEXT,
                media_id TEXT,
                created_at INTEGER NOT NULL,
                expires_at INTEGER,
                pending INTEGER NOT NULL DEFAULT 0,
                read_by_peer INTEGER NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL("CREATE INDEX messages_conversation_time ON messages(conversation_id, created_at DESC)")
        db.execSQL("CREATE TABLE hidden_messages (message_id TEXT PRIMARY KEY, conversation_id TEXT NOT NULL, hidden_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX hidden_messages_conversation ON hidden_messages(conversation_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS hidden_messages (message_id TEXT PRIMARY KEY, conversation_id TEXT NOT NULL, hidden_at INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS hidden_messages_conversation ON hidden_messages(conversation_id)")
        }
        if (oldVersion < 3) db.execSQL("ALTER TABLE messages ADD COLUMN read_by_peer INTEGER NOT NULL DEFAULT 0")
    }

    @Synchronized
    fun read(conversationId: String): List<Message> {
        val result = mutableListOf<Message>()
        readableDatabase.query(
            "messages",
            arrayOf("id", "sender_id", "kind", "body", "media_id", "created_at", "expires_at", "pending", "read_by_peer"),
            "conversation_id = ? AND (expires_at IS NULL OR expires_at > ?) AND created_at > ?",
            arrayOf(conversationId, System.currentTimeMillis().toString(),
                com.isabgroup.pimsg.home.ChatListPrefs.clearedAt(context, conversationId).toString()),
            null, null, "created_at DESC"
        ).use { c ->
            while (c.moveToNext()) {
                result += Message(
                    id = c.getString(0),
                    senderId = c.getString(1),
                    kind = c.getString(2),
                    body = c.getString(3),
                    mediaId = c.getString(4),
                    createdAt = c.getLong(5),
                    expiresAt = if (c.isNull(6)) null else c.getLong(6),
                    pending = c.getInt(7) == 1,
                    readByPeer = c.getInt(8) == 1,
                )
            }
        }
        return result
    }

    @Synchronized
    fun saveServer(conversationId: String, messages: List<Message>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Faz upsert incremental: mensagens antigas já sincronizadas continuam disponíveis offline.
            // Apenas a fila pendente é preservada sem ser substituída pelo servidor.
            messages.forEach { message ->
                val values = ContentValues().apply {
                    put("id", message.id)
                    put("conversation_id", conversationId)
                    put("sender_id", message.senderId)
                    put("kind", message.kind)
                    put("body", message.body)
                    put("media_id", message.mediaId)
                    put("created_at", message.createdAt)
                    if (message.expiresAt == null) putNull("expires_at") else put("expires_at", message.expiresAt)
                    put("pending", 0)
                    put("read_by_peer", if (message.readByPeer) 1 else 0)
                }
                db.insertWithOnConflict("messages", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun enqueue(conversationId: String, message: Message) {
        val values = ContentValues().apply {
            put("id", message.id)
            put("conversation_id", conversationId)
            put("sender_id", message.senderId)
            put("kind", message.kind)
            put("body", message.body)
            put("media_id", message.mediaId)
            put("created_at", message.createdAt)
            putNull("expires_at")
            put("pending", 1)
        }
        writableDatabase.insertWithOnConflict("messages", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun pending(conversationId: String): List<Message> = read(conversationId).filter { it.pending }

    @Synchronized
    fun markSent(localId: String) {
        writableDatabase.delete("messages", "id = ? AND pending = 1", arrayOf(localId))
    }

    @Synchronized
    fun hideMessage(conversationId: String, messageId: String) {
        val values = ContentValues().apply {
            put("message_id", messageId)
            put("conversation_id", conversationId)
            put("hidden_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("hidden_messages", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        writableDatabase.delete("messages", "id = ?", arrayOf(messageId))
    }

    @Synchronized
    fun isHidden(conversationId: String, messageId: String): Boolean {
        readableDatabase.query(
            "hidden_messages", arrayOf("message_id"),
            "conversation_id = ? AND message_id = ?", arrayOf(conversationId, messageId),
            null, null, null, "1"
        ).use { return it.moveToFirst() }
    }

    @Synchronized
    fun deleteMessage(messageId: String) {
        writableDatabase.delete("messages", "id = ?", arrayOf(messageId))
    }

    @Synchronized
    fun clearPending(conversationId: String) {
        writableDatabase.delete("messages", "conversation_id = ? AND pending = 1", arrayOf(conversationId))
    }
}
