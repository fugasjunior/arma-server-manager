package cz.forgottenempire.servermanager.common

import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Runs long server lifecycle operations (graceful stop, restart) off the request thread.
 * On application shutdown, waits for in-flight operations to finish.
 */
@Component
class ServerLifecycleExecutor {

    private val executor = Executors.newVirtualThreadPerTaskExecutor()

    fun execute(task: Runnable) {
        val loggingTask = Runnable {
            try {
                task.run()
            } catch (e: Exception) {
                log.error("Server lifecycle operation failed", e)
            }
        }
        try {
            executor.execute(loggingTask)
        } catch (_: RejectedExecutionException) {
            // Shutting down: run on the caller's thread so a started stop always completes
            loggingTask.run()
        }
    }

    @PreDestroy
    fun close() = executor.close()

    companion object {
        private val log = LoggerFactory.getLogger(ServerLifecycleExecutor::class.java)
    }
}
