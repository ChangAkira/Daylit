package com.changakira.daylit.data.repository

import android.content.Context
import com.changakira.daylit.data.database.AppDatabase
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.util.PhotoReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class PhotoReminderRepository(private val context: Context) {
    private val dao = AppDatabase.getDatabase(context).photoReminderDao()

    val activeRemindersByUriFlow: Flow<Map<String, PhotoReminder>> =
        dao.observeAllPending().map { list ->
            val map = LinkedHashMap<String, PhotoReminder>(list.size)
            for (item in list) {
                map.putIfAbsent(item.photoUri, item)
            }
            map
        }

    suspend fun getById(id: Long): PhotoReminder? = withContext(Dispatchers.IO) {
        dao.getById(id)
    }

    suspend fun getActiveByUri(uri: String): PhotoReminder? = withContext(Dispatchers.IO) {
        dao.getActiveByUri(uri)
    }

    suspend fun scheduleOrUpdate(
        photo: PhotoInfo,
        triggerAtMillis: Long,
        title: String = "",
        note: String = "",
        existingId: Long? = null
    ): PhotoReminder = withContext(Dispatchers.IO) {
        val safeTrigger = triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        val cleanTitle = title.trim().take(60)
        val cleanNote = note.trim().take(300)
        val existing = existingId?.let { dao.getById(it) } ?: dao.getActiveByUri(photo.uri)

        val saved = if (existing != null) {
            PhotoReminderScheduler.cancel(context, existing.id)
            val updated = existing.copy(
                photoUri = photo.uri,
                title = cleanTitle,
                note = cleanNote,
                triggerAtMillis = safeTrigger,
                isFired = false,
                albumName = photo.albumName,
                displayName = photo.displayName,
                bucketId = photo.bucketId,
                isVideo = photo.isVideo
            )
            dao.update(updated)
            updated
        } else {
            val fresh = PhotoReminder(
                photoUri = photo.uri,
                title = cleanTitle,
                note = cleanNote,
                triggerAtMillis = safeTrigger,
                createdAt = System.currentTimeMillis(),
                isFired = false,
                albumName = photo.albumName,
                displayName = photo.displayName,
                bucketId = photo.bucketId,
                isVideo = photo.isVideo
            )
            val newId = dao.insert(fresh)
            fresh.copy(id = newId)
        }
        PhotoReminderScheduler.schedule(context, saved)
        saved
    }

    suspend fun snooze(reminderId: Long, newTriggerAtMillis: Long): PhotoReminder? = withContext(Dispatchers.IO) {
        val existing = dao.getById(reminderId) ?: return@withContext null
        PhotoReminderScheduler.cancel(context, existing.id)
        val updated = existing.copy(
            triggerAtMillis = newTriggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L),
            isFired = false
        )
        dao.update(updated)
        PhotoReminderScheduler.schedule(context, updated)
        updated
    }

    suspend fun markFired(reminderId: Long) = withContext(Dispatchers.IO) {
        dao.markFired(reminderId)
    }

    suspend fun cancelAndDelete(reminderId: Long) = withContext(Dispatchers.IO) {
        PhotoReminderScheduler.cancel(context, reminderId)
        dao.deleteById(reminderId)
    }

    suspend fun cancelAndDeleteByUri(uri: String) = withContext(Dispatchers.IO) {
        cancelAndDeleteByUris(listOf(uri))
    }

    suspend fun cancelAndDeleteByUris(uris: Collection<String>) = withContext(Dispatchers.IO) {
        val distinct = uris.filter { it.isNotBlank() }.distinct()
        if (distinct.isEmpty()) return@withContext
        distinct.chunked(200).forEach { chunk ->
            val rows = dao.getByUris(chunk)
            for (row in rows) {
                PhotoReminderScheduler.cancel(context, row.id)
            }
            dao.deleteByUris(chunk)
        }
    }

    suspend fun getAllPending(): List<PhotoReminder> = withContext(Dispatchers.IO) {
        dao.getAllPending()
    }

    suspend fun migrateUriOnMove(
        oldUri: String,
        newUri: String,
        newAlbumName: String? = null
    ) = withContext(Dispatchers.IO) {
        val cleanOld = oldUri.trim()
        val cleanNew = newUri.trim()
        if (cleanOld.isEmpty() || cleanNew.isEmpty() || cleanOld == cleanNew) return@withContext
        dao.migrateUri(cleanOld, cleanNew, newAlbumName?.takeIf { it.isNotBlank() })
    }
}
