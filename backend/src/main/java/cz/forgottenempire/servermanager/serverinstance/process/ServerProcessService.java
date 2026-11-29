package cz.forgottenempire.servermanager.serverinstance.process;

import cz.forgottenempire.servermanager.common.ServerLifecycleExecutor;
import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException;
import cz.forgottenempire.servermanager.common.exceptions.NotFoundException;
import cz.forgottenempire.servermanager.serverinstance.AutomaticRestartScheduler;
import cz.forgottenempire.servermanager.serverinstance.ServerInstanceInfo;
import cz.forgottenempire.servermanager.serverinstance.ServerRepository;
import cz.forgottenempire.servermanager.serverinstance.entities.Arma3Server;
import cz.forgottenempire.servermanager.serverinstance.entities.Server;
import cz.forgottenempire.servermanager.serverinstance.exceptions.PortAlreadyTakenException;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@Slf4j
public class ServerProcessService {

    private final ServerRepository serverRepository;
    private final ServerProcessRepository processRepository;
    private final ServerProcessFactory processFactory;
    private final AutomaticRestartScheduler restartScheduler;
    private final ServerLifecycleExecutor lifecycleExecutor;

    @Autowired
    public ServerProcessService(
            ServerRepository serverRepository,
            ServerProcessRepository processRepository,
            ServerProcessFactory processFactory,
            AutomaticRestartScheduler restartScheduler,
            ServerLifecycleExecutor lifecycleExecutor
    ) {
        this.serverRepository = serverRepository;
        this.processRepository = processRepository;
        this.processFactory = processFactory;
        this.restartScheduler = restartScheduler;
        this.lifecycleExecutor = lifecycleExecutor;
    }

    @PreDestroy
    void stopAllServers() {
        processRepository.getAll().forEach(serverProcess -> restartScheduler.cancel(serverProcess.getServerId()));
        // Let in-flight stops/restarts finish first, so a restart can't start a server after it was stopped below
        lifecycleExecutor.close();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            processRepository.getAll().forEach(serverProcess -> executor.execute(serverProcess::stop));
        }
    }

    public void startServer(Long id) {
        Server server = getServer(id);
        ServerProcess serverProcess = getOrCreateServerProcess(server);
        rejectIfStopping(serverProcess);

        if (serverProcess.isAlive()) {
            return;
        }

        validatePortsNotTaken(server);
        serverProcess.start(server);

        if (serverProcess.isAlive() && server instanceof Arma3Server arma3Server && serverProcess instanceof Arma3ServerProcess arma3Process) {
            arma3Process.reconcileHeadlessClients(arma3Server);
        }

        if (server.isRestartAutomatically()) {
            restartScheduler.schedule(id, server.getAutomaticRestartTime(), () -> runScheduledRestart(id));
        }
    }

    public void shutDownServer(Long id) {
        processRepository.get(id).ifPresent(serverProcess -> {
            rejectIfStopping(serverProcess);
            Process stoppingProcess = serverProcess.beginStop();
            lifecycleExecutor.execute(() -> serverProcess.completeStop(stoppingProcess));
        });
        restartScheduler.cancel(id);
    }

    public void markServerCrashed(Long id) {
        processRepository.get(id).ifPresent(ServerProcess::markCrashed);
        restartScheduler.cancel(id);
    }

    public void restartServer(Long id) {
        Server server = getServer(id);
        ServerProcess serverProcess = getOrCreateServerProcess(server);
        rejectIfStopping(serverProcess);
        Process stoppingProcess = serverProcess.beginStop();
        lifecycleExecutor.execute(() -> serverProcess.completeRestart(stoppingProcess, server));

        if (server.isRestartAutomatically()) {
            restartScheduler.schedule(id, server.getAutomaticRestartTime(), () -> runScheduledRestart(id));
        }
    }

    public ServerInstanceInfo getServerInstanceInfo(Long id) {
        return processRepository.get(id)
                .map(ServerProcess::getInstanceInfo)
                .orElse(null);
    }

    public boolean isServerInstanceRunning(Server server) {
        return processRepository.get(server.getId())
                .map(ServerProcess::isAlive)
                .orElse(false);
    }

    public void enableAutoRestart(long id, LocalTime time) {
        processRepository.get(id).ifPresent(process -> {
            if (process.isAlive()) {
                restartScheduler.schedule(id, time, () -> runScheduledRestart(id));
            }
        });
    }

    public void disableAutoRestart(long id) {
        restartScheduler.cancel(id);
    }

    private Server getServer(Long id) {
        return serverRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Server ID " + id + " not found"));
    }

    private ServerProcess getOrCreateServerProcess(Server server) {
        return processRepository.get(server.getId())
                .orElseGet(() -> {
                    ServerProcess process = processFactory.create(server);
                    processRepository.store(server.getId(), process);
                    return process;
                });
    }

    private void validatePortsNotTaken(Server server) {
        serverRepository.findAllByPortOrQueryPort(server.getPort(), server.getQueryPort()).stream()
                .filter(s -> !s.equals(server))
                .forEach(s -> {
                    ServerProcess process = getOrCreateServerProcess(s);
                    if (process.isAlive()) {
                        int conflictingPort = s.getPort() == server.getPort() ?
                                server.getPort()
                                : server.getQueryPort();
                        String errorMessage = String.format("Port conflict: Server '%s' already uses port %d.",
                                s.getName(), conflictingPort);
                        log.error("Server '{}' (ID {}) could not be started because of port conflict (port {})"
                                        + " with server '{}' (ID {})",
                                server.getName(), server.getId(), conflictingPort, s.getName(), s.getId());
                        throw new PortAlreadyTakenException(errorMessage);
                    }
                });
    }

    private void runScheduledRestart(long id) {
        // An exception would cancel the fixed-rate schedule for good, so never let one escape
        try {
            restartServer(id);
        } catch (Exception e) {
            log.error("Scheduled restart of server ID {} failed", id, e);
        }
    }

    private static void rejectIfStopping(ServerProcess serverProcess) {
        if (serverProcess.isStopping()) {
            throw new CustomUserErrorException("Server is still stopping. Try again once it is off.",
                    HttpStatus.CONFLICT);
        }
    }
}
