package cz.forgottenempire.servermanager.serverinstance.process;

import cz.forgottenempire.servermanager.common.ProcessStopper;
import cz.forgottenempire.servermanager.common.ServerLifecycleExecutor;
import cz.forgottenempire.servermanager.serverinstance.ServerLaunchContext;
import cz.forgottenempire.servermanager.serverinstance.entities.Arma3Server;
import cz.forgottenempire.servermanager.serverinstance.entities.Server;
import cz.forgottenempire.servermanager.serverinstance.headlessclient.HeadlessClient;

import jakarta.annotation.Nullable;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.LinkedList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Arma3ServerProcess extends ServerProcess {

    private final String[] additionalMods;
    private final int logMaxFiles;
    private final Deque<HeadlessClient> headlessClients;

    public Arma3ServerProcess(long serverId, ServerProcessCreator serverProcessCreator,
                              ServerLaunchContext launchContext, String[] additionalMods, int logMaxFiles,
                              ProcessStopper processStopper, ServerLifecycleExecutor lifecycleExecutor) {
        super(serverId, serverProcessCreator, launchContext, logMaxFiles, processStopper, lifecycleExecutor);
        this.additionalMods = additionalMods;
        this.logMaxFiles = logMaxFiles;
        headlessClients = new LinkedList<>();
    }

    @Override
    protected void afterRestart(Server server) {
        reconcileHeadlessClients((Arma3Server) server);
    }

    @Override
    protected void afterCrash() {
        // The status cron stops checking a crashed server, so nothing else would ever stop its headless clients
        drainHeadlessClients().forEach(client -> lifecycleExecutor.execute(client::stop));
    }

    @Override
    protected void stopProcesses(@Nullable Process stoppingProcess) {
        List<HeadlessClient> clients = drainHeadlessClients();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            executor.execute(() -> super.stopProcesses(stoppingProcess));
            clients.forEach(client -> executor.execute(client::stop));
        }
    }

    public synchronized void addHeadlessClient(Arma3Server server) {
        int hcId = headlessClients.size() + 1;
        Path profilesPath = launchContext.arma3InstancePaths()
                .getHeadlessClientProfilesPath(server.getId(), hcId);
        headlessClients.push(
                new HeadlessClient(hcId, server, launchContext.pathsFactory(),
                        serverProcessCreator, profilesPath, additionalMods, logMaxFiles, processStopper).start());
        instanceInfo.setHeadlessClientsCount(headlessClients.size());
    }

    public synchronized void removeHeadlessClient() {
        if (headlessClients.isEmpty()) {
            return;
        }
        HeadlessClient client = headlessClients.pop();
        // Don't block callers (status cron, HTTP requests) while the client shuts down
        lifecycleExecutor.execute(client::stop);
        instanceInfo.setHeadlessClientsCount(headlessClients.size());
    }

    public synchronized void reconcileHeadlessClients(Arma3Server server) {
        if (isStopping()) {
            return;
        }
        headlessClients.removeIf(hc -> !hc.isAlive());
        // If the server process is dead, markCrashed() stops the remaining HCs
        if (!isAlive()) {
            instanceInfo.setHeadlessClientsCount(headlessClients.size());
            return;
        }
        int target = server.getTargetHeadlessClientsCount();
        while (headlessClients.size() < target) {
            addHeadlessClient(server);
        }
        while (headlessClients.size() > target) {
            removeHeadlessClient();
        }
        instanceInfo.setHeadlessClientsCount(headlessClients.size());
    }

    private synchronized List<HeadlessClient> drainHeadlessClients() {
        List<HeadlessClient> clients = new ArrayList<>(headlessClients);
        headlessClients.clear();
        return clients;
    }
}
