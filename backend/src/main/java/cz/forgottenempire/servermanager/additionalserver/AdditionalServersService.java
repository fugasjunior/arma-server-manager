package cz.forgottenempire.servermanager.additionalserver;

import cz.forgottenempire.servermanager.common.DirectoryProperties;
import cz.forgottenempire.servermanager.common.PortConflictChecker;
import cz.forgottenempire.servermanager.common.ProcessFactory;
import cz.forgottenempire.servermanager.common.ProcessStopper;
import cz.forgottenempire.servermanager.common.ServerKind;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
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
    private final AdditionalServerLaunchSettingsValidator launchSettingsValidator;
    private final StatusScripts statusScripts;
    private final PortConflictChecker portConflictChecker;
    private final String logDirectory;
    private final int logMaxFiles;

    @Autowired
    public AdditionalServersService(
            AdditionalServerRepository serverRepository,
            AdditionalServerInstanceInfoRepository instanceInfoRepository,
            ProcessFactory processFactory,
            ProcessStopper processStopper,
            ServerLifecycleExecutor lifecycleExecutor,
            AdditionalServerLaunchSettingsValidator launchSettingsValidator,
            StatusScripts statusScripts,
            PortConflictChecker portConflictChecker,
            DirectoryProperties directories,
            LogRotationProperties logRotationProperties
    ) {
        this.serverRepository = serverRepository;
        this.instanceInfoRepository = instanceInfoRepository;
        this.processFactory = processFactory;
        this.processStopper = processStopper;
        this.lifecycleExecutor = lifecycleExecutor;
        this.launchSettingsValidator = launchSettingsValidator;
        this.statusScripts = statusScripts;
        this.portConflictChecker = portConflictChecker;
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

    public boolean isLaunchSettingsEditable() {
        return launchSettingsValidator.getLaunchSettingsEditable();
    }

    public String getExecutableBasePath() {
        return launchSettingsValidator.getExecutableBasePath();
    }

    public List<String> getStatusScripts() {
        return statusScripts.list();
    }

    public AdditionalServer createServer(AdditionalServer server) {
        rejectDuplicatePorts(server.getPorts());
        validateQuery(server);
        launchSettingsValidator.validate(server.getExecutable(), server.getWorkingDirectory());
        if (server.getQueryType() == AdditionalServerQueryType.SCRIPT) {
            statusScripts.resolve(server.getQueryScript());
        }
        return serverRepository.save(server);
    }

    /** Changes to launch settings of a running server apply on its next start. */
    public AdditionalServer updateServer(Long serverId, AdditionalServer changes) {
        AdditionalServer server = findServer(serverId);
        rejectDuplicatePorts(changes.getPorts());
        validateQuery(changes);
        if (launchSettingsDiffer(server, changes)) {
            launchSettingsValidator.validate(changes.getExecutable(), changes.getWorkingDirectory());
        }
        // Like launch settings: a script chosen earlier stays even if it's gone, so other fields can still be edited
        if (changes.getQueryType() == AdditionalServerQueryType.SCRIPT
                && !Objects.equals(server.getQueryScript(), changes.getQueryScript())) {
            statusScripts.resolve(changes.getQueryScript());
        }
        server.setName(changes.getName());
        server.setImageUrl(changes.getImageUrl());
        server.setExecutable(changes.getExecutable());
        server.setWorkingDirectory(changes.getWorkingDirectory());
        server.setArguments(new ArrayList<>(changes.getArguments()));
        server.setPorts(new ArrayList<>(changes.getPorts()));
        server.setQueryType(changes.getQueryType());
        server.setQueryPort(changes.getQueryPort());
        server.setQueryScript(changes.getQueryScript());
        return serverRepository.save(server);
    }

    public void deleteServer(Long serverId) {
        AdditionalServer server = findServer(serverId);
        if (instanceInfoRepository.getServerInstanceInfo(serverId).process() != null) {
            throw new CustomUserErrorException("Stop the server before deleting it.", HttpStatus.CONFLICT);
        }
        serverRepository.delete(server);
        instanceInfoRepository.remove(serverId);
    }

    public LogFile getLog(Long serverId) {
        findServer(serverId);
        return new LogFile(getLogFilePath(serverId).toFile());
    }

    private void rejectDuplicatePorts(List<Integer> ports) {
        HashSet<Integer> seen = new HashSet<>();
        ports.stream()
                .filter(port -> !seen.add(port))
                .findFirst()
                .ifPresent(port -> {
                    throw new CustomUserErrorException("Port " + port + " is listed more than once");
                });
    }

    private void validateQuery(AdditionalServer server) {
        if (server.getQueryType() != AdditionalServerQueryType.NONE && server.getQueryPort() == null) {
            throw new CustomUserErrorException("Query port is required when the server is queried");
        }
        if (server.getQueryType() != AdditionalServerQueryType.SCRIPT) {
            server.setQueryScript(null);
        } else if (server.getQueryScript() == null || server.getQueryScript().isBlank()) {
            throw new CustomUserErrorException("Status script is required when the server is queried by a script");
        }
    }

    private boolean launchSettingsDiffer(AdditionalServer server, AdditionalServer changes) {
        return !Objects.equals(server.getExecutable(), changes.getExecutable())
                || !Objects.equals(server.getWorkingDirectory(), changes.getWorkingDirectory())
                || !List.copyOf(server.getArguments()).equals(changes.getArguments());
    }

    private AdditionalServer findServer(Long serverId) {
        return serverRepository.findById(serverId)
                .orElseThrow(() -> new NotFoundException("Additional server with ID " + serverId + " not found"));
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
        AdditionalServer server = findServer(serverId);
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

        AdditionalServer settings = findServer(serverId);
        portConflictChecker.requirePortsFree(ServerKind.ADDITIONAL, serverId, settings.getName(), settings.usedPorts());

        try {
            File executable = new File(settings.getExecutable());
            LogFile logFile = new LogFile(createLogFile(serverId));
            logFile.prepare(logMaxFiles);

            Process process = processFactory.startProcessWithRedirectedOutput(executable,
                    List.copyOf(settings.getArguments()), new File(settings.getWorkingDirectory()), logFile.getFile());

            // A queried server counts as running once it answers its first query
            ServerStatus status = settings.getQueryType() == AdditionalServerQueryType.NONE
                    ? ServerStatus.RUNNING
                    : ServerStatus.STARTING;
            instanceInfoRepository.storeServerInstanceInfo(serverId,
                    new AdditionalServerInstanceInfo(serverId, true, status, LocalDateTime.now(), process));
            log.info("Server '{}' started (PID {})", settings.getName(), process.pid());
        } catch (IOException e) {
            log.error("Could not start server {} with executable {} in directory {}",
                    settings.getName(), settings.getExecutable(), settings.getWorkingDirectory(), e);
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

    private File createLogFile(Long serverId) {
        File logFile = getLogFilePath(serverId).toFile();
        File parent = logFile.getParentFile();
        if (!parent.exists() && !parent.mkdirs()) {
            log.error("Failed to create log directory '{}'", parent);
            throw new IllegalStateException("Couldn't create dir: " + parent);
        }
        return logFile;
    }

    private Path getLogFilePath(Long serverId) {
        return Path.of(logDirectory, "additional-server-" + serverId, "log.txt");
    }
}
