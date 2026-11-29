package cz.forgottenempire.servermanager.common

import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.streams.asSequence

@EnabledOnOs(OS.LINUX, OS.MAC)
class ProcessStopperTest {

    private val stopper = ProcessStopper(GRACE_PERIOD_SECONDS)

    @Test
    fun `stop returns as soon as process exits on SIGTERM`() {
        val process = start("sleep 60")

        val elapsed = timed { stopper.stop(process) }

        assertThat(process.isAlive).isFalse()
        assertThat(elapsed).isLessThan(Duration.ofSeconds(GRACE_PERIOD_SECONDS))
    }

    @Test
    fun `stop kills process that ignores SIGTERM after grace period`() {
        val process = start("trap '' TERM; sleep 60")

        val elapsed = timed { stopper.stop(process) }

        assertThat(process.isAlive).isFalse()
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofSeconds(GRACE_PERIOD_SECONDS))
    }

    @Test
    fun `stop kills descendant that ignores SIGTERM after its parent exited`() {
        val process = start("(trap '' TERM; sleep 60; true) & wait")
        await().atMost(Duration.ofSeconds(2)).until { process.descendants().count() > 0 }
        val descendants = process.descendants().asSequence().toList()

        stopper.stop(process)

        assertThat(process.isAlive).isFalse()
        assertThat(descendants).noneMatch { it.isAlive }
    }

    @Test
    fun `stop when interrupted kills process immediately and keeps interrupt flag`() {
        val process = start("trap '' TERM; sleep 60")

        Thread.currentThread().interrupt()
        try {
            stopper.stop(process)
            assertThat(Thread.currentThread().isInterrupted).isTrue()
        } finally {
            Thread.interrupted()
        }

        assertThat(process.waitFor(2, TimeUnit.SECONDS)).isTrue()
    }

    @Test
    fun `stop terminates descendants of a wrapper script`() {
        val process = start("sleep 60 & wait")
        await().atMost(Duration.ofSeconds(2)).until { process.descendants().count() > 0 }
        val child = process.descendants().asSequence().first()

        stopper.stop(process)

        assertThat(process.isAlive).isFalse()
        assertThat(child.isAlive).isFalse()
    }

    private fun start(script: String): Process = ProcessBuilder("sh", "-c", script).start()

    private fun timed(action: () -> Unit): Duration {
        val start = System.nanoTime()
        action()
        return Duration.ofNanos(System.nanoTime() - start)
    }

    companion object {
        private const val GRACE_PERIOD_SECONDS = 2L
    }
}
