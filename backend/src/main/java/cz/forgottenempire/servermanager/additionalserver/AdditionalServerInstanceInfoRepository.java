package cz.forgottenempire.servermanager.additionalserver;

import cz.forgottenempire.servermanager.common.ServerStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

@Repository
class AdditionalServerInstanceInfoRepository {

    private final Map<Long, AdditionalServerInstanceInfo> statusMap = new ConcurrentHashMap<>();

    public List<AdditionalServerInstanceInfo> getAll() {
        return new ArrayList<>(statusMap.values());
    }

    public void storeServerInstanceInfo(Long id, AdditionalServerInstanceInfo instanceInfo) {
        statusMap.put(id, instanceInfo);
    }

    /**
     * Replaces the instance info only if it is still {@code expected}. Returns whether it was replaced.
     */
    public boolean replaceServerInstanceInfo(Long id, AdditionalServerInstanceInfo expected,
            AdditionalServerInstanceInfo replacement) {
        return statusMap.replace(id, expected, replacement);
    }

    public void remove(Long id) {
        statusMap.remove(id);
    }

    public AdditionalServerInstanceInfo getServerInstanceInfo(Long id) {
        return Optional.ofNullable(statusMap.get(id)).orElseGet(() -> {
            AdditionalServerInstanceInfo instanceInfo =
                    new AdditionalServerInstanceInfo(id, false, ServerStatus.OFF, null, null);
            statusMap.put(id, instanceInfo);
            return instanceInfo;
        });
    }
}
