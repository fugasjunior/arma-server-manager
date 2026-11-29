package cz.forgottenempire.servermanager.common

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.streams.asSequence

/**
 * Stops a process together with all of its descendants: SIGTERM, then SIGKILL if the tree hasn't exited
 * within the grace period. Blocks until the whole process tree has exited.
 *
 * On Windows, [Process.destroy] terminates immediately, so there is no graceful phase there.
 */
@Component
class ProcessStopper(
    @Value($$"${server.stop.grace-period-seconds:60}") gracePeriodSeconds: Long,
) {
    private val gracePeriod: Duration = Duration.ofSeconds(gracePeriodSeconds)

    fun stop(process: Process) {
        // Snapshot before signalling: once the parent exits, its children are re-parented and no longer listed.
        val descendants = process.descendants().asSequence().toList()
        try {
            descendants.forEach(ProcessHandle::destroy)
            process.destroy()
            if (awaitExit(process, descendants, gracePeriod)) return

            log.warn("Process {} did not exit within {} after SIGTERM, killing it", process.pid(), gracePeriod)
            killAll(process, descendants)
        } catch (_: InterruptedException) {
            // Can't wait any longer, so kill without waiting for the exit to be confirmed
            descendants.forEach(ProcessHandle::destroyForcibly)
            process.destroyForcibly()
            Thread.currentThread().interrupt()
        }
    }

    private fun killAll(process: Process, descendants: List<ProcessHandle>) {
        descendants.forEach(ProcessHandle::destroyForcibly)
        process.destroyForcibly()
        awaitExit(process, descendants, FORCED_EXIT_WAIT)
    }

    private fun awaitExit(process: Process, descendants: List<ProcessHandle>, timeout: Duration): Boolean {
        val deadline = System.nanoTime() + timeout.toNanos()
        return process.waitFor(nanosUntil(deadline), TimeUnit.NANOSECONDS) &&
            descendants.all { awaitExit(it, deadline) }
    }

    private fun awaitExit(handle: ProcessHandle, deadline: Long): Boolean = try {
        handle.onExit().get(nanosUntil(deadline), TimeUnit.NANOSECONDS)
        true
    } catch (_: TimeoutException) {
        false
    }

    private fun nanosUntil(deadline: Long) = maxOf(0, deadline - System.nanoTime())

    companion object {
        private val log = LoggerFactory.getLogger(ProcessStopper::class.java)
        private val FORCED_EXIT_WAIT: Duration = Duration.ofSeconds(5)
    }
}
