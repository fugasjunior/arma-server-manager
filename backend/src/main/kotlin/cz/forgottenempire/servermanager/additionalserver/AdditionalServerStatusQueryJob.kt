package cz.forgottenempire.servermanager.additionalserver

import cz.forgottenempire.servermanager.common.ServerStatus
import cz.forgottenempire.servermanager.common.SourceQuery
import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.Executors

/**
 * Queries running additional servers for their status. A starting server becomes running once it answers;
 * failed queries leave the status and the last known player counts as they are.
 */
@Component
class AdditionalServerStatusQueryJob internal constructor(
    private val instanceInfoRepository: AdditionalServerInstanceInfoRepository,
    private val serverRepository: AdditionalServerRepository,
    private val sourceQuery: SourceQuery,
    private val statusScripts: StatusScripts,
    private val statusScriptRunner: StatusScriptRunner,
) {

    @Scheduled(fixedDelay = 10_000)
    fun queryServers() {
        val instances = instanceInfoRepository.all.filter { it.status() in QUERIED_STATUSES }
        if (instances.isEmpty()) return
        val servers = serverRepository.findAllById(instances.map { it.id() }).associateBy { it.id }

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            for (instance in instances) {
                val server = servers[instance.id()] ?: continue
                if (isQueryable(server)) {
                    executor.execute { query(instance, server) }
                }
            }
        }
    }

    private fun isQueryable(server: AdditionalServer) = server.queryPort != null &&
        when (server.queryType) {
            AdditionalServerQueryType.A2S -> true
            AdditionalServerQueryType.SCRIPT -> server.queryScript != null
            else -> false
        }

    private fun query(instance: AdditionalServerInstanceInfo, server: AdditionalServer) {
        val result = try {
            queryStatus(server)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            return
        } catch (e: Exception) {
            warnIfLongRunning(instance, server, e)
            return
        }
        // Only if unchanged since the snapshot, so a stop or crash in the meantime isn't overwritten
        instanceInfoRepository.replaceServerInstanceInfo(instance.id(), instance, answered(instance, result))
    }

    private fun queryStatus(server: AdditionalServer): StatusQueryResult = when (server.queryType) {
        AdditionalServerQueryType.A2S -> sourceQuery.queryInfo(server.queryPort, QUERY_TIMEOUT)
            .let { StatusQueryResult(it.numOfPlayers, it.maxPlayers) }

        AdditionalServerQueryType.SCRIPT -> statusScriptRunner.query(
            resolveScript(server),
            server.queryPort,
            QUERY_TIMEOUT,
        )

        else -> error("Server ${server.id} has no status query")
    }

    private fun resolveScript(server: AdditionalServer) = try {
        statusScripts.resolve(server.queryScript)
    } catch (e: CustomUserErrorException) {
        throw StatusQueryException(e.message ?: "the status script can't be used")
    }

    private fun answered(instance: AdditionalServerInstanceInfo, result: StatusQueryResult) =
        AdditionalServerInstanceInfo(
            instance.id(),
            true,
            ServerStatus.RUNNING,
            instance.startedAt(),
            instance.process(),
            result.playersOnline,
            result.maxPlayers,
        )

    private fun warnIfLongRunning(instance: AdditionalServerInstanceInfo, server: AdditionalServer, e: Exception) {
        if (instance.startedAt().isBefore(LocalDateTime.now().minus(WARNING_GRACE_PERIOD))) {
            log.warn(
                "Server '{}' (ID {}) did not answer the {}: {}",
                server.name,
                server.id,
                describeQuery(server),
                if (e is StatusQueryException) e.message else e.toString(),
            )
        }
    }

    private fun describeQuery(server: AdditionalServer) = when (server.queryType) {
        AdditionalServerQueryType.SCRIPT -> "status script '${server.queryScript}' on port ${server.queryPort}"
        else -> "A2S query on port ${server.queryPort}"
    }

    companion object {
        private val log = LoggerFactory.getLogger(AdditionalServerStatusQueryJob::class.java)
        private val QUERY_TIMEOUT = Duration.ofSeconds(5)
        private val WARNING_GRACE_PERIOD = Duration.ofMinutes(1)
        private val QUERIED_STATUSES = setOf(ServerStatus.STARTING, ServerStatus.RUNNING)
    }
}
