package com.max.ai.jarvis

import com.max.ai.core.ActivityLogManager
import com.max.ai.core.LogSeverity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class BackgroundTaskStatus(val label: String) {
    RUNNING("Running"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

data class ManagedTask(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val status: BackgroundTaskStatus = BackgroundTaskStatus.RUNNING,
    val progress: Float = 0f,
    val detail: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

class TaskManager(private val logManager: ActivityLogManager) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()

    private val _tasks = MutableStateFlow<List<ManagedTask>>(emptyList())
    val tasks: StateFlow<List<ManagedTask>> = _tasks.asStateFlow()

    fun launchTask(
        title: String,
        block: suspend (updateProgress: (Float, String) -> Unit) -> Unit
    ): String {
        val task = ManagedTask(title = title)
        _tasks.value = listOf(task) + _tasks.value
        logManager.log("TaskManager", "Started task: $title", LogSeverity.INFO)

        val job = scope.launch {
            runCatching {
                block { progress, detail ->
                    updateTask(task.id) {
                        it.copy(progress = progress.coerceIn(0f, 1f), detail = detail)
                    }
                }
            }.onSuccess {
                updateTask(task.id) {
                    it.copy(status = BackgroundTaskStatus.COMPLETED, progress = 1f)
                }
                logManager.log("TaskManager", "Completed: $title", LogSeverity.SUCCESS)
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) {
                    updateTask(task.id) {
                        it.copy(status = BackgroundTaskStatus.CANCELLED, detail = "Cancelled by user")
                    }
                    logManager.log("TaskManager", "Cancelled: $title", LogSeverity.WARNING)
                } else {
                    val msg = err.localizedMessage ?: "Failed"
                    updateTask(task.id) {
                        it.copy(status = BackgroundTaskStatus.FAILED, detail = msg)
                    }
                    logManager.log("TaskManager", "Failed: $title", LogSeverity.ERROR, msg)
                }
            }
            jobs.remove(task.id)
        }
        jobs[task.id] = job
        return task.id
    }

    fun cancelTask(taskId: String) {
        jobs.remove(taskId)?.cancel()
    }

    fun clearFinished() {
        _tasks.value = _tasks.value.filter { it.status == BackgroundTaskStatus.RUNNING }
    }

    private fun updateTask(id: String, transform: (ManagedTask) -> ManagedTask) {
        _tasks.value = _tasks.value.map { if (it.id == id) transform(it) else it }
    }
}
