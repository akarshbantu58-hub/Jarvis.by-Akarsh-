package com.example.tools

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.database.NoteDao
import com.example.database.NoteEntity
import com.example.database.ReminderDao
import com.example.database.ReminderEntity
import com.example.notifications.JarvisNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class NotesRepository(private val noteDao: NoteDao) {
    fun observeAll(): Flow<List<NoteEntity>> = noteDao.observeAll()
    fun search(query: String): Flow<List<NoteEntity>> = noteDao.search(query)

    suspend fun saveNote(id: Long = 0, title: String, content: String, tag: String = "General") {
        noteDao.upsert(
            NoteEntity(
                id = id,
                title = title.ifBlank { "Untitled Note" }.trim(),
                content = content.trim(),
                tag = tag.ifBlank { "General" }.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNote(id: Long) = noteDao.deleteById(id)
}

class RemindersRepository(private val reminderDao: ReminderDao) {
    fun observeAll(): Flow<List<ReminderEntity>> = reminderDao.observeAll()

    suspend fun addReminder(context: Context, title: String, delayMinutes: Int) {
        val triggerAt = System.currentTimeMillis() + (delayMinutes.coerceAtLeast(1) * 60_000L)
        val id = reminderDao.upsert(
            ReminderEntity(
                title = title.ifBlank { "JARVIS Reminder" }.trim(),
                triggerAtMillis = triggerAt
            )
        )
        JarvisNotificationManager.postReminderOrTimerNotification(
            context = context,
            id = 3000 + id.toInt(),
            title = "Reminder Scheduled: $title",
            body = "Scheduled for $delayMinutes minute(s) from now."
        )
    }

    suspend fun toggleCompleted(id: Long, completed: Boolean) = reminderDao.setCompleted(id, completed)
    suspend fun deleteReminder(id: Long) = reminderDao.deleteById(id)
}

data class TimerState(
    val label: String = "Focus Timer",
    val totalSeconds: Int = 300,
    val remainingSeconds: Int = 300,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false
)

class TimerController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    fun start(seconds: Int, label: String = "JARVIS Timer") {
        job?.cancel()
        val safeSeconds = seconds.coerceIn(1, 86400)
        _state.value = TimerState(
            label = label.ifBlank { "JARVIS Timer" },
            totalSeconds = safeSeconds,
            remainingSeconds = safeSeconds,
            isRunning = true,
            isFinished = false
        )
        launchTicker()
    }

    fun pause() {
        job?.cancel()
        _state.value = _state.value.copy(isRunning = false)
    }

    fun resume() {
        val current = _state.value
        if (!current.isRunning && current.remainingSeconds > 0 && !current.isFinished) {
            _state.value = current.copy(isRunning = true)
            launchTicker()
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = TimerState()
    }

    private fun launchTicker() {
        job = scope.launch {
            while (isActive && _state.value.remainingSeconds > 0 && _state.value.isRunning) {
                delay(1000L)
                val next = _state.value.remainingSeconds - 1
                if (next <= 0) {
                    _state.value = _state.value.copy(
                        remainingSeconds = 0,
                        isRunning = false,
                        isFinished = true
                    )
                    JarvisNotificationManager.postReminderOrTimerNotification(
                        context = context,
                        id = 4001,
                        title = "Timer Complete",
                        body = "${_state.value.label} finished."
                    )
                    break
                } else {
                    _state.value = _state.value.copy(remainingSeconds = next)
                }
            }
        }
    }
}

data class DocumentPreview(
    val displayName: String,
    val mimeType: String,
    val textContent: String
)

class FileAssistantTool(private val context: Context) {
    fun readTextDocument(uri: Uri): Result<DocumentPreview> {
        return runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var fileName = "Selected Document"
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIndex) ?: fileName
                }
            }
            val content = resolver.openInputStream(uri)?.use { stream ->
                val bytes = ByteArray(64 * 1024)
                val read = stream.read(bytes)
                if (read > 0) String(bytes, 0, read, Charsets.UTF_8) else ""
            }.orEmpty()
            DocumentPreview(
                displayName = fileName,
                mimeType = mimeType,
                textContent = content.ifBlank { "(Binary or empty file — $mimeType)" }
            )
        }
    }
}
