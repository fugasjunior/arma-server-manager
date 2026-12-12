package cz.forgottenempire.servermanager.additionalserver

import com.ibasco.agql.protocols.valve.source.query.info.SourceServer
import cz.forgottenempire.servermanager.common.ServerStatus
import cz.forgottenempire.servermanager.common.SourceQuery
import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.anyIterable
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.nio.file.Path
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

    @Mock(stubOnly = true)
    private lateinit var statusScripts: StatusScripts

    @Mock
    private lateinit var statusScriptRunner: StatusScriptRunner

    private val instanceInfoRepository = AdditionalServerInstanceInfoRepository()
    private val process: Process = mock(Process::class.java)
    private val startedAt = LocalDateTime.now()
    private lateinit var job: AdditionalServerStatusQueryJob

    @BeforeEach
    fun setUp() {
        job = AdditionalServerStatusQueryJob(
            instanceInfoRepository,
            serverRepository,
            sourceQuery,
            statusScripts,
            statusScriptRunner,
        )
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
    fun `starting server answering its status script becomes running with player counts`() {
        givenServer(AdditionalServerQueryType.SCRIPT, queryPort = 25565, queryScript = SCRIPT)
        givenInstance(ServerStatus.STARTING)
        `when`(statusScripts.resolve(SCRIPT)).thenReturn(SCRIPT_PATH)
        `when`(statusScriptRunner.query(SCRIPT_PATH, 25565, QUERY_TIMEOUT)).thenReturn(StatusQueryResult(4, 20))

        job.queryServers()

        assertThat(instanceInfoRepository.getServerInstanceInfo(ID))
            .isEqualTo(AdditionalServerInstanceInfo(ID, true, ServerStatus.RUNNING, startedAt, process, 4, 20))
        verifyNoInteractions(sourceQuery)
    }

    @Test
    fun `status script without player counts still marks the server running`() {
        givenServer(AdditionalServerQueryType.SCRIPT, queryPort = 25565, queryScript = SCRIPT)
        givenInstance(ServerStatus.STARTING)
        `when`(statusScripts.resolve(SCRIPT)).thenReturn(SCRIPT_PATH)
        `when`(statusScriptRunner.query(SCRIPT_PATH, 25565, QUERY_TIMEOUT)).thenReturn(StatusQueryResult(null, null))

        job.queryServers()

        assertThat(instanceInfoRepository.getServerInstanceInfo(ID))
            .isEqualTo(AdditionalServerInstanceInfo(ID, true, ServerStatus.RUNNING, startedAt, process, null, null))
    }

    @Test
    fun `missing status script keeps the server starting`() {
        givenServer(AdditionalServerQueryType.SCRIPT, queryPort = 25565, queryScript = SCRIPT)
        givenInstance(ServerStatus.STARTING)
        `when`(statusScripts.resolve(SCRIPT)).thenThrow(CustomUserErrorException("gone"))

        job.queryServers()

        assertThat(instanceInfoRepository.getServerInstanceInfo(ID).status()).isEqualTo(ServerStatus.STARTING)
        verifyNoMoreInteractions(statusScriptRunner)
    }

    @Test
    fun `failing status script keeps the status`() {
        givenServer(AdditionalServerQueryType.SCRIPT, queryPort = 25565, queryScript = SCRIPT)
        val running = AdditionalServerInstanceInfo(ID, true, ServerStatus.RUNNING, startedAt, process, 3, 20)
        instanceInfoRepository.storeServerInstanceInfo(ID, running)
        `when`(statusScripts.resolve(SCRIPT)).thenReturn(SCRIPT_PATH)
        `when`(statusScriptRunner.query(SCRIPT_PATH, 25565, QUERY_TIMEOUT))
            .thenThrow(StatusQueryException("the script reported no answer"))

        job.queryServers()

        assertThat(instanceInfoRepository.getServerInstanceInfo(ID)).isEqualTo(running)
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

        verifyNoInteractions(sourceQuery, statusScriptRunner)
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

    private fun givenServer(queryType: AdditionalServerQueryType, queryPort: Int?, queryScript: String? = null) {
        val server = AdditionalServer().apply {
            id = ID
            name = "Garry's Mod"
            this.queryType = queryType
            this.queryPort = queryPort
            this.queryScript = queryScript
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
        private const val SCRIPT = "minecraft-java.sh"
        private val SCRIPT_PATH = Path.of("/scripts/status-queries", SCRIPT)
        private val QUERY_TIMEOUT = Duration.ofSeconds(5)
    }
}
