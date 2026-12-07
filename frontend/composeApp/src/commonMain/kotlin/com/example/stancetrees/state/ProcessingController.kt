package com.example.stancetrees.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.stancetrees.data.repository.TreeRepository
import kotlinx.coroutines.delay

//------------------------------------------------------------------#
//                      ProcessingController                        #
//----Responsabilidad:----------------------------------------------#
//    - Consultar periodicamente el estado del pipeline en el       #
//      backend y actualizar el progreso visual de ProcessingScreen #
//------------------------------------------------------------------#

class ProcessingScreenState {
    var progress by mutableStateOf(0f)
    var statusMessage by mutableStateOf("Connecting to server...")
    var isError by mutableStateOf(false)
    var isCompleted by mutableStateOf(false)
    var queuePosition by mutableStateOf<Int?>(null)

    fun setQueued(position: Int, message: String) {
        queuePosition = position
        statusMessage = message
        isError = false
    }

    fun setProcessing(newProgress: Float, newMessage: String) {
        queuePosition = null
        progress = newProgress
        statusMessage = newMessage
        isError = false
    }

    fun setCompleted() {
        queuePosition = null
        progress = 1f
        statusMessage = "Processing complete!"
        isCompleted = true
        isError = false
    }

    fun setError(message: String) {
        statusMessage = message
        isError = true
    }
}

class ProcessingController(
    private val state: ProcessingScreenState,
    private val repository: TreeRepository
) {
    // Sondea GET /status/{taskId} hasta finalizar o reportar error
    suspend fun monitorTask(taskId: String, onCompleted: () -> Unit) {
        while (true) {
            try {
                val status = repository.checkStatus(taskId)
                when (status.status) {
                    "queued" -> {
                        val pos = status.queue_position ?: 1
                        state.setQueued(pos, status.message ?: "Waiting in queue (position $pos)...")
                    }
                    "processing" -> state.setProcessing(
                        newProgress = status.progress / 100f,
                        newMessage = status.message ?: "Processing..."
                    )
                    "completed" -> {
                        state.setCompleted()
                        delay(1500)
                        onCompleted()
                        return
                    }
                    "failed" -> {
                        state.setError("Error: ${status.error ?: status.message ?: "Unknown error"}")
                        return
                    }
                    "not_found" -> {
                        state.setError("Task not found on server.")
                        return
                    }
                }
            } catch (e: Exception) {
                state.statusMessage = "Connection error: ${e.message}"
            }
            delay(2000)
        }
    }
}
