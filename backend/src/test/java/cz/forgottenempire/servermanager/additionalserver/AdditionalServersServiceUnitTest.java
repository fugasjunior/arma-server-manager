package cz.forgottenempire.servermanager.additionalserver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cz.forgottenempire.servermanager.common.DirectoryProperties;
import cz.forgottenempire.servermanager.common.PortConflictChecker;
import cz.forgottenempire.servermanager.common.ServerKind;
import cz.forgottenempire.servermanager.common.ProcessFactory;
import cz.forgottenempire.servermanager.common.ProcessStopper;
import cz.forgottenempire.servermanager.common.ServerStatus;
import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException;
import cz.forgottenempire.servermanager.common.exceptions.NotFoundException;
import cz.forgottenempire.servermanager.serverinstance.LogRotationProperties;
import cz.forgottenempire.servermanager.serverinstance.exceptions.PortAlreadyTakenException;
import cz.forgottenempire.servermanager.support.fakes.SynchronousServerLifecycleExecutor;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AdditionalServersServiceUnitTest {

    private static final String LOG_DIRECTORY =
            Path.of(System.getProperty("java.io.tmpdir"), "arma-server-manager-test", "unit-logs").toString();

    private final AdditionalServerRepository serverRepository;
    private final AdditionalServerInstanceInfoRepository instanceInfoRepository;
    private final ProcessFactory processFactory;
    private final ProcessStopper processStopper;
    private final AdditionalServerLaunchSettingsValidator launchSettingsValidator;
    private final StatusScripts statusScripts;
    private final PortConflictChecker portConflictChecker;
    private final AdditionalServersService serversService;

    public AdditionalServersServiceUnitTest() {
        serverRepository = mock(AdditionalServerRepository.class);
        instanceInfoRepository = mock(AdditionalServerInstanceInfoRepository.class);
        processFactory = mock(ProcessFactory.class);
        processStopper = mock(ProcessStopper.class);
        launchSettingsValidator = mock(AdditionalServerLaunchSettingsValidator.class);
        statusScripts = mock(StatusScripts.class);
        portConflictChecker = mock(PortConflictChecker.class);

        LogRotationProperties props = new LogRotationProperties();
        props.setMaxFiles(5);
        serversService = new AdditionalServersService(serverRepository, instanceInfoRepository, processFactory,
                processStopper, new SynchronousServerLifecycleExecutor(), launchSettingsValidator, statusScripts,
                portConflictChecker,
                new DirectoryProperties("", "", LOG_DIRECTORY), props);
    }

    private static AdditionalServer createServer(Long id, String name) {
        AdditionalServer server = new AdditionalServer();
        server.setId(id);
        server.setName(name);
        server.setExecutable("/bin/sh");
        server.setWorkingDirectory("/tmp");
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
        when(processFactory.startProcessWithRedirectedOutput(any(), any(), any(), any())).thenReturn(newProcess);

        serversService.startServer(1L);

        verify(serverRepository).findById(1L);
        verify(processFactory).startProcessWithRedirectedOutput(any(), any(), any(), any());
        verify(instanceInfoRepository).storeServerInstanceInfo(any(), any());
    }

    @Test
    void whenStartQueriedServer_thenItIsStartingUntilItAnswers() throws IOException {
        AdditionalServer server = createServer(1L, "Test server");
        server.setQueryType(AdditionalServerQueryType.A2S);
        server.setQueryPort(27016);
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server));
        when(instanceInfoRepository.getServerInstanceInfo(1L))
                .thenReturn(new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, null, null));
        when(processFactory.startProcessWithRedirectedOutput(any(), any(), any(), any()))
                .thenReturn(mock(Process.class));

        serversService.startServer(1L);

        verify(portConflictChecker).requirePortsFree(ServerKind.ADDITIONAL, 1L, "Test server", List.of(27016));
        verify(instanceInfoRepository).storeServerInstanceInfo(eq(1L),
                argThat(info -> info.status() == ServerStatus.STARTING && info.alive()));
    }

    @Test
    void whenCreateQueriedServerWithoutQueryPort_thenServerIsNotSaved() {
        AdditionalServer server = createServer(null, "Server");
        server.setQueryType(AdditionalServerQueryType.A2S);

        assertThatThrownBy(() -> serversService.createServer(server))
                .isInstanceOf(CustomUserErrorException.class)
                .hasMessage("Query port is required when the server is queried");

        verify(serverRepository, never()).save(any());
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
        when(processFactory.startProcessWithRedirectedOutput(any(), any(), any(), any())).thenThrow(new IOException());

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

    @Test
    void whenStartServer_thenArgumentsAndWorkingDirectoryArePassed() throws IOException {
        AdditionalServer server = createServer(1L, "Test server");
        server.setArguments(List.of("-port", "2456"));
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server));
        when(instanceInfoRepository.getServerInstanceInfo(1L))
                .thenReturn(new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, null, null));
        when(processFactory.startProcessWithRedirectedOutput(any(), any(), any(), any()))
                .thenReturn(mock(Process.class));

        serversService.startServer(1L);

        verify(processFactory).startProcessWithRedirectedOutput(eq(new File("/bin/sh")),
                eq(List.of("-port", "2456")), eq(new File("/tmp")), any());
    }

    @Test
    void whenCreateServer_thenLaunchSettingsAreValidatedAndServerSaved() {
        AdditionalServer server = createServer(null, "New server");
        when(serverRepository.save(server)).thenReturn(server);

        AdditionalServer created = serversService.createServer(server);

        verify(launchSettingsValidator).validate("/bin/sh", "/tmp");
        assertThat(created).isSameAs(server);
    }

    @Test
    void whenCreateServerWithInvalidLaunchSettings_thenServerIsNotSaved() {
        AdditionalServer server = createServer(null, "New server");
        doThrow(new CustomUserErrorException("invalid")).when(launchSettingsValidator).validate(any(), any());

        assertThatThrownBy(() -> serversService.createServer(server)).isInstanceOf(CustomUserErrorException.class);

        verify(serverRepository, never()).save(any());
    }

    @Test
    void whenUpdateServerWithoutLaunchSettingChanges_thenLaunchSettingsAreNotValidated() {
        AdditionalServer existing = createServer(1L, "Old name");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(serverRepository.save(existing)).thenReturn(existing);
        AdditionalServer changes = createServer(null, "New name");
        changes.setImageUrl("https://example.com/new.png");

        AdditionalServer updated = serversService.updateServer(1L, changes);

        verifyNoInteractions(launchSettingsValidator);
        assertThat(updated.getName()).isEqualTo("New name");
        assertThat(updated.getImageUrl()).isEqualTo("https://example.com/new.png");
    }

    @Test
    void whenUpdateServerArguments_thenLaunchSettingsAreValidatedAndApplied() {
        AdditionalServer existing = createServer(1L, "Server");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(serverRepository.save(existing)).thenReturn(existing);
        AdditionalServer changes = createServer(null, "Server");
        changes.setArguments(List.of("nogui"));

        AdditionalServer updated = serversService.updateServer(1L, changes);

        verify(launchSettingsValidator).validate("/bin/sh", "/tmp");
        assertThat(updated.getArguments()).containsExactly("nogui");
    }

    @Test
    void whenUpdateServerWithRejectedLaunchSettings_thenServerIsNotSaved() {
        AdditionalServer existing = createServer(1L, "Server");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(existing));
        AdditionalServer changes = createServer(null, "Server");
        changes.setExecutable("/usr/bin/python3");
        doThrow(new CustomUserErrorException("invalid")).when(launchSettingsValidator).validate(any(), any());

        assertThatThrownBy(() -> serversService.updateServer(1L, changes))
                .isInstanceOf(CustomUserErrorException.class);

        verify(serverRepository, never()).save(any());
        assertThat(existing.getExecutable()).isEqualTo("/bin/sh");
    }

    @Test
    void whenDeleteServerWithTrackedProcess_thenConflictIsThrown() {
        when(serverRepository.findById(1L)).thenReturn(Optional.of(createServer(1L, "Server")));
        when(instanceInfoRepository.getServerInstanceInfo(1L)).thenReturn(new AdditionalServerInstanceInfo(
                1L, true, ServerStatus.RUNNING, LocalDateTime.now(), mock(Process.class)));

        assertThatThrownBy(() -> serversService.deleteServer(1L))
                .isInstanceOf(CustomUserErrorException.class)
                .extracting("httpStatus").isEqualTo(HttpStatus.CONFLICT);
        verify(serverRepository, never()).delete(any());
    }

    @Test
    void whenDeleteStoppedServer_thenServerAndInstanceInfoAreRemoved() {
        AdditionalServer server = createServer(1L, "Server");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server));
        when(instanceInfoRepository.getServerInstanceInfo(1L))
                .thenReturn(new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, null, null));

        serversService.deleteServer(1L);

        verify(serverRepository).delete(server);
        verify(instanceInfoRepository).remove(1L);
    }

    @Test
    void whenGetLogOfNonExistentServer_thenNotFoundExceptionIsThrown() {
        when(serverRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> serversService.getLog(1L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void whenStartServerWithConflictingPort_thenProcessIsNotStarted() {
        AdditionalServer server = createServer(1L, "Garry's Mod");
        server.setPorts(List.of(27015));
        when(serverRepository.findById(1L)).thenReturn(Optional.of(server));
        when(instanceInfoRepository.getServerInstanceInfo(1L))
                .thenReturn(new AdditionalServerInstanceInfo(1L, false, ServerStatus.OFF, null, null));
        doThrow(new PortAlreadyTakenException("conflict")).when(portConflictChecker)
                .requirePortsFree(ServerKind.ADDITIONAL, 1L, "Garry's Mod", List.of(27015));

        assertThatThrownBy(() -> serversService.startServer(1L)).isInstanceOf(PortAlreadyTakenException.class);

        verifyNoInteractions(processFactory);
    }

    @Test
    void whenCreateServerWithDuplicatePort_thenServerIsNotSaved() {
        AdditionalServer server = createServer(null, "Server");
        server.setPorts(List.of(27015, 27016, 27015));

        assertThatThrownBy(() -> serversService.createServer(server))
                .isInstanceOf(CustomUserErrorException.class)
                .hasMessage("Port 27015 is listed more than once");

        verify(serverRepository, never()).save(any());
    }

    @Test
    void whenUpdateServerPorts_thenPortsAreAppliedWithoutLaunchSettingsCheck() {
        AdditionalServer existing = createServer(1L, "Server");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(serverRepository.save(existing)).thenReturn(existing);
        AdditionalServer changes = createServer(null, "Server");
        changes.setPorts(List.of(25565));

        AdditionalServer updated = serversService.updateServer(1L, changes);

        verifyNoInteractions(launchSettingsValidator);
        assertThat(updated.getPorts()).containsExactly(25565);
    }

    @Test
    void whenCreateServerQueriedByScriptWithoutScript_thenServerIsNotSaved() {
        AdditionalServer server = scriptQueriedServer(null, null);

        assertThatThrownBy(() -> serversService.createServer(server))
                .isInstanceOf(CustomUserErrorException.class)
                .hasMessage("Status script is required when the server is queried by a script");

        verify(serverRepository, never()).save(any());
    }

    @Test
    void whenCreateServerWithUnusableScript_thenServerIsNotSaved() {
        AdditionalServer server = scriptQueriedServer(null, "missing.sh");
        when(statusScripts.resolve("missing.sh")).thenThrow(new CustomUserErrorException("not a script"));

        assertThatThrownBy(() -> serversService.createServer(server)).isInstanceOf(CustomUserErrorException.class);

        verify(serverRepository, never()).save(any());
    }

    @Test
    void whenCreateServerWithScript_thenScriptIsCheckedAndKept() {
        AdditionalServer server = scriptQueriedServer(null, "minecraft-java.sh");
        when(serverRepository.save(server)).thenReturn(server);

        AdditionalServer created = serversService.createServer(server);

        verify(statusScripts).resolve("minecraft-java.sh");
        assertThat(created.getQueryScript()).isEqualTo("minecraft-java.sh");
    }

    @Test
    void whenCreateServerWithOtherQueryType_thenScriptIsCleared() {
        AdditionalServer server = scriptQueriedServer(null, "minecraft-java.sh");
        server.setQueryType(AdditionalServerQueryType.A2S);
        when(serverRepository.save(server)).thenReturn(server);

        AdditionalServer created = serversService.createServer(server);

        verifyNoInteractions(statusScripts);
        assertThat(created.getQueryScript()).isNull();
    }

    @Test
    void whenUpdateServerKeepingItsScript_thenScriptIsNotCheckedAgain() {
        AdditionalServer existing = scriptQueriedServer(1L, "deleted-meanwhile.sh");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(serverRepository.save(existing)).thenReturn(existing);
        AdditionalServer changes = scriptQueriedServer(null, "deleted-meanwhile.sh");
        changes.setName("New name");

        AdditionalServer updated = serversService.updateServer(1L, changes);

        verifyNoInteractions(statusScripts);
        assertThat(updated.getName()).isEqualTo("New name");
    }

    @Test
    void whenUpdateServerScript_thenNewScriptIsCheckedAndApplied() {
        AdditionalServer existing = scriptQueriedServer(1L, "minecraft-java.sh");
        when(serverRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(serverRepository.save(existing)).thenReturn(existing);
        AdditionalServer changes = scriptQueriedServer(null, "quake3.sh");

        AdditionalServer updated = serversService.updateServer(1L, changes);

        verify(statusScripts).resolve("quake3.sh");
        assertThat(updated.getQueryScript()).isEqualTo("quake3.sh");
    }

    private static AdditionalServer scriptQueriedServer(Long id, String script) {
        AdditionalServer server = createServer(id, "Minecraft");
        server.setQueryType(AdditionalServerQueryType.SCRIPT);
        server.setQueryPort(25565);
        server.setQueryScript(script);
        return server;
    }
}
