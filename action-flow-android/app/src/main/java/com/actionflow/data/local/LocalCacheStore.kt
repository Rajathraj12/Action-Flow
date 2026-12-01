package com.actionflow.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.actionflow.data.api.NetworkClient
import com.actionflow.data.models.Conversation
import com.actionflow.data.models.Message
import com.actionflow.data.models.Workspace
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object LocalCacheStore {
    private const val TAG = "ActionFlowLocalCache"
    private const val PREFS_NAME = "actionflow_session_cache"
    private const val KEY_ACTIVE_WORKSPACE = "active_workspace_json"
    private const val KEY_WORKSPACES = "workspaces_json"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    @Volatile
    private var dbHelper: CacheDbHelper? = null

    private fun getContext(): Context? = NetworkClient.applicationContext

    private fun getDb(): SQLiteDatabase? {
        val ctx = getContext() ?: return null
        val helper = dbHelper ?: synchronized(this) {
            dbHelper ?: CacheDbHelper(ctx.applicationContext).also { dbHelper = it }
        }
        return try {
            helper.writableDatabase
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open cache DB: ${e.message}")
            null
        }
    }

    // --- Session / Workspace SharedPreferences Cache ---

    fun saveActiveWorkspace(workspace: Workspace?) {
        val ctx = getContext() ?: return
        try {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (workspace == null) {
                prefs.edit().remove(KEY_ACTIVE_WORKSPACE).apply()
            } else {
                prefs.edit().putString(KEY_ACTIVE_WORKSPACE, json.encodeToString(workspace)).apply()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save active workspace: ${e.message}")
        }
    }

    fun getActiveWorkspace(): Workspace? {
        val ctx = getContext() ?: return null
        return try {
            val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_ACTIVE_WORKSPACE, null) ?: return null
            json.decodeFromString<Workspace>(raw)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read cached active workspace: ${e.message}")
            null
        }
    }

    fun saveWorkspaces(workspaces: List<Workspace>) {
        val ctx = getContext() ?: return
        try {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_WORKSPACES, json.encodeToString(workspaces))
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save workspaces: ${e.message}")
        }
    }

    fun getWorkspaces(): List<Workspace> {
        val ctx = getContext() ?: return emptyList()
        return try {
            val raw = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_WORKSPACES, null) ?: return emptyList()
            json.decodeFromString<List<Workspace>>(raw)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read cached workspaces: ${e.message}")
            emptyList()
        }
    }

    // --- SQLite Conversations Cache ---

    fun saveConversations(workspaceId: String, conversations: List<Conversation>) {
        if (workspaceId.isBlank()) return
        val db = getDb() ?: return
        try {
            val payload = json.encodeToString(conversations)
            val values = ContentValues().apply {
                put("workspace_id", workspaceId)
                put("payload", payload)
                put("updated_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict(
                CacheDbHelper.TABLE_CONVERSATIONS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to cache conversations for $workspaceId: ${e.message}")
        }
    }

    fun getConversations(workspaceId: String): List<Conversation> {
        if (workspaceId.isBlank()) return emptyList()
        val db = getDb() ?: return emptyList()
        return try {
            db.query(
                CacheDbHelper.TABLE_CONVERSATIONS,
                arrayOf("payload"),
                "workspace_id = ?",
                arrayOf(workspaceId),
                null,
                null,
                null
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val raw = cursor.getString(0)
                    json.decodeFromString<List<Conversation>>(raw)
                } else {
                    emptyList()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read cached conversations for $workspaceId: ${e.message}")
            emptyList()
        }
    }

    fun getLatestConversations(): List<Conversation> {
        val db = getDb() ?: return emptyList()
        return try {
            db.query(
                CacheDbHelper.TABLE_CONVERSATIONS,
                arrayOf("payload"),
                null,
                null,
                null,
                null,
                "updated_at DESC",
                "1"
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val raw = cursor.getString(0)
                    json.decodeFromString<List<Conversation>>(raw)
                } else {
                    emptyList()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read latest cached conversations: ${e.message}")
            emptyList()
        }
    }

    // --- SQLite Messages Cache ---

    fun saveMessages(conversationId: String, messages: List<Message>) {
        if (conversationId.isBlank()) return
        val db = getDb() ?: return
        try {
            // Persist only finalized messages (exclude transient "sending" placeholders)
            val persistable = messages.filterNot { it.status.equals("sending", ignoreCase = true) }
            val payload = json.encodeToString(persistable)
            val values = ContentValues().apply {
                put("conversation_id", conversationId)
                put("payload", payload)
                put("updated_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict(
                CacheDbHelper.TABLE_MESSAGES,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to cache messages for $conversationId: ${e.message}")
        }
    }

    fun getMessages(conversationId: String): List<Message> {
        if (conversationId.isBlank()) return emptyList()
        val db = getDb() ?: return emptyList()
        return try {
            db.query(
                CacheDbHelper.TABLE_MESSAGES,
                arrayOf("payload"),
                "conversation_id = ?",
                arrayOf(conversationId),
                null,
                null,
                null
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val raw = cursor.getString(0)
                    json.decodeFromString<List<Message>>(raw)
                } else {
                    emptyList()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read cached messages for $conversationId: ${e.message}")
            emptyList()
        }
    }

    fun clearAll() {
        try {
            getContext()?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
            getDb()?.apply {
                delete(CacheDbHelper.TABLE_CONVERSATIONS, null, null)
                delete(CacheDbHelper.TABLE_MESSAGES, null, null)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clear local cache: ${e.message}")
        }
    }

    private class CacheDbHelper(context: Context) :
        SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_CONVERSATIONS (
                    workspace_id TEXT PRIMARY KEY,
                    payload TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_MESSAGES (
                    conversation_id TEXT PRIMARY KEY,
                    payload TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE_CONVERSATIONS")
            db.execSQL("DROP TABLE IF EXISTS $TABLE_MESSAGES")
            onCreate(db)
        }

        companion object {
            const val DB_NAME = "actionflow_cache.db"
            const val DB_VERSION = 1
            const val TABLE_CONVERSATIONS = "conversations_cache"
            const val TABLE_MESSAGES = "messages_cache"
        }
    }
}
