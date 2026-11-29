package cz.forgottenempire.servermanager.serverinstance.process

import cz.forgottenempire.servermanager.common.ServerLifecycleExecutor
import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import cz.forgottenempire.servermanager.serverinstance.AutomaticRestartScheduler
import cz.forgottenempire.servermanager.serverinstance.ServerRepository
import cz.forgottenempire.servermanager.serverinstance.entities.Server
import org.assertj.core.api.Assertions.assertThat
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

    @Mock
    private lateinit var process: Process

    private val deferredTasks = mutableListOf<Runnable>()

    private lateinit var service: ServerProcessService

    @BeforeEach
    fun setUp() {
        val deferringExecutor = object : ServerLifecycleExecutor() {
            override fun execute(task: Runnable) {
                deferredTasks += task
            }
        }
        service = ServerProcessService(
            serverRepository, processRepository, processFactory, restartScheduler, deferringExecutor
        )
    }

    @Test
    fun `shutDownServer marks server stopping and completes stop in background`() {
        `when`(processRepository.get(SERVER_ID)).thenReturn(Optional.of(serverProcess))
        `when`(serverProcess.beginStop()).thenReturn(process)

        service.shutDownServer(SERVER_ID)

        verify(serverProcess).beginStop()
        verify(serverProcess, never()).completeStop(process)
        verify(restartScheduler).cancel(SERVER_ID)

        deferredTasks.single().run()

        verify(serverProcess).completeStop(process)
    }

    @Test
    fun `restartServer marks server stopping and restarts in background`() {
        givenServerProcess()
        `when`(serverProcess.beginStop()).thenReturn(process)

        service.restartServer(SERVER_ID)

        verify(serverProcess, never()).completeRestart(process, server)

        deferredTasks.single().run()

        verify(serverProcess).completeRestart(process, server)
    }

    @Test
    fun `shutDownServer while stopping is rejected with conflict`() {
        `when`(processRepository.get(SERVER_ID)).thenReturn(Optional.of(serverProcess))
        `when`(serverProcess.isStopping).thenReturn(true)

        assertThatThrownBy { service.shutDownServer(SERVER_ID) }
            .isInstanceOf(CustomUserErrorException::class.java)
        verify(serverProcess, never()).beginStop()
    }

    @Test
    fun `scheduled restart that fails does not throw, so the schedule keeps running`() {
        givenServerProcess()
        `when`(server.isRestartAutomatically).thenReturn(true)
        `when`(server.automaticRestartTime).thenReturn(LocalTime.NOON)
        `when`(serverProcess.beginStop()).thenReturn(process)
        service.restartServer(SERVER_ID)
        val scheduledRestart = ArgumentCaptor.forClass(Runnable::class.java)
        verify(restartScheduler).schedule(eq(SERVER_ID), eq(LocalTime.NOON), scheduledRestart.capture())
        `when`(serverProcess.isStopping).thenReturn(true)

        assertThatCode { scheduledRestart.value.run() }.doesNotThrowAnyException()
    }

    @Test
    fun `startServer while stopping is rejected with conflict`() {
        givenServerProcess()
        `when`(serverProcess.isStopping).thenReturn(true)

        assertThatThrownBy { service.startServer(SERVER_ID) }
            .isInstanceOf(CustomUserErrorException::class.java)
            .extracting("httpStatus").isEqualTo(HttpStatus.CONFLICT)
        verify(serverProcess, never()).start(server)
    }

    @Test
    fun `restartServer while stopping is rejected with conflict`() {
        givenServerProcess()
        `when`(serverProcess.isStopping).thenReturn(true)

        assertThatThrownBy { service.restartServer(SERVER_ID) }
            .isInstanceOf(CustomUserErrorException::class.java)
        assertThat(deferredTasks).isEmpty()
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
