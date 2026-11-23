package com.ruhraga.tracker.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.LruCache
import com.ruhraga.tracker.ui.state.JuzInfo
import com.ruhraga.tracker.ui.state.MushafLineItem
import com.ruhraga.tracker.ui.state.MushafPageData
import com.ruhraga.tracker.ui.state.MushafWord
import com.ruhraga.tracker.ui.state.SurahInfo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Provides thread-safe read-only access to the bundled 604-page 15-line Uthmani Mushaf SQLite DB.
 */
class MushafDatabaseHelper(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val dbMutex = Mutex()
    private val pageCache = LruCache<Int, MushafPageData>(16)

    private var database: SQLiteDatabase? = null
    private var surahsCache: Map<Int, SurahInfo>? = null
    private var juzCache: List<JuzInfo>? = null

    suspend fun ensureReady() = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            ensureDatabaseOpenLocked()
        }
    }

    suspend fun getAllSurahs(): List<SurahInfo> = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            val db = ensureDatabaseOpenLocked()
            loadSurahsMapLocked(db).values.sortedBy { it.id }
        }
    }

    suspend fun getAllJuz(): List<JuzInfo> = withContext(Dispatchers.IO) {
        dbMutex.withLock {
            juzCache?.let { return@withLock it }
            val db = ensureDatabaseOpenLocked()
            val surahs = loadSurahsMapLocked(db)
            val result = mutableListOf<JuzInfo>()
            val cursor = db.rawQuery(
                """
                SELECT juz_number, MIN(page_number) AS start_page, primary_surah_id
                FROM pages
                GROUP BY juz_number
                ORDER BY juz_number ASC
                """.trimIndent(),
                null
            )
            cursor.use {
                while (it.moveToNext()) {
                    val juzNum = it.getInt(0)
                    val startPage = it.getInt(1)
                    val primarySurahId = it.getInt(2)
                    val surahName = surahs[primarySurahId]?.nameSimple ?: "Surah $primarySurahId"
                    result.add(
                        JuzInfo(
                            juzNumber = juzNum,
                            startPage = startPage,
                            startSurahName = surahName
                        )
                    )
                }
            }
            juzCache = result
            result
        }
    }

    suspend fun getPage(pageNumber: Int): MushafPageData = withContext(Dispatchers.IO) {
        val safePage = pageNumber.coerceIn(1, TOTAL_PAGES)
        pageCache.get(safePage)?.let { return@withContext it }

        dbMutex.withLock {
            pageCache.get(safePage)?.let { return@withLock it }
            val db = ensureDatabaseOpenLocked()
            val surahs = loadSurahsMapLocked(db)

            var juzNumber = 1
            var hizbNumber = 1
            var primarySurahId = 1
            db.rawQuery(
                "SELECT juz_number, hizb_number, primary_surah_id FROM pages WHERE page_number = ?",
                arrayOf(safePage.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    juzNumber = cursor.getInt(0)
                    hizbNumber = cursor.getInt(1)
                    primarySurahId = cursor.getInt(2)
                }
            }

            val words = mutableListOf<MushafWord>()
            db.rawQuery(
                """
                SELECT id, page_number, line_number, surah_id, ayah_number,
                       word_position, text_uthmani, text_clean, is_ayah_end
                FROM mushaf_words
                WHERE page_number = ?
                ORDER BY line_number ASC, id ASC
                """.trimIndent(),
                arrayOf(safePage.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    words.add(
                        MushafWord(
                            id = cursor.getInt(0),
                            pageNumber = cursor.getInt(1),
                            lineNumber = cursor.getInt(2),
                            surahId = cursor.getInt(3),
                            ayahNumber = cursor.getInt(4),
                            wordPosition = cursor.getInt(5),
                            textUthmani = cursor.getString(6),
                            textClean = cursor.getString(7),
                            isAyahEnd = cursor.getInt(8) == 1
                        )
                    )
                }
            }

            val primarySurah = surahs[primarySurahId]
                ?: surahs.values.first()
            val wordsByLine = words.groupBy { it.lineNumber }
            val lineItems = mutableListOf<MushafLineItem>()

            db.rawQuery(
                """
                SELECT line_number, line_type, surah_id, is_centered
                FROM page_lines
                WHERE page_number = ?
                ORDER BY line_number ASC
                """.trimIndent(),
                arrayOf(safePage.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val lineNum = cursor.getInt(0)
                    val lineType = cursor.getString(1)
                    val surahId = cursor.getInt(2)
                    val isCentered = cursor.getInt(3) == 1

                    when (lineType) {
                        "surah_header" -> {
                            lineItems.add(
                                MushafLineItem.SurahHeaderLine(surahs[surahId] ?: primarySurah)
                            )
                        }
                        "basmalah" -> {
                            lineItems.add(MushafLineItem.BasmalahLine(surahId))
                        }
                        else -> {
                            lineItems.add(
                                MushafLineItem.TextLine(
                                    lineNumber = lineNum,
                                    words = wordsByLine[lineNum].orEmpty(),
                                    isCentered = isCentered
                                )
                            )
                        }
                    }
                }
            }

            val pageData = MushafPageData(
                pageNumber = safePage,
                juzNumber = juzNumber,
                hizbNumber = hizbNumber,
                primarySurah = primarySurah,
                lines = lineItems,
                allWords = words
            )
            pageCache.put(safePage, pageData)
            pageData
        }
    }

    private fun ensureDatabaseOpenLocked(): SQLiteDatabase {
        database?.takeIf { it.isOpen }?.let { return it }

        val dbFile = appContext.getDatabasePath(DB_NAME)
        val installedVersion = prefs.getInt(KEY_ASSET_DB_VERSION, 0)
        if (!dbFile.exists() || dbFile.length() == 0L || installedVersion != ASSET_DB_VERSION) {
            copyDatabaseAtomically(dbFile)
            prefs.edit().putInt(KEY_ASSET_DB_VERSION, ASSET_DB_VERSION).apply()
        }

        val opened = SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        database = opened
        return opened
    }

    private fun copyDatabaseAtomically(targetFile: File) {
        targetFile.parentFile?.mkdirs()
        val tmpFile = File(targetFile.parentFile, "$DB_NAME.tmp")
        if (tmpFile.exists()) {
            tmpFile.delete()
        }
        appContext.assets.open(DB_NAME).use { input ->
            tmpFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        }
        if (targetFile.exists()) {
            targetFile.delete()
        }
        check(tmpFile.renameTo(targetFile)) {
            "Failed to move copied Mushaf database into place"
        }
    }

    private fun loadSurahsMapLocked(db: SQLiteDatabase): Map<Int, SurahInfo> {
        surahsCache?.let { return it }
        val map = linkedMapOf<Int, SurahInfo>()
        db.rawQuery(
            """
            SELECT id, name_arabic, name_simple, name_translated,
                   revelation_place, ayah_count, start_page, end_page, bismillah_pre
            FROM surahs
            ORDER BY id ASC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getInt(0)
                map[id] = SurahInfo(
                    id = id,
                    nameArabic = cursor.getString(1),
                    nameSimple = cursor.getString(2),
                    nameTranslated = cursor.getString(3),
                    revelationPlace = cursor.getString(4),
                    ayahCount = cursor.getInt(5),
                    startPage = cursor.getInt(6),
                    endPage = cursor.getInt(7),
                    bismillahPre = cursor.getInt(8) == 1
                )
            }
        }
        surahsCache = map
        return map
    }

    fun close() {
        database?.takeIf { it.isOpen }?.close()
        database = null
    }

    companion object {
        const val TOTAL_PAGES = 604
        private const val DB_NAME = "quran_uthmani.db"
        private const val PREFS_NAME = "mushaf_db_meta"
        private const val KEY_ASSET_DB_VERSION = "asset_db_version"
        private const val ASSET_DB_VERSION = 2
    }
}
