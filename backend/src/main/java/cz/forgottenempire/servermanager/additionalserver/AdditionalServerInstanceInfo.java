package cz.forgottenempire.servermanager.additionalserver;

import cz.forgottenempire.servermanager.common.ServerStatus;
import java.time.LocalDateTime;

/** Player counts are null until the server answers a status query. */
record AdditionalServerInstanceInfo(long id, boolean alive, ServerStatus status, LocalDateTime startedAt, Process process,
        Integer playersOnline, Integer maxPlayers) {

    AdditionalServerInstanceInfo(long id, boolean alive, ServerStatus status, LocalDateTime startedAt, Process process) {
        this(id, alive, status, startedAt, process, null, null);
    }
}
