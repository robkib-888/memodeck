package com.memodeck.flashcards.data.apkg

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.data.db.CardQueue
import com.memodeck.flashcards.data.db.CardType
import com.memodeck.flashcards.data.repository.FlashcardRepository
import com.memodeck.flashcards.util.CardContentFormatter
import com.memodeck.flashcards.util.ClozeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipInputStream

class ApkgImporter(private val context: Context, private val repo: FlashcardRepository) {

    data class Report(val decks: Int, val cards: Int, val skipped: Int, val media: Int)

    private class NoteRow(val guid: String, val mid: Long, val fields: List<String>, val tags: String)

    suspend fun import(uri: Uri, onProgress: (String) -> Unit): Report = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "apkg_" + UUID.randomUUID())
        tmp.mkdirs()
        try {
            onProgress("Extracting archive…")
            extract(uri, tmp)
            val col = File(tmp, "collection.anki21").takeIf { it.exists() }
                ?: File(tmp, "collection.anki2").takeIf { it.exists() }
                ?: throw IOException(
                    if (File(tmp, "collection.anki21b").exists())
                        "This deck uses Anki's newest export format. In Anki, re-export it with “Support older Anki versions” ticked."
                    else "No Anki collection found in this file."
                )
            onProgress("Copying media…")
            val media = copyMedia(tmp)
            onProgress("Reading collection…")
            readCollection(col, media, onProgress)
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun extract(uri: Uri, dest: File) {
        val root = dest.canonicalPath + File.separator
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val out = File(dest, entry.name)
                    // Zip Slip protection
                    if (!out.canonicalPath.startsWith(root)) throw SecurityException("Blocked unsafe path in archive")
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: throw IOException("Cannot open file")
    }

    private fun copyMedia(tmp: File): Int {
        val manifest = File(tmp, "media")
        if (!manifest.exists()) return 0
        val dir = CardContentFormatter.mediaDir(context)
        dir.mkdirs()
        val obj = try {
            JSONObject(manifest.readText())
        } catch (e: Exception) {
            return 0
        }
        var n = 0
        obj.keys().forEach { key ->
            val src = File(tmp, key)
            val name = obj.optString(key)
            if (src.isFile && name.isNotBlank()) {
                src.copyTo(File(dir, File(name).name), overwrite = true)
                n++
            }
        }
        return n
    }

    private suspend fun readCollection(file: File, mediaCount: Int, onProgress: (String) -> Unit): Report {
        val sq = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            throw IOException("Could not open the Anki collection: ${e.message}")
        }
        try {
            var crt = 0L
            var decksJson = "{}"
            var modelsJson = "{}"
            try {
                sq.rawQuery("SELECT crt, decks, models FROM col LIMIT 1", null).use { c ->
                    if (c.moveToFirst()) {
                        crt = c.getLong(0)
                        decksJson = c.getString(1)
                        modelsJson = c.getString(2)
                    }
                }
            } catch (e: Exception) {
                throw IOException("Unsupported Anki collection format. Re-export with “Support older Anki versions” ticked.")
            }

            val deckNames = HashMap<Long, String>()
            JSONObject(decksJson).let { o ->
                o.keys().forEach { k -> deckNames[k.toLong()] = o.getJSONObject(k).getString("name") }
            }
            val models = HashMap<Long, Pair<Int, Int>>() // modelId -> (type, templateCount)
            JSONObject(modelsJson).let { o ->
                o.keys().forEach { k ->
                    val m = o.getJSONObject(k)
                    models[k.toLong()] = m.optInt("type", 0) to (m.optJSONArray("tmpls")?.length() ?: 1)
                }
            }

            val notes = HashMap<Long, NoteRow>()
            sq.rawQuery("SELECT id, guid, mid, flds, tags FROM notes", null).use { c ->
                while (c.moveToNext()) {
                    notes[c.getLong(0)] = NoteRow(
                        c.getString(1), c.getLong(2), c.getString(3).split('\u001f'), c.getString(4).trim()
                    )
                }
            }

            val deckIds = HashMap<Long, Long>()
            val batch = ArrayList<CardEntity>()
            var inserted = 0
            var total = 0
            val now = System.currentTimeMillis()

            repo.db.withTransaction {
                sq.rawQuery(
                    "SELECT nid, did, ord, type, due, ivl, factor, reps, lapses FROM cards", null
                ).use { c ->
                    while (c.moveToNext()) {
                        val note = notes[c.getLong(0)] ?: continue
                        total++
                        val did = c.getLong(1)
                        val ord = c.getInt(2)
                        val type = c.getInt(3)
                        val due = c.getLong(4)
                        val ivl = c.getInt(5).coerceAtLeast(0)
                        val factor = c.getInt(6)
                        val name = deckNames[did] ?: "Default"
                        val deckId = deckIds.getOrPut(did) { repo.ensureDeckPath(name) }

                        val (mtype, tcount) = models[note.mid] ?: (0 to 1)
                        val f = note.fields
                        val front: String
                        val back: String
                        val ctype: CardType
                        if (mtype == 1) {
                            val src = f.getOrElse(0) { "" }
                            val extra = f.getOrElse(1) { "" }
                            front = ClozeUtil.render(src, ord + 1, true)
                            back = ClozeUtil.render(src, ord + 1, false) +
                                if (extra.isBlank()) "" else "<br><br>$extra"
                            ctype = CardType.CLOZE
                        } else if (ord == 1 && tcount >= 2 && f.size >= 2) {
                            front = f[1]
                            back = f[0]
                            ctype = CardType.REVERSED
                        } else {
                            front = f.getOrElse(0) { "" }
                            back = f.drop(1).joinToString("<br><hr><br>")
                            ctype = CardType.BASIC
                        }

                        val (queue, dueMs) = when (type) {
                            2 -> CardQueue.REVIEW to (crt + due * 86_400L) * 1000L
                            1 -> CardQueue.LEARNING to now
                            3 -> CardQueue.RELEARNING to now
                            else -> CardQueue.NEW to 0L
                        }
                        val ease = (if (factor <= 0) 2.5f else factor / 1000f).coerceAtLeast(1.3f)

                        batch.add(
                            CardEntity(
                                deckId = deckId,
                                noteGuid = note.guid,
                                ord = ord,
                                type = ctype,
                                front = front,
                                back = back,
                                tags = note.tags,
                                queue = queue,
                                due = dueMs,
                                interval = ivl,
                                ease = ease,
                                reps = c.getInt(7),
                                lapses = c.getInt(8)
                            )
                        )
                        if (batch.size >= 500) {
                            inserted += repo.insertCards(batch)
                            batch.clear()
                            onProgress("Imported $total cards…")
                        }
                    }
                }
                if (batch.isNotEmpty()) {
                    inserted += repo.insertCards(batch)
                    batch.clear()
                }
            }
            return Report(deckIds.size, inserted, total - inserted, mediaCount)
        } finally {
            sq.close()
        }
    }
}
