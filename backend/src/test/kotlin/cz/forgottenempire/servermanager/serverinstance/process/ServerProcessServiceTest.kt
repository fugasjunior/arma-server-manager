package cz.forgottenempire.servermanager.serverinstance.process

import cz.forgottenempire.servermanager.common.PortConflictChecker
import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import cz.forgottenempire.servermanager.serverinstance.AutomaticRestartScheduler
import cz.forgottenempire.servermanager.serverinstance.ServerRepository
import cz.forgottenempire.servermanager.serverinstance.entities.Server
import cz.forgottenempire.servermanager.support.fakes.SynchronousServerLifecycleExecutor
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.http.HttpStatus
import java.time.LocalTime
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class ServerProcessServiceTest {

    @Mock
    private lateinit var serverRepository: ServerRepository

    @Mock
    private lateinit var processRepository: ServerProcessRepository

    @Mock
    private lateinit var processFactory: ServerProcessFactory

    @Mock
    private lateinit var restartScheduler: AutomaticRestartScheduler

    @Mock
    private lateinit var serverProcess: ServerProcess

    @Mock
    private lateinit var server: Server

    private lateinit var service: ServerProcessService

    @BeforeEach
    fun setUp() {
        service = ServerProcessService(
            serverRepository,
            processRepository,
            processFactory,
            restartScheduler,
            SynchronousServerLifecycleExecutor(),
            PortConflictChecker(emptyList()),
        )
    }

    @Test
    fun `shutDownServer stops server in background and cancels automatic restart`() {
        `when`(processRepository.get(SERVER_ID)).thenReturn(Optional.of(serverProcess))

        service.shutDownServer(SERVER_ID)

        verify(serverProcess).stopInBackground()
        verify(restartScheduler).cancel(SERVER_ID)
    }

    @Test
    fun `restartServer restarts server in background`() {
        givenServerProcess()

        service.restartServer(SERVER_ID)

        verify(serverProcess).restartInBackground(server)
    }

    @Test
    fun `scheduled restart that fails does not throw, so the schedule keeps running`() {
        givenServerProcess()
        `when`(server.isRestartAutomatically).thenReturn(true)
        `when`(server.automaticRestartTime).thenReturn(LocalTime.NOON)
        service.restartServer(SERVER_ID)
        val scheduledRestart = ArgumentCaptor.forClass(Runnable::class.java)
        verify(restartScheduler).schedule(eq(SERVER_ID), eq(LocalTime.NOON), scheduledRestart.capture())
        `when`(serverProcess.isStopping).thenReturn(true)

        assertThatCode { scheduledRestart.value.run() }.doesNotThrowAnyException()
    }

    @Test
    fun `start, stop and restart are rejected with conflict while stopping`() {
        givenServerProcess()
        `when`(serverProcess.isStopping).thenReturn(true)

        listOf(
            { service.startServer(SERVER_ID) },
            { service.shutDownServer(SERVER_ID) },
            { service.restartServer(SERVER_ID) },
        ).forEach { operation ->
            assertThatThrownBy { operation() }
                .isInstanceOf(CustomUserErrorException::class.java)
                .extracting("httpStatus").isEqualTo(HttpStatus.CONFLICT)
        }
        verify(serverProcess, never()).start(server)
        verify(serverProcess, never()).stopInBackground()
        verify(serverProcess, never()).restartInBackground(server)
    }

    private fun givenServerProcess() {
        `when`(server.id).thenReturn(SERVER_ID)
        `when`(serverRepository.findById(SERVER_ID)).thenReturn(Optional.of(server))
        `when`(processRepository.get(SERVER_ID)).thenReturn(Optional.of(serverProcess))
    }

    companion object {
        private const val SERVER_ID = 1L
    }
}
