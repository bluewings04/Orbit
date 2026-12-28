package com.example.companion2

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

// Guide pages ("Orbit_응대자료") kept in a small SQLite table on this phone. Android 9's built-in
// SQLite has no FTS5 trigram tokenizer, so this uses a plain table and ranks matches in
// KnowledgeMatcher after reading the rows (a facility's guide is small enough for that). Nothing
// here leaves the phone.
class KnowledgeStore(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {
    private val index = KnowledgeIndex()
    @Volatile private var loaded = false

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $TABLE (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "source_id TEXT NOT NULL, " +
                "title TEXT NOT NULL, " +
                "body TEXT NOT NULL, " +
                "keywords TEXT NOT NULL, " +
                "updated_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX index_knowledge_source_id ON $TABLE(source_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE")
        onCreate(db)
    }

    @Synchronized
    private fun loadedIndex(): KnowledgeIndex {
        if (loaded) return index
        try {
            readableDatabase.query(
                TABLE, arrayOf("id", "source_id", "title", "body", "keywords"),
                null, null, null, null, "id ASC"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    index.upsert(
                        KnowledgeEntry(
                            id = cursor.getLong(0),
                            sourceId = cursor.getString(1),
                            title = cursor.getString(2),
                            body = cursor.getString(3),
                            keywords = cursor.getString(4)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("Orbit", "Couldn't read the guide pages", e)
        }
        loaded = true
        return index
    }

    // Saves a page; the same sourceId replaces whatever was stored for it before
    @Synchronized
    fun upsertDocument(sourceId: String, title: String, body: String, keywords: String) {
        val id = sourceId.trim()
        if (id.isEmpty()) return
        val saved = try {
            val values = ContentValues().apply {
                put("source_id", id)
                put("title", title)
                put("body", body)
                put("keywords", keywords)
                put("updated_at", System.currentTimeMillis())
            }
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.delete(TABLE, "source_id = ?", arrayOf(id))
                db.insertOrThrow(TABLE, null, values)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            true
        } catch (e: Exception) {
            Log.w("Orbit", "Couldn't save a guide page", e)
            false
        }
        if (saved) loadedIndex().replace(id, title, body, keywords)
    }

    // Removes every page from one source (a document that was deleted or moved)
    @Synchronized
    fun purgeSource(sourceId: String) {
        val id = sourceId.trim()
        val removed = try {
            writableDatabase.delete(TABLE, "source_id = ?", arrayOf(id)) >= 0
        } catch (e: Exception) {
            Log.w("Orbit", "Couldn't remove a guide page", e)
            false
        }
        if (removed) loadedIndex().purgeSource(id)
    }

    @Synchronized
    fun purgeAll() {
        val cleared = try {
            writableDatabase.delete(TABLE, null, null) >= 0
        } catch (e: Exception) {
            Log.w("Orbit", "Couldn't clear the guide pages", e)
            false
        }
        if (cleared) loadedIndex().purgeAll()
    }

    @Synchronized
    fun entryCount(): Int = loadedIndex().count()

    @Synchronized
    fun search(query: String, limit: Int = KnowledgeMatcher.DEFAULT_LIMIT): List<KnowledgeEntry> =
        loadedIndex().search(query, limit)

    // The tool's JSON answer. Even if the database or a row fails, it answers safely with NO_MATCH.
    @Synchronized
    fun formatSearchResponse(query: String, limit: Int = KnowledgeMatcher.DEFAULT_LIMIT): String = try {
        KnowledgeMatcher.formatResponse(search(query, limit))
    } catch (e: Exception) {
        Log.w("Orbit", "Guide lookup failed", e)
        KnowledgeMatcher.formatResponse(emptyList())
    }

    // 100% fictional sample pages ("샘플 안내센터"), stored only when the person asks for them from
    // Settings — never loaded at start-up, so real guide data is never mixed with test data.
    @Synchronized
    fun loadSampleFixture() {
        for (entry in SAMPLE_GUIDE) {
            upsertDocument(entry.sourceId, entry.title, entry.body, entry.keywords)
        }
    }

    companion object {
        private const val DB_NAME = "orbit_knowledge.db"
        private const val DB_VERSION = 1
        private const val TABLE = "knowledge_entries"
    }
}
