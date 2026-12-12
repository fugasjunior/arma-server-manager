package cz.forgottenempire.servermanager.additionalserver

import com.ibasco.agql.protocols.valve.source.query.info.SourceServer
import cz.forgottenempire.servermanager.common.ServerStatus
import cz.forgottenempire.servermanager.common.SourceQuery
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.anyIterable
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeoutException

@ExtendWith(MockitoExtension::class)
class AdditionalServerStatusQueryJobTest {

    @Mock(stubOnly = true)
    private lateinit var serverRepository: AdditionalServerRepository

    @Mock
    private lateinit var sourceQuery: SourceQuery

    private val instanceInfoRepository = AdditionalServerInstanceInfoRepository()
    private val process: Process = mock(Process::class.java)
    private val startedAt = LocalDateTime.now()
    private lateinit var job: AdditionalServerStatusQueryJob

    @BeforeEach
    fun setUp() {
        job = AdditionalServerStatusQueryJob(instanceInfoRepository, serverRepository, sourceQuery)
    }

    @Test
    fun `starting server that answers becomes running with player counts`() {
        givenServer(AdditionalServerQueryType.A2S, queryPort = 27016)
        givenInstance(ServerStatus.STARTING)
        val answer = sourceServer(players = 12, maxPlayers = 32)
        `when`(sourceQuery.queryInfo(27016, QUERY_TIMEOUT)).thenReturn(answer)

        job.queryServers()

        assertThat(instanceInfoRepository.getServerInstanceInfo(ID))
            .isEqualTo(AdditionalServerInstanceInfo(ID, true, ServerStatus.RUNNING, startedAt, process, 12, 32))
    }

    @Test
    fun `failed query keeps status and last known player counts`() {
        givenServer(AdditionalServerQueryType.A2S, queryPort = 27016)
        val running = AdditionalServerInstanceInfo(ID, true, ServerStatus.RUNNING, startedAt, process, 3, 32)
        instanceInfoRepository.storeServerInstanceInfo(ID, running)
        `when`(sourceQuery.queryInfo(27016, QUERY_TIMEOUT)).thenThrow(ExecutionException(TimeoutException()))

        job.queryServers()

        assertThat(instanceInfoRepository.getServerInstanceInfo(ID)).isEqualTo(running)
    }

    @Test
    fun `server stopped during the query is not reported as running`() {
        givenServer(AdditionalServerQueryType.A2S, queryPort = 27016)
        givenInstance(ServerStatus.STARTING)
        val stopping = AdditionalServerInstanceInfo(ID, false, ServerStatus.STOPPING, startedAt, process)
        val answer = sourceServer(players = 0, maxPlayers = 32)
        `when`(sourceQuery.queryInfo(27016, QUERY_TIMEOUT)).thenAnswer {
            instanceInfoRepository.storeServerInstanceInfo(ID, stopping)
            answer
        }

        job.queryServers()

        assertThat(instanceInfoRepository.getServerInstanceInfo(ID)).isEqualTo(stopping)
    }

    @Test
    fun `server without query type is not queried`() {
        givenServer(AdditionalServerQueryType.NONE, queryPort = null)
        givenInstance(ServerStatus.RUNNING)

        job.queryServers()

        verifyNoInteractions(sourceQuery)
    }

    @Test
    fun `servers that are not starting or running are not queried`() {
        givenInstance(ServerStatus.ERROR)
        instanceInfoRepository.storeServerInstanceInfo(
            2,
            AdditionalServerInstanceInfo(2, false, ServerStatus.OFF, null, null),
        )

        job.queryServers()

        verifyNoInteractions(sourceQuery)
    }

    private fun givenServer(queryType: AdditionalServerQueryType, queryPort: Int?) {
        val server = AdditionalServer().apply {
            id = ID
            name = "Garry's Mod"
            this.queryType = queryType
            this.queryPort = queryPort
        }
        `when`(serverRepository.findAllById(anyIterable())).thenReturn(listOf(server))
    }

    private fun givenInstance(status: ServerStatus) {
        instanceInfoRepository.storeServerInstanceInfo(
            ID,
            AdditionalServerInstanceInfo(ID, true, status, startedAt, process),
        )
    }

    private fun sourceServer(players: Int, maxPlayers: Int): SourceServer = mock(SourceServer::class.java).also {
        `when`(it.numOfPlayers).thenReturn(players)
        `when`(it.maxPlayers).thenReturn(maxPlayers)
    }

    companion object {
        private const val ID = 1L
        private val QUERY_TIMEOUT = Duration.ofSeconds(5)
    }
}
