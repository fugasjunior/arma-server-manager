package cz.forgottenempire.servermanager.additionalserver;

import cz.forgottenempire.servermanager.common.ServerStatus;
import java.time.format.DateTimeFormatter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
class CheckAdditionalServerInstancesStatusCronJob {

    private final AdditionalServerInstanceInfoRepository instanceInfoRepository;
    private final AdditionalServersService additionalServersService;

    @Autowired
    public CheckAdditionalServerInstancesStatusCronJob(AdditionalServerInstanceInfoRepository instanceInfoRepository,
            AdditionalServersService additionalServersService) {
        this.instanceInfoRepository = instanceInfoRepository;
        this.additionalServersService = additionalServersService;
    }

    @Scheduled(fixedDelay = 1000)
    public void checkServers() {
        instanceInfoRepository.getAll().stream()
                .filter(AdditionalServerInstanceInfo::alive)
                .forEach(instance -> {
                    Process process = instance.process();
                    if (process.isAlive()) {
                        // server process is running normally
                        return;
                    }

                    // the process of a server that is marked as alive is no longer running
                    // Only if unchanged since the snapshot, so a stop or restart in the meantime isn't overwritten
                    if (instanceInfoRepository.replaceServerInstanceInfo(instance.id(), instance,
                            new AdditionalServerInstanceInfo(instance.id(), false, ServerStatus.ERROR, null, null))) {
                        logWarningMessage(instance);
                    }
                });
    }

    private void logWarningMessage(AdditionalServerInstanceInfo instance) {
        AdditionalServer server = additionalServersService.getServer(instance.id())
                .orElseThrow(() -> new IllegalStateException("Invalid ID " + instance.id() +
                        " in additional server instances map"));

        log.warn("Server '{}' (ID {}) likely crashed or was exited outside the admin UI. "
                        + "Server was started on {} with process ID {}.",
                server.getName(), server.getId(),
                instance.startedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm:ss")),
                instance.process().pid());
    }
}
