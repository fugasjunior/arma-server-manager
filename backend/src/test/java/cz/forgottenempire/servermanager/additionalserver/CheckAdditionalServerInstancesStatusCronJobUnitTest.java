package cz.forgottenempire.servermanager.additionalserver;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cz.forgottenempire.servermanager.common.ServerStatus;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CheckAdditionalServerInstancesStatusCronJobUnitTest {

    private final AdditionalServerInstanceInfoRepository instanceInfoRepository;
    private final AdditionalServersService additionalServersService;
    private final CheckAdditionalServerInstancesStatusCronJob cronJob;
    private final Process process;

    public CheckAdditionalServerInstancesStatusCronJobUnitTest() {
        instanceInfoRepository = mock(AdditionalServerInstanceInfoRepository.class);
        additionalServersService = mock(AdditionalServersService.class);
        process = mock(Process.class);

        cronJob = new CheckAdditionalServerInstancesStatusCronJob(instanceInfoRepository, additionalServersService);
    }

    @Test
    void whenServersAreRunningAndProcessIsAlive_thenServerInfoIsNotUpdated() {
        when(process.isAlive()).thenReturn(true);
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, LocalDateTime.now(), process);
        when(instanceInfoRepository.getAll()).thenReturn(List.of(instanceInfo));

        cronJob.checkServers();

        verify(process, times(1)).isAlive();
        verify(instanceInfoRepository, times(0)).replaceServerInstanceInfo(any(), any(), any());
    }

    @Test
    void whenServerHasCrashed_thenServerInfoIsUpdated() {
        when(process.isAlive()).thenReturn(false);
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, LocalDateTime.now(), process);
        AdditionalServer server = new AdditionalServer();
        server.setId(1L);
        when(additionalServersService.getServer(1L)).thenReturn(Optional.of(server));
        when(instanceInfoRepository.getAll()).thenReturn(List.of(instanceInfo));
        AdditionalServerInstanceInfo expectedInstanceInfo
                = new AdditionalServerInstanceInfo(1L, false, ServerStatus.ERROR, null, null);
        when(instanceInfoRepository.replaceServerInstanceInfo(1L, instanceInfo, expectedInstanceInfo)).thenReturn(true);

        cronJob.checkServers();

        verify(process, times(1)).isAlive();
        verify(instanceInfoRepository, times(1))
                .replaceServerInstanceInfo(1L, instanceInfo, expectedInstanceInfo);
    }

    @Test
    void whenServerHasCrashedButInfoChangedMeanwhile_thenNothingIsOverwritten() {
        when(process.isAlive()).thenReturn(false);
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, LocalDateTime.now(), process);
        when(instanceInfoRepository.getAll()).thenReturn(List.of(instanceInfo));
        when(instanceInfoRepository.replaceServerInstanceInfo(eq(1L), eq(instanceInfo), any())).thenReturn(false);

        cronJob.checkServers();

        verifyNoInteractions(additionalServersService);
    }

    @Test
    void whenServerHasCrashedAndHasInvalidId_thenIllegalStateExceptionIsThrown() {
        when(process.isAlive()).thenReturn(false);
        AdditionalServerInstanceInfo instanceInfo =
                new AdditionalServerInstanceInfo(1L, true, ServerStatus.RUNNING, LocalDateTime.now(), process);
        when(additionalServersService.getServer(1L)).thenReturn(Optional.empty());
        when(instanceInfoRepository.getAll()).thenReturn(List.of(instanceInfo));
        AdditionalServerInstanceInfo expectedInstanceInfo
                = new AdditionalServerInstanceInfo(1L, false, ServerStatus.ERROR, null, null);
        when(instanceInfoRepository.replaceServerInstanceInfo(1L, instanceInfo, expectedInstanceInfo)).thenReturn(true);

        assertThatThrownBy(cronJob::checkServers)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid ID 1 in additional server instances map");

        verify(process, times(1)).isAlive();
        verify(instanceInfoRepository, times(1))
                .replaceServerInstanceInfo(1L, instanceInfo, expectedInstanceInfo);
    }

    @Test
    void whenNoServersAreRunning_noServerInfoIsStored() {
        when(instanceInfoRepository.getAll()).thenReturn(Collections.emptyList());

        cronJob.checkServers();

        verify(instanceInfoRepository, times(0)).replaceServerInstanceInfo(any(), any(), any());
    }
}
