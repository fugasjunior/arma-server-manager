package cz.forgottenempire.servermanager.additionalserver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cz.forgottenempire.servermanager.common.DirectoryProperties;
import cz.forgottenempire.servermanager.common.ProcessFactory;
import cz.forgottenempire.servermanager.common.ProcessStopper;
import cz.forgottenempire.servermanager.common.ServerStatus;
import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException;
import cz.forgottenempire.servermanager.common.exceptions.NotFoundException;
import cz.forgottenempire.servermanager.serverinstance.LogRotationProperties;
import cz.forgottenempire.servermanager.support.fakes.SynchronousServerLifecycleExecutor;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AdditionalServersServiceUnitTest {

    private final AdditionalServerRepository serverRepository;
    private final AdditionalServerInstanceInfoRepository instanceInfoRepository;
    private final ProcessFactory processFactory;
    private final ProcessStopper processStopper;
    private final AdditionalServersService serversService;

    public AdditionalServersServiceUnitTest() {
        serverRepository = mock(AdditionalServerRepository.class);
        instanceInfoRepository = mock(AdditionalServerInstanceInfoRepository.class);
        processFactory = mock(ProcessFactory.class);
        processStopper = mock(ProcessStopper.class);

        LogRotationProperties props = new LogRotationProperties();
        props.setMaxFiles(5);
        serversService = new AdditionalServersService(serverRepository, instanceInfoRepository, processFactory,
                processStopper, new SynchronousServerLifecycleExecutor(), new DirectoryProperties("", "", ""), props);
    }

    private static AdditionalServer createServer(Long id, String name) {
        AdditionalServer server = new AdditionalServer();
        server.setId(id);
        server.setName(name);
        server.setCommand("/bin/sh");
        return server;
    }

    @Test
    void whenGetServer_thenReturnServer() {
        AdditionalServer server = createServer(1L, "Test Server");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server));

        Optional<AdditionalServer> actualServer = serversService.getServer(1L);

        assertThat(actualServer).isPresent();
        assertThat(actualServer.get()).isEqualTo(server);
    }

    @Test
    void whenGetNonExistentServer_thenReturnEmptyOptional() {
        when(serverRepository.findById(1L)).thenReturn(Optional.empty());

        Optional<AdditionalServer> actualServer = serversService.getServer(1L);

        assertThat(actualServer).isNotPresent();
    }

    @Test
    void whenGetServersAndServersExist_thenListOfServersReturned() {
        AdditionalServer server1 = createServer(1L, "Test Server 1");
        AdditionalServer server2 = createServer(2L, "Test Server 2");
        when(serverRepository.findAll()).thenReturn(List.of(server1, server2));

        List<AdditionalServer> allServers = serversService.getAllServers();

        assertThat(allServers).hasSize(2);
        assertThat(allServers).containsAll(List.of(server1, server2));
    }

    @Test
    void whenServerGetInstanceInfo_theServerInstanceInfoReturned() {
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, LocalDateTime.now(), null);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(instanceInfo);

        AdditionalServerInstanceInfo actualInstanceInfo = serversService.getServerInstanceInfo(1L);

        assertThat(actualInstanceInfo).isEqualTo(instanceInfo);
    }

    @Test
    void whenStartServerAndServerNotRunning_thenProcessFactoryCalledAndInstanceInfoStored() throws IOException {
        AdditionalServer server = createServer(1L, "Test server");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server));
        Process originalProcess = mock(Process.class);
        when(originalProcess.isAlive()).thenReturn(false);
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, LocalDateTime.now(), originalProcess);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(instanceInfo);
        Process newProcess = mock(Process.class);
        when(newProcess.pid()).thenReturn(1234L);
        when(processFactory.startProcessWithRedirectedOutput(any(), any(), any())).thenReturn(newProcess);

        serversService.startServer(1L);

        verify(serverRepository).findById(1L);
        verify(processFactory).startProcessWithRedirectedOutput(any(), any(), any());
        verify(instanceInfoRepository).storeServerInstanceInfo(any(), any());
    }

    @Test
    void whenStartServerAndServerAlreadyRunning_thenNoServiceIsCalled() {
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, LocalDateTime.now(), null);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(instanceInfo);

        serversService.startServer(1L);

        verifyNoInteractions(serverRepository);
        verifyNoInteractions(processFactory);
        verify(instanceInfoRepository, times(0)).storeServerInstanceInfo(any(), any());
    }

    @Test
    void whenStartServerAndServerFailedToStart_thenResponseStatusExceptionIsThrown() throws IOException {
        AdditionalServer server = createServer(1L, "Test server");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server));
        Process originalProcess = mock(Process.class);
        when(originalProcess.isAlive()).thenReturn(false);
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, LocalDateTime.now(), originalProcess);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(instanceInfo);
        when(processFactory.startProcessWithRedirectedOutput(any(), any(), any())).thenThrow(new IOException());

        assertThatThrownBy(() -> serversService.startServer(1L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Failed to start server 'Test server'");
    }

    @Test
    void whenStartServerAndServerDoesNotExist_thenNotFoundExceptionIsThrown() {
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, LocalDateTime.now(), null);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(instanceInfo);
        when(serverRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> serversService.startServer(1L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Additional server with ID 1 not found");
    }

    @Test
    void whenStopServerAndServerIsRunning_thenProcessIsStoppedAndServerIsOff() {
        Process process = mock(Process.class);
        AdditionalServerInstanceInfo running =
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, LocalDateTime.now(), process);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(running);
        when(instanceInfoRepository.replaceServerInstanceInfo(any(), any(), any())).thenReturn(true);

        serversService.stopServer(1L);

        InOrder inOrder = inOrder(instanceInfoRepository, processStopper);
        inOrder.verify(instanceInfoRepository).replaceServerInstanceInfo(eq(1L), eq(running),
                argThat(info -> info.status() == ServerStatus.STOPPING && info.process() == process));
        inOrder.verify(processStopper).stop(process);
        inOrder.verify(instanceInfoRepository).replaceServerInstanceInfo(eq(1L),
                argThat(info -> info.status() == ServerStatus.STOPPING),
                eq(new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, null, null)));
    }

    @Test
    void whenStoppingFailsAndProcessStillAlive_thenServerIsErroredAndStillTracked() {
        Process process = mock(Process.class);
        when(process.isAlive()).thenReturn(true);
        LocalDateTime startedAt = LocalDateTime.now();
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, startedAt, process));
        when(instanceInfoRepository.replaceServerInstanceInfo(any(), any(), any())).thenReturn(true);
        doThrow(new IllegalStateException("stop failed")).when(processStopper).stop(process);

        assertThatThrownBy(() -> serversService.stopServer(1L)).isInstanceOf(IllegalStateException.class);

        verify(instanceInfoRepository).replaceServerInstanceInfo(eq(1L),
                argThat(info -> info.status() == ServerStatus.STOPPING),
                eq(new AdditionalServerInstanceInfo(1L, true, ServerStatus.ERROR, startedAt, process)));
    }

    @Test
    void whenStopServerAndStateChangedConcurrently_thenProcessIsNotStopped() {
        Process process = mock(Process.class);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, LocalDateTime.now(), process));
        when(instanceInfoRepository.replaceServerInstanceInfo(any(), any(), any())).thenReturn(false);

        serversService.stopServer(1L);

        verifyNoInteractions(processStopper);
    }

    @Test
    void whenStopServerAndServerIsAlreadyStopping_thenNothingHappens() {
        Process process = mock(Process.class);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(
                new AdditionalServerInstanceInfo(1L, false, ServerStatus.STOPPING, LocalDateTime.now(), process));

        serversService.stopServer(1L);

        verifyNoInteractions(processStopper);
        verify(instanceInfoRepository, times(0)).storeServerInstanceInfo(any(), any());
    }

    @Test
    void whenStartServerAndServerIsStopping_thenConflictIsThrown() {
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(
                new AdditionalServerInstanceInfo(1L, false, ServerStatus.STOPPING, LocalDateTime.now(), mock(Process.class)));

        assertThatThrownBy(() -> serversService.startServer(1L))
                .isInstanceOf(CustomUserErrorException.class)
                .extracting("httpStatus").isEqualTo(HttpStatus.CONFLICT);
        verifyNoInteractions(processFactory);
    }

    @Test
    void whenStopServerAndServerIsNotRunning_thenNoOtherActionHappens() {
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, LocalDateTime.now(), null);
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(instanceInfo);

        serversService.stopServer(1L);

        verify(instanceInfoRepository, times(0)).storeServerInstanceInfo(any(), any());
    }
}
