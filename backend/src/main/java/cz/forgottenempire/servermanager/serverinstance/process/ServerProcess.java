package cz.forgottenempire.servermanager.serverinstance.process;

import com.google.common.base.Joiner;
import cz.forgottenempire.servermanager.common.ProcessStopper;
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
    private volatile Process process;
    protected volatile ServerInstanceInfo instanceInfo;

    public ServerProcess(long serverId, ServerProcessCreator serverProcessCreator, ServerLaunchContext launchContext,
            int logMaxFiles, ProcessStopper processStopper) {
        this.serverId = serverId;
        this.serverProcessCreator = serverProcessCreator;
        this.launchContext = launchContext;
        this.logMaxFiles = logMaxFiles;
        this.processStopper = processStopper;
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
    }

    /**
     * Stops the server and blocks until it has exited.
     */
    public void stop() {
        completeStop(beginStop());
    }

    /**
     * Marks the server as stopping without blocking. Returns the process to pass to {@link #completeStop},
     * or null if the server isn't running or is already being stopped.
     */
    public synchronized @Nullable Process beginStop() {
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
     * Blocks until the process returned by {@link #beginStop} has exited, then marks the server as off.
     * If stopping fails while the process is still alive, the server is marked as errored so the stop can be retried.
     */
    public void completeStop(@Nullable Process stoppingProcess) {
        try {
            stopProcesses(stoppingProcess);
        } finally {
            finishStop(stoppingProcess);
        }
    }

    private synchronized void finishStop(@Nullable Process stoppingProcess) {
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

    public void restart(Server server) {
        completeRestart(beginStop(), server);
    }

    public void completeRestart(@Nullable Process stoppingProcess, Server server) {
        log.info("Restarting server ID {}", serverId);
        completeStop(stoppingProcess);
        try {
            start(server);
        } catch (RuntimeException e) {
            // Runs in the background, so the caller can't report this; show it as an error state instead
            instanceInfo = ServerInstanceInfo.builder().status(ServerStatus.ERROR).build();
            throw e;
        }
    }

    public boolean isAlive() {
        Process current = process;
        return current != null && current.isAlive();
    }

    public boolean isStopping() {
        ServerInstanceInfo info = instanceInfo;
        return info != null && info.getStatus() == ServerStatus.STOPPING;
    }

    protected void stopProcesses(@Nullable Process stoppingProcess) {
        if (stoppingProcess != null) {
            processStopper.stop(stoppingProcess);
        }
    }
}
