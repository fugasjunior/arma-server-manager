package cz.forgottenempire.servermanager.serverinstance

import cz.forgottenempire.servermanager.common.ServerStatus
import cz.forgottenempire.servermanager.common.SourceQuery
import cz.forgottenempire.servermanager.serverinstance.entities.Server
import cz.forgottenempire.servermanager.serverinstance.process.ServerProcess
import cz.forgottenempire.servermanager.serverinstance.process.ServerProcessRepository
import cz.forgottenempire.servermanager.serverinstance.process.ServerProcessService
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.LocalDateTime
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class CheckServerInstancesStatusCronJobTest {

    @Mock
    private lateinit var processRepository: ServerProcessRepository

    @Mock
    private lateinit var serverService: ServerInstanceService

    @Mock
    private lateinit var serverProcessService: ServerProcessService

    @Mock
    private lateinit var serverProcess: ServerProcess

    @Mock
    private lateinit var server: Server

    @Mock
    private lateinit var sourceQuery: SourceQuery

    @InjectMocks
    private lateinit var cronJob: CheckServerInstancesStatusCronJob

    @Test
    fun `server that starts stopping during the check is not reported as running`() {
        val running = ServerInstanceInfo.builder().status(ServerStatus.RUNNING).startedAt(LocalDateTime.now()).build()
        val stopping = ServerInstanceInfo.builder().status(ServerStatus.STOPPING).build()
        `when`(processRepository.all).thenReturn(listOf(serverProcess))
        // First two reads are the "is started" filter; the stop begins right after it
        `when`(serverProcess.instanceInfo).thenReturn(running, running, stopping)
        `when`(serverProcess.isAlive).thenReturn(true)
        `when`(serverProcess.serverId).thenReturn(SERVER_ID)
        `when`(serverService.getServer(SERVER_ID)).thenReturn(Optional.of(server))

        cronJob.checkServers()

        assertThat(stopping.status).isEqualTo(ServerStatus.STOPPING)
        verify(server, never()).queryPort
    }

    companion object {
        private const val SERVER_ID = 1L
    }
}
