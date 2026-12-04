package cz.forgottenempire.servermanager.serverinstance.process;

import com.google.common.base.Joiner;
import cz.forgottenempire.servermanager.common.ProcessStopper;
import cz.forgottenempire.servermanager.common.ServerLifecycleExecutor;
import cz.forgottenempire.servermanager.common.ServerStatus;
import cz.forgottenempire.servermanager.serverinstance.ServerConfig;
import cz.forgottenempire.servermanager.serverinstance.ServerInstanceInfo;
import cz.forgottenempire.servermanager.serverinstance.ServerLaunchContext;
import cz.forgottenempire.servermanager.serverinstance.entities.Server;
import jakarta.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
public class ServerProcess {

    private final long serverId;
    protected final ServerProcessCreator serverProcessCreator;
    protected final ServerLaunchContext launchContext;
    private final int logMaxFiles;
    protected final ProcessStopper processStopper;
    protected final ServerLifecycleExecutor lifecycleExecutor;
    private volatile Process process;
    protected volatile ServerInstanceInfo instanceInfo;

    public ServerProcess(long serverId, ServerProcessCreator serverProcessCreator, ServerLaunchContext launchContext,
            int logMaxFiles, ProcessStopper processStopper, ServerLifecycleExecutor lifecycleExecutor) {
        this.serverId = serverId;
        this.serverProcessCreator = serverProcessCreator;
        this.launchContext = launchContext;
        this.logMaxFiles = logMaxFiles;
        this.processStopper = processStopper;
        this.lifecycleExecutor = lifecycleExecutor;
    }

    public ServerInstanceInfo getInstanceInfo() {
        return instanceInfo;
    }

    public long getServerId() {
        return serverId;
    }

    public synchronized Process start(Server server) {
        if (isAlive()) {
            return process;
        }

        var executable = launchContext.pathsFactory().getServerExecutableWithFallback(server.getType());
        List<String> parameters = server.getLaunchParameters(launchContext);

        try {
            server.prepareLaunchEnvironment(launchContext);
        } catch (IOException e) {
            log.error("Could not prepare launch environment for server ID {}", server.getId(), e);
            instanceInfo = ServerInstanceInfo.builder().status(ServerStatus.ERROR).build();
            return null;
        }

        server.getConfigFiles(launchContext).forEach(ServerConfig::generateIfNecessary);
        var logFile = server.getLog(launchContext.pathsFactory());
        logFile.prepare(logMaxFiles);

        try {
            log.info("Starting server with options: {}", Joiner.on(" ").join(parameters));
            process = serverProcessCreator.startProcessWithRedirectedOutput(
                    executable, parameters, logFile.getFile());
            log.info("Server '{}' (ID {}) started (PID {})", server.getName(), server.getId(), process.pid());
        } catch (IOException e) {
            log.error("Could not start server '{}' (ID {})", server.getName(), server.getId(), e);
            instanceInfo = ServerInstanceInfo.builder().status(ServerStatus.ERROR).build();
            return null;
        }

        instanceInfo = ServerInstanceInfo.builder()
                .status(ServerStatus.STARTING)
                .startedAt(LocalDateTime.now())
                .maxPlayers(server.getMaxPlayers())
                .build();

        return process;
    }

    public synchronized void markCrashed() {
        if (isStopping()) {
            return;
        }
        process = null;
        instanceInfo = ServerInstanceInfo.builder().status(ServerStatus.ERROR).build();
        afterCrash();
    }

    /**
     * Stops the server and blocks until it has exited.
     */
    public void stop() {
        stopAndRecordResult(markStopping());
    }

    /**
     * Marks the server as stopping right away and stops it in the background.
     */
    public void stopInBackground() {
        Process stoppingProcess = markStopping();
        lifecycleExecutor.execute(() -> stopAndRecordResult(stoppingProcess));
    }

    /**
     * Stops the server, blocks until it has exited, then starts it again.
     */
    public void restart(Server server) {
        restartAfterMarkingStopping(markStopping(), server);
    }

    /**
     * Marks the server as stopping right away, then stops and starts it again in the background.
     */
    public void restartInBackground(Server server) {
        Process stoppingProcess = markStopping();
        lifecycleExecutor.execute(() -> restartAfterMarkingStopping(stoppingProcess, server));
    }

    public boolean isAlive() {
        Process current = process;
        return current != null && current.isAlive();
    }

    public boolean isStopping() {
        ServerInstanceInfo info = instanceInfo;
        return info != null && info.getStatus() == ServerStatus.STOPPING;
    }

    /**
     * Stops the given server process. Subclasses extend this to stop related processes too.
     */
    protected void stopProcesses(@Nullable Process stoppingProcess) {
        if (stoppingProcess != null) {
            processStopper.stop(stoppingProcess);
        }
    }

    /**
     * Called after a restart has started the server again.
     */
    protected void afterRestart(Server server) {
    }

    /**
     * Called (under the lock) after the status check found the process dead and marked it crashed.
     */
    protected void afterCrash() {
    }

    /**
     * Sets the STOPPING status and returns the process to stop, or null if the server isn't running
     * or is already being stopped.
     */
    private synchronized @Nullable Process markStopping() {
        if (isStopping()) {
            return null;
        }
        log.info("Stopping server ID {}", serverId);
        if (!isAlive()) {
            process = null;
            instanceInfo = ServerInstanceInfo.builder().build();
            return null;
        }
        instanceInfo = ServerInstanceInfo.builder().status(ServerStatus.STOPPING).build();
        return process;
    }

    /**
     * Blocks until the process returned by {@link #markStopping} has exited, then records the result.
     */
    private void stopAndRecordResult(@Nullable Process stoppingProcess) {
        try {
            stopProcesses(stoppingProcess);
        } finally {
            recordStopResult(stoppingProcess);
        }
    }

    /**
     * Marks the server as off, or as errored if the process is still alive so the stop can be retried.
     * Does nothing if a different process has been started in the meantime.
     */
    private synchronized void recordStopResult(@Nullable Process stoppingProcess) {
        if (stoppingProcess == null || process != stoppingProcess) {
            return;
        }
        if (stoppingProcess.isAlive()) {
            instanceInfo = ServerInstanceInfo.builder().status(ServerStatus.ERROR).build();
            return;
        }
        process = null;
        instanceInfo = ServerInstanceInfo.builder().build();
    }

    private void restartAfterMarkingStopping(@Nullable Process stoppingProcess, Server server) {
        log.info("Restarting server ID {}", serverId);
        stopAndRecordResult(stoppingProcess);
        try {
            start(server);
        } catch (RuntimeException e) {
            // Usually runs in the background, where the caller can't report this; show it as an error state instead
            instanceInfo = ServerInstanceInfo.builder().status(ServerStatus.ERROR).build();
            throw e;
        }
        afterRestart(server);
    }
}
