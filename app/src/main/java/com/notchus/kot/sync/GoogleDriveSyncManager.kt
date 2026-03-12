package com.notchus.kot.sync

import android.content.Context
import android.util.Log
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.ByteArrayContent
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.drive.model.File as DriveFile
import com.notchus.kot.data.NoteEntity
import com.notchus.kot.data.NoteRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SyncPayload(
    val notes: List<SyncNote>,
    val lastSyncTime: Long = System.currentTimeMillis()
)

@Serializable
data class SyncNote(
    val id: String,
    val text: String,
    val category: String,
    val scheduledTime: Long? = null,
    val createdAt: Long
)

@Singleton
class GoogleDriveSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val noteRepository: NoteRepository
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private var driveService: Drive? = null

    fun initWithAccount(accountName: String) {
        val credential = GoogleAccountCredential.usingOAuth2(
            context, listOf(DriveScopes.DRIVE_APPDATA)
        ).apply {
            selectedAccountName = accountName
        }

        driveService = Drive.Builder(
            NetHttpTransport(),
            GsonFactory.getDefaultInstance(),
            credential
        )
            .setApplicationName("Notchus")
            .build()
    }

    suspend fun sync() = withContext(Dispatchers.IO) {
        val drive = driveService ?: run {
            Log.w(TAG, "Drive service not initialized")
            return@withContext
        }

        try {
            // 1. Get unsynced local notes
            val unsyncedNotes = noteRepository.getUnsynced()

            // 2. Pull remote data
            val remotePayload = pullFromDrive(drive)

            // 3. Merge
            val allNotes = mergeNotes(unsyncedNotes, remotePayload)

            // 4. Push merged result
            pushToDrive(drive, allNotes)

            // 5. Mark local notes as synced
            if (unsyncedNotes.isNotEmpty()) {
                noteRepository.markSynced(unsyncedNotes.map { it.id })
            }

            // 6. Insert any remote-only notes locally
            val localIds = unsyncedNotes.map { it.id }.toSet()
            val remoteOnly = allNotes.filter { it.id !in localIds }
            if (remoteOnly.isNotEmpty()) {
                noteRepository.insertAll(remoteOnly.map { syncNote ->
                    NoteEntity(
                        id = syncNote.id,
                        text = syncNote.text,
                        category = syncNote.category,
                        scheduledTime = syncNote.scheduledTime,
                        createdAt = syncNote.createdAt,
                        synced = true
                    )
                })
            }

            Log.d(TAG, "Sync completed: ${allNotes.size} total notes")
        } catch (e: Exception) {
            Log.e(TAG, "Sync failed", e)
        }
    }

    private fun pullFromDrive(drive: Drive): SyncPayload? {
        val fileId = findSyncFile(drive) ?: return null

        val outputStream = ByteArrayOutputStream()
        drive.files().get(fileId).executeMediaAndDownloadTo(outputStream)
        val content = outputStream.toString("UTF-8")

        return try {
            json.decodeFromString<SyncPayload>(content)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse remote sync data", e)
            null
        }
    }

    private fun pushToDrive(drive: Drive, notes: List<SyncNote>) {
        val payload = SyncPayload(notes = notes)
        val content = json.encodeToString(payload)
        val mediaContent = ByteArrayContent.fromString("application/json", content)

        val existingFileId = findSyncFile(drive)

        if (existingFileId != null) {
            drive.files().update(existingFileId, null, mediaContent).execute()
        } else {
            val fileMetadata = DriveFile().apply {
                name = SYNC_FILE_NAME
                parents = listOf("appDataFolder")
            }
            drive.files().create(fileMetadata, mediaContent)
                .setFields("id")
                .execute()
        }
    }

    private fun findSyncFile(drive: Drive): String? {
        val result = drive.files().list()
            .setSpaces("appDataFolder")
            .setQ("name = '$SYNC_FILE_NAME'")
            .setFields("files(id)")
            .setPageSize(1)
            .execute()

        return result.files?.firstOrNull()?.id
    }

    private fun mergeNotes(localNotes: List<NoteEntity>, remote: SyncPayload?): List<SyncNote> {
        val merged = mutableMapOf<String, SyncNote>()

        // Add remote notes
        remote?.notes?.forEach { note ->
            merged[note.id] = note
        }

        // Add/overwrite with local unsynced notes (local takes precedence)
        localNotes.forEach { note ->
            merged[note.id] = SyncNote(
                id = note.id,
                text = note.text,
                category = note.category,
                scheduledTime = note.scheduledTime,
                createdAt = note.createdAt
            )
        }

        return merged.values.toList()
    }

    companion object {
        private const val TAG = "GoogleDriveSync"
        private const val SYNC_FILE_NAME = "notchus_notes.json"
    }
}
