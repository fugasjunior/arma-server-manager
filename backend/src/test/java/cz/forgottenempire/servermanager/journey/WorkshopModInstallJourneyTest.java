package cz.forgottenempire.servermanager.journey;

import cz.forgottenempire.servermanager.common.InstallationStatus;
import cz.forgottenempire.servermanager.common.PathsFactory;
import cz.forgottenempire.servermanager.common.ServerType;
import cz.forgottenempire.servermanager.steamauth.SteamAuthService;
import cz.forgottenempire.servermanager.support.AbstractIntegrationTest;
import cz.forgottenempire.servermanager.workshop.WorkshopModsService;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkshopModInstallJourneyTest extends AbstractIntegrationTest {

    private static final long MOD_ID = 450814997L;
    private static final long DELETED_MOD_ID = 3375788189L;

    @Autowired
    WorkshopModsService workshopModsService;

    @Autowired
    SteamAuthService steamAuthService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    PathsFactory pathsFactory;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update(
                "UPDATE server_installation SET installation_status = 'FINISHED' WHERE type = 'ARMA3'"
        );
        steamAuthService.saveCredentials("testuser", "testpass");
    }

    @AfterEach
    void cleanUp() {
        workshopModsService.getMod(MOD_ID).ifPresent(workshopModsService::deleteMod);
        jdbcTemplate.update(
                "UPDATE server_installation SET installation_status = NULL WHERE type = 'ARMA3'"
        );
        steamAuthService.clearAuthAccount();
    }

    @AfterEach
    void deleteWorkshopAcf() throws Exception {
        Files.deleteIfExists(pathsFactory.getWorkshopAcfPath(ServerType.ARMA3));
    }

    @Test
    void workshopMod_installAndList_happyPath() throws Exception {
        fakeProcesses.scriptSteamCmdWithFixture("workshop-download-success.txt");

        api().postWithQueryParam("/api/mod", "modIds", String.valueOf(MOD_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workshopMods", hasSize(1)))
                .andExpect(jsonPath("$.workshopMods[0].id", equalTo((int) MOD_ID)));

        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(200))
                .untilAsserted(() -> {
                    var installStatus = workshopModsService.getMod(MOD_ID)
                            .map(m -> m.getInstallationStatus())
                            .orElse(null);
                    assertThat(installStatus, not(equalTo(InstallationStatus.INSTALLATION_IN_PROGRESS)));
                });

        api().get("/api/mod")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workshopMods[*].id", hasItem((int) MOD_ID)));

        api().get("/api/mod/" + MOD_ID)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", equalTo((int) MOD_ID)));

        api().delete("/api/mod/" + MOD_ID)
                .andExpect(status().isNoContent());
    }

    @Test
    void workshopMod_install_removesItemsMissingOnDiskFromWorkshopAcf() throws Exception {
        Path acfPath = pathsFactory.getWorkshopAcfPath(ServerType.ARMA3);
        Files.createDirectories(acfPath.getParent());
        Files.writeString(acfPath, """
                "AppWorkshop"
                {
                	"appid"		"107410"
                	"WorkshopItemsInstalled"
                	{
                		"%d"
                		{
                			"manifest"		"2107160696969528608"
                		}
                	}
                }
                """.formatted(DELETED_MOD_ID));
        fakeProcesses.scriptSteamCmdWithFixture("workshop-download-success.txt");

        api().postWithQueryParam("/api/mod", "modIds", String.valueOf(MOD_ID))
                .andExpect(status().isOk());

        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .pollInterval(Duration.ofMillis(200))
                .untilAsserted(() -> assertThat(
                        workshopModsService.getMod(MOD_ID).map(m -> m.getInstallationStatus()).orElse(null),
                        not(equalTo(InstallationStatus.INSTALLATION_IN_PROGRESS))));

        assertThat(Files.readString(acfPath), not(containsString(String.valueOf(DELETED_MOD_ID))));
    }
}
