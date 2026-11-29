package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AiNoteDatabase
import com.example.data.local.DeletionActionType
import com.example.data.local.DeletionLogEntity
import com.example.data.local.NoteEntity
import com.example.data.local.NoteVersionEntity
import com.example.util.AppLanguage
import com.example.util.AppLocale
import com.example.util.NoteExporter
import com.example.util.SecurityUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AiNoteDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AiNoteDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches AI Note`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("AI Note", appName)
    }

    @Test
    fun `room note soft delete version history and recovery flow`() = runTest {
        val noteDao = db.noteDao()
        val versionDao = db.noteVersionDao()
        val logDao = db.deletionLogDao()
        val userId = "user-1"
        val now = 1_700_000_000_000L

        val note = NoteEntity(
            id = "note-1",
            userId = userId,
            title = "နေ့စဉ်စာရင်း",
            content = "ဟိန်းဇာနည် 29D➡️1000+1000",
            calculatedTotal = 2000.0,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        noteDao.upsertNote(note)
        versionDao.upsertVersion(
            NoteVersionEntity(
                versionId = "ver-1",
                noteId = "note-1",
                userId = userId,
                title = note.title,
                content = note.content,
                calculatedTotal = 2000.0,
                versionNumber = 1,
                changeSummary = "Created",
                createdAtMillis = now
            )
        )

        assertEquals(1, noteDao.observeActiveNotes(userId).first().size)

        // Move to Trash
        noteDao.upsertNote(note.copy(trashed = true, trashedAtMillis = now + 1000))
        logDao.upsertLog(
            DeletionLogEntity(
                logId = "log-1",
                noteId = "note-1",
                userId = userId,
                noteTitle = note.title,
                notePreview = note.content,
                actionType = DeletionActionType.TRASHED.name,
                timestampMillis = now + 1000
            )
        )

        assertEquals(0, noteDao.observeActiveNotes(userId).first().size)
        assertEquals(1, noteDao.observeTrashedNotes(userId).first().size)

        // Recover All from Trash
        noteDao.restoreAllTrashedNotes(userId, now + 2000)
        val activeAfterRestore = noteDao.observeActiveNotes(userId).first()
        assertEquals(1, activeAfterRestore.size)
        assertEquals("ဟိန်းဇာနည် 29D➡️1000+1000", activeAfterRestore.first().content)
        assertEquals(1, versionDao.observeVersionsForNote(userId, "note-1").first().size)
        assertEquals(1, logDao.observeLogs(userId).first().size)
    }

    @Test
    fun `myanmar and english localization strings are populated`() {
        val mm = AppLocale.get(AppLanguage.MYANMAR)
        val en = AppLocale.get(AppLanguage.ENGLISH)
        assertTrue(mm.signInWithGoogle.contains("Google"))
        assertTrue(en.smartCalculator.contains("Calculator"))
        assertNotNull(mm.navHome)
    }

    @Test
    fun `note exporter generates utf8 bom csv and txt with myanmar unicode`() {
        val note = NoteEntity(
            id = "n1",
            userId = "u1",
            title = "စာရင်း",
            content = "ဟိန်းဇာနည် 29D➡️1000+1000",
            calculatedTotal = 2000.0,
            createdAtMillis = 1_700_000_000_000L,
            updatedAtMillis = 1_700_000_000_000L
        )
        val txt = NoteExporter.buildTxtContent(listOf(note))
        val csv = NoteExporter.buildCsvContent(listOf(note))

        assertTrue(txt.contains("ဟိန်းဇာနည် 29D➡️1000+1000"))
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("စာရင်း"))
    }

    @Test
    fun `security utils pin hashing and verification works`() {
        val salt = SecurityUtils.generateSalt()
        val hash = SecurityUtils.hashPin("2468", salt)
        assertTrue(SecurityUtils.verifyPin("2468", salt, hash))
        assertFalse(SecurityUtils.verifyPin("0000", salt, hash))
    }
}
