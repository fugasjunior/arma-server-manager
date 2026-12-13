package cz.forgottenempire.servermanager.additionalserver

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** What a status query reported; null fields weren't reported. */
data class StatusQueryResult(val playersOnline: Int?, val maxPlayers: Int?)

/** A status query that didn't get an answer; the message says why. */
class StatusQueryException(message: String) : RuntimeException(message)

/**
 * Runs a status script under the contract documented in the README ("Status scripts"). The contract only ever grows
 * by additions: inputs are named `ASM_*` env vars, unknown output fields are ignored, exit codes other than 0 and 1
 * are reserved.
 */
@Component
class StatusScriptRunner {

    fun query(script: Path, port: Int, timeout: Duration): StatusQueryResult {
        val process = ProcessBuilder(script.toString())
            .directory(script.parent.toFile())
            .apply {
                environment()["ASM_STATUS_SCRIPT_VERSION"] = CONTRACT_VERSION
                environment()["ASM_QUERY_HOST"] = QUERY_HOST
                environment()["ASM_QUERY_PORT"] = port.toString()
            }
            .start()
        process.outputStream.close()

        // Not joined: a process that escaped the kill and still holds a pipe must not block the query job
        val stdout = CompletableFuture.supplyAsync({ readCapped(process.inputStream) }, READERS)
        val stderr = CompletableFuture.supplyAsync({ readCapped(process.errorStream) }, READERS)
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw StatusQueryException("the script didn't finish within ${timeout.toSeconds()} s")
            }
        } finally {
            killWithDescendants(process)
        }
        val errorOutput = output(stderr)
        if (errorOutput.isNotBlank()) {
            log.debug("Status script '{}' wrote to stderr: {}", script.fileName, errorOutput)
        }
        return when (val exitCode = process.exitValue()) {
            0 -> parse(output(stdout))
            1 -> throw StatusQueryException("the script reported no answer${lastLine(errorOutput)}")
            else -> throw StatusQueryException("the script exited with reserved exit code $exitCode")
        }
    }

    private fun output(reader: CompletableFuture<String>): String = try {
        reader.get(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    } catch (_: TimeoutException) {
        throw StatusQueryException("the script's output wasn't closed; a process it started may still be running")
    }

    private fun parse(output: String): StatusQueryResult {
        val json = try {
            JSON.readTree(output)
        } catch (e: JacksonException) {
            throw StatusQueryException("the script's output isn't a single JSON object: ${e.originalMessage}")
        }
        if (json == null || !json.isObject) {
            throw StatusQueryException("the script's output isn't a single JSON object")
        }
        return StatusQueryResult(
            playersOnline = count(json, "playersOnline"),
            maxPlayers = count(json, "maxPlayers"),
        )
    }

    private fun count(json: JsonNode, field: String): Int? {
        val value = json.get(field) ?: return null
        if (value.isNull) return null
        if (!value.isIntegralNumber || !value.canConvertToInt() || value.intValue() < 0) {
            throw StatusQueryException("'$field' in the script's output must be a non-negative integer")
        }
        return value.intValue()
    }

    private fun readCapped(stream: InputStream): String = stream.use {
        val bytes = it.readNBytes(MAX_OUTPUT_BYTES)
        it.transferTo(OutputStream.nullOutputStream())
        bytes.toString(Charsets.UTF_8)
    }

    private fun killWithDescendants(process: Process) {
        val descendants = process.descendants().toList()
        process.destroyForcibly()
        descendants.forEach { it.destroyForcibly() }
    }

    private fun lastLine(output: String): String {
        val line = output.lineSequence().map { it.trim() }.lastOrNull { it.isNotEmpty() } ?: return ""
        return ": " + line.take(MAX_REASON_LENGTH)
    }

    companion object {
        private val log = LoggerFactory.getLogger(StatusScriptRunner::class.java)
        private const val CONTRACT_VERSION = "1"

        // Not "localhost": it may resolve to ::1 first, which IPv4-only query tools (e.g. GameDig over UDP) can't reach
        private const val QUERY_HOST = "127.0.0.1"
        private const val MAX_OUTPUT_BYTES = 64 * 1024
        private const val MAX_REASON_LENGTH = 200
        private const val READ_TIMEOUT_SECONDS = 5L
        private val READERS = Executors.newVirtualThreadPerTaskExecutor()
        private val JSON: JsonMapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build()
    }
}
