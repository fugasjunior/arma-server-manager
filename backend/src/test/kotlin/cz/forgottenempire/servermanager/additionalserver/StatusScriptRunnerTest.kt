package cz.forgottenempire.servermanager.additionalserver

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.Optional
import java.util.concurrent.TimeUnit

@DisabledOnOs(OS.WINDOWS, disabledReason = "Runs POSIX shell scripts")
class StatusScriptRunnerTest {

    @TempDir
    private lateinit var directory: Path

    private val runner = StatusScriptRunner()

    @Test
    fun `reads player counts from the script's output`() {
        val script = script("""echo '{"playersOnline": 3, "maxPlayers": 20}'""")

        assertThat(runner.query(script, 25565, TIMEOUT)).isEqualTo(StatusQueryResult(3, 20))
    }

    @Test
    fun `passes the inputs as environment variables`() {
        val script = script(
            """
            [ "${'$'}ASM_STATUS_SCRIPT_VERSION" = 1 ] && [ "${'$'}ASM_QUERY_HOST" = 127.0.0.1 ] || exit 1
            echo "{\"playersOnline\": ${'$'}ASM_QUERY_PORT}"
            """.trimIndent(),
        )

        assertThat(runner.query(script, 25565, TIMEOUT)).isEqualTo(StatusQueryResult(25565, null))
    }

    @Test
    fun `treats missing and null fields as unknown`() {
        val script = script("""echo '{"maxPlayers": null}'""")

        assertThat(runner.query(script, 25565, TIMEOUT)).isEqualTo(StatusQueryResult(null, null))
    }

    @Test
    fun `ignores unknown fields`() {
        val script = script("""echo '{"playersOnline": 1, "players": ["Alice"], "map": "world", "future": {"a": 1}}'""")

        assertThat(runner.query(script, 25565, TIMEOUT)).isEqualTo(StatusQueryResult(1, null))
    }

    @Test
    fun `rejects a known field with the wrong type`() {
        for (value in listOf("\"3\"", "-1", "2.5", "true", "99999999999")) {
            val script = script("""echo '{"playersOnline": $value}'""")

            assertThatThrownBy { runner.query(script, 25565, TIMEOUT) }
                .`as`(value)
                .isInstanceOf(StatusQueryException::class.java)
                .hasMessageContaining("'playersOnline'")
        }
    }

    @Test
    fun `rejects output that isn't a single JSON object`() {
        for (output in listOf("", "not json", "[1, 2]", "{} {}")) {
            val script = script("printf '%s' '$output'")

            assertThatThrownBy { runner.query(script, 25565, TIMEOUT) }
                .`as`(output)
                .isInstanceOf(StatusQueryException::class.java)
                .hasMessageContaining("single JSON object")
        }
    }

    @Test
    fun `exit code 1 means no answer, with the last stderr line as the reason`() {
        val script = script(
            """
            echo 'querying' >&2
            echo 'connect ECONNREFUSED' >&2
            exit 1
            """.trimIndent(),
        )

        assertThatThrownBy { runner.query(script, 25565, TIMEOUT) }
            .isInstanceOf(StatusQueryException::class.java)
            .hasMessage("the script reported no answer: connect ECONNREFUSED")
    }

    @Test
    fun `reserved exit codes count as no answer`() {
        val script = script(
            """
            echo '{"playersOnline": 3}'
            exit 2
            """.trimIndent(),
        )

        assertThatThrownBy { runner.query(script, 25565, TIMEOUT) }
            .isInstanceOf(StatusQueryException::class.java)
            .hasMessage("the script exited with reserved exit code 2")
    }

    @Test
    fun `kills a script that runs too long, including its child processes`() {
        val childPidFile = directory.resolve("child.pid")
        val script = script(
            """
            sleep 60 &
            echo ${'$'}! > '$childPidFile'
            wait
            """.trimIndent(),
        )

        assertThatThrownBy { runner.query(script, 25565, Duration.ofSeconds(1)) }
            .isInstanceOf(StatusQueryException::class.java)
            .hasMessage("the script didn't finish within 1 s")

        val childPid = Files.readString(childPidFile).trim().toLong()
        ProcessHandle.of(childPid).ifPresent { it.onExit().get(5, TimeUnit.SECONDS) }
        assertThat(ProcessHandle.of(childPid).map { it.isAlive }).isNotEqualTo(Optional.of(true))
    }

    private fun script(body: String): Path {
        val script = Files.writeString(directory.resolve("status-${System.nanoTime()}.sh"), "#!/bin/sh\n$body\n")
        script.toFile().setExecutable(true)
        return script
    }

    companion object {
        private val TIMEOUT = Duration.ofSeconds(5)
    }
}
