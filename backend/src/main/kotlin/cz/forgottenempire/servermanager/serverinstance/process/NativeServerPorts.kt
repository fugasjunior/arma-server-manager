package cz.forgottenempire.servermanager.serverinstance.process

import cz.forgottenempire.servermanager.common.PortUsage
import cz.forgottenempire.servermanager.common.RunningServerPorts
import cz.forgottenempire.servermanager.common.ServerKind
import cz.forgottenempire.servermanager.serverinstance.ServerRepository
import org.springframework.stereotype.Component

@Component
class NativeServerPorts(
    private val processRepository: ServerProcessRepository,
    private val serverRepository: ServerRepository,
) : RunningServerPorts {

    override fun runningServerPorts(): List<PortUsage> {
        val runningIds = processRepository.all.filter { it.isAlive }.map { it.serverId }
        return serverRepository.findAllById(runningIds)
            .map { PortUsage(ServerKind.NATIVE, it.id, it.name, setOf(it.port, it.queryPort)) }
    }
}
