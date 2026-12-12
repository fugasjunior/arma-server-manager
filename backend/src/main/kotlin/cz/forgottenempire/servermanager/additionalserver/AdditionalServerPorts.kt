package cz.forgottenempire.servermanager.additionalserver

import cz.forgottenempire.servermanager.common.PortUsage
import cz.forgottenempire.servermanager.common.RunningServerPorts
import cz.forgottenempire.servermanager.common.ServerKind
import org.springframework.stereotype.Component

@Component
class AdditionalServerPorts internal constructor(
    private val instanceInfoRepository: AdditionalServerInstanceInfoRepository,
    private val serverRepository: AdditionalServerRepository,
) : RunningServerPorts {

    /** A server counts as running while ASM tracks its process, including while it's stopping. */
    override fun runningServerPorts(): List<PortUsage> {
        val runningIds = instanceInfoRepository.all.filter { it.process() != null }.map { it.id() }
        return serverRepository.findAllById(runningIds)
            .map { PortUsage(ServerKind.ADDITIONAL, it.id, it.name, it.usedPorts().toSet()) }
    }
}
