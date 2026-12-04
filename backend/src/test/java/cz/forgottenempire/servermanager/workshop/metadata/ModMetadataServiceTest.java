package cz.forgottenempire.servermanager.workshop.metadata;

import cz.forgottenempire.servermanager.common.Constants;
import cz.forgottenempire.servermanager.common.exceptions.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.DefaultUriBuilderFactory;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ModMetadataServiceTest {

    private static final String STEAM_API_KEY = "ABCD1234";
    private static final long MOD_ID = 1L;
    private static final long MOD_ID_2 = 2L;

    private MockRestServiceServer steamApi;
    private ModMetadataService fileDetailsService;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();
        steamApi = MockRestServiceServer.bindTo(restClientBuilder).build();
        WorkshopApiMetadataProvider workshopApiMetadataProvider =
                new WorkshopApiMetadataProvider(STEAM_API_KEY, restClientBuilder.build());
        fileDetailsService = new ModMetadataService(workshopApiMetadataProvider);
    }

    @Test
    void whenFetchingModMetadataForExistingMod_thenDataAreFetchedFromSteamApi() {
        givenSteamApiResponds(List.of(MOD_ID), singleModResponse(MOD_ID, "Mod Name", "107410", 1700000000L));

        ModMetadata metadata = fileDetailsService.fetchModMetadata(MOD_ID);

        assertThat(metadata.name()).isEqualTo("Mod Name");
        assertThat(metadata.consumerAppId()).isEqualTo("107410");
        assertThat(metadata.timeUpdated()).isEqualTo(LocalDateTime.ofEpochSecond(1700000000L, 0, ZoneOffset.UTC));
    }

    @Test
    void whenFetchingModMetadataWithNoTimeUpdated_thenTimeUpdatedIsNull() {
        givenSteamApiResponds(List.of(MOD_ID), singleModResponse(MOD_ID, "Mod Name", "107410"));

        ModMetadata metadata = fileDetailsService.fetchModMetadata(MOD_ID);

        assertThat(metadata.name()).isEqualTo("Mod Name");
        assertThat(metadata.timeUpdated()).isNull();
    }

    @Test
    void whenFetchingModMetadataForNonExistingMod_thenNotFoundExceptionIsThrown() {
        givenSteamApiResponds(List.of(MOD_ID), emptyResponse());

        assertThatThrownBy(() -> fileDetailsService.fetchModMetadata(MOD_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Mod ID " + MOD_ID + " not found.");
    }

    @Test
    void whenBatchFetchingMetadataForMultipleMods_thenAllFoundModsAreReturned() {
        givenSteamApiResponds(List.of(MOD_ID, MOD_ID_2), twoModResponse());

        Map<Long, ModMetadata> result = fileDetailsService.fetchModMetadata(List.of(MOD_ID, MOD_ID_2));

        assertThat(result).hasSize(2);
        assertThat(result.get(MOD_ID).name()).isEqualTo("Mod One");
        assertThat(result.get(MOD_ID).consumerAppId()).isEqualTo("107410");
        assertThat(result.get(MOD_ID_2).name()).isEqualTo("Mod Two");
        assertThat(result.get(MOD_ID_2).consumerAppId()).isEqualTo("221100");
    }

    @Test
    void whenBatchFetchingMetadataAndSomeModsAreMissing_thenMissingModsAbsentFromResult() {
        givenSteamApiResponds(List.of(MOD_ID, MOD_ID_2), singleModResponse(MOD_ID, "Mod One", "107410"));

        Map<Long, ModMetadata> result = fileDetailsService.fetchModMetadata(List.of(MOD_ID, MOD_ID_2));

        assertThat(result).hasSize(1);
        assertThat(result).containsKey(MOD_ID);
        assertThat(result).doesNotContainKey(MOD_ID_2);
    }

    @Test
    void whenBatchFetchingMetadataAndAllModsAreMissing_thenEmptyMapReturnedWithoutException() {
        givenSteamApiResponds(List.of(MOD_ID), emptyResponse());

        Map<Long, ModMetadata> result = fileDetailsService.fetchModMetadata(List.of(MOD_ID));

        assertThat(result).isEmpty();
    }

    private void givenSteamApiResponds(List<Long> ids, String json) {
        steamApi.expect(requestTo(new DefaultUriBuilderFactory().expand(buildUrl(ids))))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private static String buildUrl(List<Long> ids) {
        StringBuilder sb = new StringBuilder(Constants.STEAM_API_URL);
        sb.append("?key=").append(STEAM_API_KEY);
        sb.append("&itemcount=").append(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            sb.append("&publishedfileids[").append(i).append("]=").append(ids.get(i));
        }
        return sb.toString();
    }

    private static String singleModResponse(long modId, String name, String appId) {
        return """
                {
                  "response": {
                    "publishedfiledetails": [
                      {
                        "publishedfileid": "%d",
                        "title": "%s",
                        "consumer_appid": "%s"
                      }
                    ]
                  }
                }
                """.formatted(modId, name, appId);
    }

    private static String singleModResponse(long modId, String name, String appId, long timeUpdated) {
        return """
                {
                  "response": {
                    "publishedfiledetails": [
                      {
                        "publishedfileid": "%d",
                        "title": "%s",
                        "consumer_appid": "%s",
                        "time_updated": "%d"
                      }
                    ]
                  }
                }
                """.formatted(modId, name, appId, timeUpdated);
    }

    private static String twoModResponse() {
        return """
                {
                  "response": {
                    "publishedfiledetails": [
                      {
                        "publishedfileid": "1",
                        "title": "Mod One",
                        "consumer_appid": "107410"
                      },
                      {
                        "publishedfileid": "2",
                        "title": "Mod Two",
                        "consumer_appid": "221100"
                      }
                    ]
                  }
                }
                """;
    }

    private static String emptyResponse() {
        return """
                {
                  "response": {
                    "publishedfiledetails": []
                  }
                }
                """;
    }
}
