package cz.forgottenempire.servermanager.additionalserver;

import cz.forgottenempire.servermanager.common.DirectoryProperties;
import cz.forgottenempire.servermanager.common.ProcessFactory;
import cz.forgottenempire.servermanager.common.ProcessStopper;
import cz.forgottenempire.servermanager.common.ServerLifecycleExecutor;
import cz.forgottenempire.servermanager.common.ServerStatus;
import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException;
import cz.forgottenempire.servermanager.common.exceptions.NotFoundException;
import cz.forgottenempire.servermanager.serverinstance.LogFile;
import cz.forgottenempire.servermanager.serverinstance.LogRotationProperties;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Slf4j
public class AdditionalServersService {

    private final AdditionalServerRepository serverRepository;
    private final AdditionalServerInstanceInfoRepository instanceInfoRepository;
    private final ProcessFactory processFactory;
    private final ProcessStopper processStopper;
    private final ServerLifecycleExecutor lifecycleExecutor;
    private final String logDirectory;
    private final int logMaxFiles;

    @Autowired
    public AdditionalServersService(
            AdditionalServerRepository serverRepository,
            AdditionalServerInstanceInfoRepository instanceInfoRepository,
            ProcessFactory processFactory,
            ProcessStopper processStopper,
            ServerLifecycleExecutor lifecycleExecutor,
            DirectoryProperties directories,
            LogRotationProperties logRotationProperties
    ) {
        this.serverRepository = serverRepository;
        this.instanceInfoRepository = instanceInfoRepository;
        this.processFactory = processFactory;
        this.processStopper = processStopper;
        this.lifecycleExecutor = lifecycleExecutor;
        this.logDirectory = directories.getLogs();
        this.logMaxFiles = logRotationProperties.getMaxFiles();
    }

    @PreDestroy
    void stopAllServers() {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            instanceInfoRepository.getAll().stream()
                    .filter(instance -> instance.process() != null && instance.status() != ServerStatus.STOPPING)
                    .forEach(instance -> executor.execute(() -> stopAndRecordResult(instance)));
        }
    }

    public Optional<AdditionalServer> getServer(Long id) {
        return serverRepository.findById(id);
    }

    public AdditionalServerInstanceInfo getServerInstanceInfo(Long id) {
        return instanceInfoRepository.getServerInstanceInfo(id);
    }

    public List<AdditionalServer> getAllServers() {
        return serverRepository.findAll();
    }

    public void startAutoStartServers() {
        serverRepository.findAll().stream()
                .filter(AdditionalServer::isAutoStart)
                .forEach(server -> {
                    try {
                        log.info("Auto-starting additional server '{}' (id={})", server.getName(), server.getId());
                        startServer(server.getId());
                    } catch (Exception e) {
                        log.error("Failed to auto-start additional server '{}' (id={}): {}",
                                server.getName(), server.getId(), e.getMessage());
                    }
                });
    }

    public void setAutoStart(Long serverId, boolean enabled) {
        AdditionalServer server = serverRepository.findById(serverId)
                .orElseThrow(() -> new NotFoundException("Additional server with ID " + serverId + " not found"));
        server.setAutoStart(enabled);
        serverRepository.save(server);
    }

    public void startServer(Long serverId) {
        if (instanceInfoRepository.getServerInstanceInfo(serverId).status() == ServerStatus.STOPPING) {
            throw new CustomUserErrorException("Server is still stopping. Try again once it is off.",
                    HttpStatus.CONFLICT);
        }
        if (isAlive(serverId)) {
            log.info("Server id {} already running", serverId);
            return;
        }

        AdditionalServer settings = serverRepository
                .findById(serverId)
                .orElseThrow(() -> new NotFoundException("Additional server with ID " + serverId + " not found"));

        try {
            File executable = new File(settings.getCommand());
            File logFileOnDisk = getLogFile(settings.getName());
            LogFile logFile = new LogFile(logFileOnDisk);
            logFile.prepare(logMaxFiles);

            Process process = processFactory.startProcessWithRedirectedOutput(executable, Collections.emptyList(),
                    logFile.getFile());

            instanceInfoRepository.storeServerInstanceInfo(serverId,
                    new AdditionalServerInstanceInfo(serverId, true, ServerStatus.RUNNING, LocalDateTime.now(), process));
            log.info("Server '{}' started (PID {})", settings.getName(), process.pid());
        } catch (IOException e) {
            log.error("Could not start server {} with command {} in directory {}",
                    settings.getName(), settings.getCommand(), settings.getServerDir(), e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to start server '" + settings.getName() + "'");
        }
    }

    public void stopServer(Long serverId) {
        AdditionalServerInstanceInfo instanceInfo = instanceInfoRepository.getServerInstanceInfo(serverId);
        Process process = instanceInfo.process();
        if (process == null || instanceInfo.status() == ServerStatus.STOPPING) {
            log.warn("Server ID {} could not be stopped because it's not running or already stopping", serverId);
            return;
        }

        AdditionalServerInstanceInfo stopping = new AdditionalServerInstanceInfo(
                serverId, false, ServerStatus.STOPPING, instanceInfo.startedAt(), process);
        if (!instanceInfoRepository.replaceServerInstanceInfo(serverId, instanceInfo, stopping)) {
            log.warn("Server ID {} changed state concurrently, not stopping it", serverId);
            return;
        }
        lifecycleExecutor.execute(() -> stopAndRecordResult(stopping));
    }

    private void stopAndRecordResult(AdditionalServerInstanceInfo stopping) {
        long serverId = stopping.id();
        try {
            processStopper.stop(stopping.process());
        } finally {
            if (stopping.process().isAlive()) {
                // Keep tracking the process so the stop can be retried
                instanceInfoRepository.replaceServerInstanceInfo(serverId, stopping, new AdditionalServerInstanceInfo(
                        serverId, true, ServerStatus.ERROR, stopping.startedAt(), stopping.process()));
            } else {
                instanceInfoRepository.replaceServerInstanceInfo(serverId, stopping,
                        new AdditionalServerInstanceInfo(serverId, false, ServerStatus.OFF, null, null));
                log.info("Server id {} stopped", serverId);
            }
        }
    }

    private boolean isAlive(Long serverId) {
        AdditionalServerInstanceInfo instanceInfo = instanceInfoRepository.getServerInstanceInfo(serverId);
        return instanceInfo.alive();
    }

    private File getLogFile(String serverName) {
        File logFile = new File(Path.of(logDirectory, sanitizeServerName(serverName), "log.txt").toUri());
        File parent = logFile.getParentFile();
        if (!parent.exists() && !parent.mkdirs()) {
            log.error("Failed to create log directory '{}'", parent);
            throw new IllegalStateException("Couldn't create dir: " + parent);
        }
        return logFile;
    }

    private String sanitizeServerName(String serverName) {
        return serverName.replaceAll("[^a-zA-Z0-9.\\-]", "_");
    }
}
