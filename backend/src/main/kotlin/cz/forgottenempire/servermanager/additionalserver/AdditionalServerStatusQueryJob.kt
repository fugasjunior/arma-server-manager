package cz.forgottenempire.servermanager.additionalserver

import com.ibasco.agql.protocols.valve.source.query.info.SourceServer
import cz.forgottenempire.servermanager.common.ServerStatus
import cz.forgottenempire.servermanager.common.SourceQuery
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
) {

    @Scheduled(fixedDelay = 10_000)
    fun queryServers() {
        val instances = instanceInfoRepository.all.filter { it.status() in QUERIED_STATUSES }
        if (instances.isEmpty()) return
        val servers = serverRepository.findAllById(instances.map { it.id() }).associateBy { it.id }

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            for (instance in instances) {
                val server = servers[instance.id()] ?: continue
                if (server.queryType == AdditionalServerQueryType.A2S && server.queryPort != null) {
                    executor.execute { query(instance, server) }
                }
            }
        }
    }

    private fun query(instance: AdditionalServerInstanceInfo, server: AdditionalServer) {
        val result = try {
            sourceQuery.queryInfo(server.queryPort, QUERY_TIMEOUT)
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

    private fun answered(instance: AdditionalServerInstanceInfo, result: SourceServer) = AdditionalServerInstanceInfo(
        instance.id(),
        true,
        ServerStatus.RUNNING,
        instance.startedAt(),
        instance.process(),
        result.numOfPlayers,
        result.maxPlayers,
    )

    private fun warnIfLongRunning(instance: AdditionalServerInstanceInfo, server: AdditionalServer, e: Exception) {
        if (instance.startedAt().isBefore(LocalDateTime.now().minus(WARNING_GRACE_PERIOD))) {
            log.warn(
                "Server '{}' (ID {}) did not answer the status query on port {}: {}",
                server.name,
                server.id,
                server.queryPort,
                e.toString(),
            )
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(AdditionalServerStatusQueryJob::class.java)
        private val QUERY_TIMEOUT = Duration.ofSeconds(5)
        private val WARNING_GRACE_PERIOD = Duration.ofMinutes(1)
        private val QUERIED_STATUSES = setOf(ServerStatus.STARTING, ServerStatus.RUNNING)
    }
}
