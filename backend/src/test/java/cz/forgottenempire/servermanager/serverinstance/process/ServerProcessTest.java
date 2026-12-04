package cz.forgottenempire.servermanager.serverinstance.process;

import cz.forgottenempire.servermanager.common.Arma3InstancePaths;
import cz.forgottenempire.servermanager.common.Arma3KeyService;
import cz.forgottenempire.servermanager.common.PathsFactory;
import cz.forgottenempire.servermanager.common.ProcessStopper;
import cz.forgottenempire.servermanager.common.ServerStatus;
import cz.forgottenempire.servermanager.common.ServerType;
import cz.forgottenempire.servermanager.serverinstance.ServerConfig;
import cz.forgottenempire.servermanager.serverinstance.ServerInstanceInfo;
import cz.forgottenempire.servermanager.serverinstance.LogFile;
import cz.forgottenempire.servermanager.serverinstance.ServerLaunchContext;
import cz.forgottenempire.servermanager.serverinstance.entities.Server;
import cz.forgottenempire.servermanager.support.fakes.DeferringServerLifecycleExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.view.freemarker.FreeMarkerConfigurer;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ServerProcessTest {

    private static final long SERVER_ID = 1L;
    public static final int MAX_PLAYERS = 32;

    private ServerProcess serverProcess;
    private Server server;
    private File file;
    private LogFile logFile;
    private File executable;
    private ServerProcessCreator processCreator;
    private Process process;
    private ProcessStopper processStopper;
    private DeferringServerLifecycleExecutor lifecycleExecutor;

    @BeforeEach
    void setUp() throws IOException {
        PathsFactory pathsFactory = mock(PathsFactory.class, withSettings().stubOnly());
        executable = mock(File.class);
        when(pathsFactory.getServerExecutableWithFallback(ServerType.ARMA3)).thenReturn(executable);

        server = mock(Server.class, withSettings().stubOnly());
        when(server.getId()).thenReturn(SERVER_ID);
        when(server.getType()).thenReturn(ServerType.ARMA3);

        file = mock(File.class);
        logFile = mock(LogFile.class);
        when(logFile.getFile()).thenReturn(file);
        when(server.getLog(pathsFactory)).thenReturn(logFile);

        processCreator = mock(ServerProcessCreator.class);
        process = mock(Process.class);
        when(processCreator.startProcessWithRedirectedOutput(any(), any(), any())).thenReturn(process);

        ServerLaunchContext launchContext = new ServerLaunchContext(
                pathsFactory,
                mock(Arma3InstancePaths.class, withSettings().stubOnly()),
                mock(Arma3KeyService.class, withSettings().stubOnly()),
                mock(FreeMarkerConfigurer.class, withSettings().stubOnly()));

        processStopper = mock(ProcessStopper.class);
        lifecycleExecutor = new DeferringServerLifecycleExecutor();
        serverProcess = new ServerProcess(SERVER_ID, processCreator, launchContext, 5, processStopper,
                lifecycleExecutor);
    }

    @Test
    void getServerId_whenCalled_thenReturnsServerId() {
        assertThat(serverProcess.getServerId()).isEqualTo(SERVER_ID);
    }

    @Test
    void start_whenServerIsStarted_thenNewProcessIsCreatedAndReturned() throws IOException {
        List<String> parameters = List.of("-test=parameter");
        when(server.getLaunchParameters(any())).thenReturn(parameters);

        Process actualProcess = serverProcess.start(server);

        assertThat(actualProcess).isEqualTo(process);
        verify(processCreator).startProcessWithRedirectedOutput(executable, parameters, file);
    }

    @Test
    void start_whenServerIsStarted_thenConfigFilesAreGenerated() {
        ServerConfig config1 = mock(ServerConfig.class);
        ServerConfig config2 = mock(ServerConfig.class);
        when(server.getConfigFiles(any())).thenReturn(List.of(config1, config2));

        serverProcess.start(server);

        verify(config1).generateIfNecessary();
        verify(config2).generateIfNecessary();
    }

    @Test
    void start_whenServerIsStarted_thenServerLogIsPrepared() {
        serverProcess.start(server);

        verify(logFile).prepare(5);
    }

    @Test
    void start_whenServerFailsToStart_thenNullIsReturned() throws IOException {
        when(processCreator.startProcessWithRedirectedOutput(any(), any(), any())).thenThrow(IOException.class);

        Process actualProcess = serverProcess.start(server);

        assertThat(serverProcess.getInstanceInfo()).isNotNull();
        assertThat(serverProcess.getInstanceInfo().getStatus()).isEqualTo(ServerStatus.ERROR);
        assertThat(actualProcess).isNull();
    }

    @Test
    void start_whenServerIsAlreadyRunning_thenExistingProcessIsReturned() throws IOException {
        serverProcess.start(server);
        verify(processCreator).startProcessWithRedirectedOutput(any(), any(), any());
        when(process.isAlive()).thenReturn(true);

        Process actualProcess = serverProcess.start(server);

        assertThat(actualProcess).isEqualTo(process);
        verifyNoMoreInteractions(processCreator);
    }

    @Test
    void stopInBackground_whenServerIsRunning_thenStoppingUntilBackgroundStopCompletes() {
        serverProcess.start(server);
        when(process.isAlive()).thenReturn(true);
        stopperEndsProcess();

        serverProcess.stopInBackground();

        assertThat(serverProcess.getInstanceInfo().getStatus()).isEqualTo(ServerStatus.STOPPING);
        verifyNoInteractions(processStopper);

        lifecycleExecutor.runPending();

        verify(processStopper).stop(process);
        assertThat(serverProcess.isStopping()).isFalse();
        assertThat(serverProcess.isAlive()).isFalse();
        assertThat(serverProcess.getInstanceInfo().getStatus()).isEqualTo(ServerStatus.OFF);
    }

    @Test
    void stopInBackground_whenAlreadyStopping_thenProcessIsStoppedOnce() {
        serverProcess.start(server);
        when(process.isAlive()).thenReturn(true);
        stopperEndsProcess();

        serverProcess.stopInBackground();
        serverProcess.stopInBackground();
        lifecycleExecutor.runPending();

        verify(processStopper, times(1)).stop(process);
    }

    @Test
    void stop_whenStoppingFailsAndProcessStillAlive_thenServerIsErroredAndStopCanBeRetried() {
        serverProcess.start(server);
        when(process.isAlive()).thenReturn(true);
        doThrow(new IllegalStateException("stop failed")).when(processStopper).stop(process);

        assertThatThrownBy(() -> serverProcess.stop()).isInstanceOf(IllegalStateException.class);

        assertThat(serverProcess.isStopping()).isFalse();
        assertThat(serverProcess.getInstanceInfo().getStatus()).isEqualTo(ServerStatus.ERROR);

        assertThatThrownBy(() -> serverProcess.stop()).isInstanceOf(IllegalStateException.class);
        verify(processStopper, times(2)).stop(process);
    }

    @Test
    void restart_whenStartFails_thenServerIsErrored() {
        when(server.getConfigFiles(any())).thenThrow(new IllegalStateException("config generation failed"));

        assertThatThrownBy(() -> serverProcess.restart(server)).isInstanceOf(IllegalStateException.class);

        assertThat(serverProcess.getInstanceInfo().getStatus()).isEqualTo(ServerStatus.ERROR);
    }

    @Test
    void markCrashed_whenStopping_thenIgnored() {
        serverProcess.start(server);
        when(process.isAlive()).thenReturn(true);
        serverProcess.stopInBackground();

        serverProcess.markCrashed();

        assertThat(serverProcess.isStopping()).isTrue();
    }

    @Test
    void stop_whenProcessDoesNotExist_thenNoActionIsTaken() {
        serverProcess.stop();

        verifyNoInteractions(process, processStopper);
    }

    @Test
    void stop_whenProcessIsNotAlive_thenNoActionIsTaken() {
        serverProcess.start(server);
        when(process.isAlive()).thenReturn(false);

        serverProcess.stop();

        verifyNoInteractions(processStopper);
    }

    @Test
    void isAlive_whenProcessIsRunning_thenReturnsTrue() {
        serverProcess.start(server);
        when(process.isAlive()).thenReturn(true);

        assertThat(process.isAlive()).isTrue();
    }

    @Test
    void isAlive_whenProcessDoesNotExist_thenReturnsFalse() {
        assertThat(process.isAlive()).isFalse();
    }

    @Test
    void isAlive_whenProcessIsNotAlive_thenReturnsFalse() {
        serverProcess.start(server);
        when(process.isAlive()).thenReturn(false);

        assertThat(process.isAlive()).isFalse();
    }

    @Test
    void getInstanceInfo_whenServerIsStarted_thenInstanceInfoIsCreated() {
        LocalDateTime beforeCreation = LocalDateTime.now();
        when(server.getMaxPlayers()).thenReturn(MAX_PLAYERS);
        serverProcess.start(server);

        ServerInstanceInfo instanceInfo = serverProcess.getInstanceInfo();

        assertThat(instanceInfo).isNotNull();
        assertThat(instanceInfo.getStartedAt()).isBetween(beforeCreation, LocalDateTime.now());
        assertThat(instanceInfo.getMaxPlayers()).isEqualTo(MAX_PLAYERS);
    }

    @Test
    void getInstanceInfo_whenServerIsStopped_thenInstanceInfoIsReset() {
        serverProcess.start(server);
        serverProcess.stop();

        ServerInstanceInfo instanceInfo = serverProcess.getInstanceInfo();

        assertThat(instanceInfo).isNotNull();
        assertThat(instanceInfo.getStartedAt()).isNull();
        assertThat(instanceInfo.getMaxPlayers()).isZero();
    }

    private void stopperEndsProcess() {
        doAnswer(invocation -> {
            when(process.isAlive()).thenReturn(false);
            return null;
        }).when(processStopper).stop(process);
    }
}
