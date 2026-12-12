package cz.forgottenempire.servermanager.common

import cz.forgottenempire.servermanager.serverinstance.exceptions.PortAlreadyTakenException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

enum class ServerKind { NATIVE, ADDITIONAL }

/** Ports used by a running server. */
data class PortUsage(val kind: ServerKind, val serverId: Long, val serverName: String, val ports: Set<Int>)

/** Reports the ports of running servers of one kind. */
fun interface RunningServerPorts {
    fun runningServerPorts(): List<PortUsage>
}

/** Refuses to start a server while another running server, native or additional, uses one of its ports. */
@Component
class PortConflictChecker(private val sources: List<RunningServerPorts>) {

    fun requirePortsFree(kind: ServerKind, serverId: Long, serverName: String, ports: Collection<Int>) {
        val (usage, port) = sources.asSequence()
            .flatMap { it.runningServerPorts() }
            .filterNot { it.kind == kind && it.serverId == serverId }
            .firstNotNullOfOrNull { usage -> ports.firstOrNull { it in usage.ports }?.let { usage to it } }
            ?: return

        log.error(
            "Server '{}' could not be started because server '{}' already uses port {}",
            serverName,
            usage.serverName,
            port,
        )
        throw PortAlreadyTakenException("Port conflict: Server '${usage.serverName}' already uses port $port.")
    }

    companion object {
        private val log = LoggerFactory.getLogger(PortConflictChecker::class.java)
    }
}
