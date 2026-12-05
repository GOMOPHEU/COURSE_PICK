package com.coursepick.places;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.coursepick.controller.PlacesController;
import com.coursepick.kakao.KakaoPlace;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class RuntimePlaceDetailsTest {
    @TempDir Path dir;
    private final ObjectMapper json = new ObjectMapper();
    private final LocalDate date = LocalDate.of(2026, 12, 5);

    @Test
    void recommendationMatchIsAvailableToDetailsAndAfterReload() throws Exception {
        var mappings = dir.resolve("mappings.json");
        var official = dir.resolve("official.json");
        var cache = dir.resolve("runtime.json");
        Files.writeString(mappings, "{\"schemaVersion\":1,\"mappings\":[]}");
        Files.writeString(official, "{\"schemaVersion\":1,\"facilities\":[]}");
        var google = mock(GooglePlacesClient.class);
        var candidate = json.readTree("""
            {"id":"runtime-id","displayName":{"text":"테스트 식당"},
             "location":{"latitude":37.57,"longitude":126.98}}
            """);
        when(google.searchText(anyString(), anyDouble(), anyDouble()))
            .thenReturn(Optional.of(List.of(candidate)));
        var hours = json.readTree("""
            {"weekdayDescriptions":["토요일: 오전 11:00 ~ 오후 10:00"],
             "periods":[{"open":{"day":6,"hour":11,"minute":0},
                         "close":{"day":6,"hour":22,"minute":0}}]}
            """);
        when(google.fetch("runtime-id")).thenReturn(new GooglePlacesClient.Details(
            GooglePlacesClient.State.OK, "runtime-id", "OPERATIONAL", 4.5, 10,
            hours, hours, json.createArrayNode(), null, date.minusDays(2), null));
        var service = new PlaceLookupService(google, mappings, official);
        service.enableRuntimeMatching(cache, 10);
        var place = new KakaoPlace("123", "테스트 식당", "음식점", "FD6", "", "",
            37.57, 126.98, 0, "");
        assertThat(service.lookup(place, "food", date).decision()).isEqualTo("CHECK_HOURS");
        assertDetails(service);

        var reloaded = new PlaceLookupService(google, mappings, official);
        reloaded.enableRuntimeMatching(cache, 10);
        assertDetails(reloaded);
        verify(google, times(1)).searchText(anyString(), anyDouble(), anyDouble());
        assertThat(reloaded.lookup("missing", "food", date).reason()).isEqualTo("MAPPING_NOT_BUILT");

        // Curated mappings retain precedence over cached matches.
        Files.writeString(mappings, """
            {"schemaVersion":1,"mappings":[{"kakaoId":"123","status":"unmatched"}]}
            """);
        var curated = new PlaceLookupService(google, mappings, official);
        curated.enableRuntimeMatching(cache, 10);
        assertThat(curated.lookup("123", "food", date).decision()).isEqualTo("EXCLUDE");
        verify(google, times(2)).fetch("runtime-id");
    }

    @Test
    void manualResearchDetailsIncludeHoursAndDistinctSource() throws Exception {
        var service = new PlaceLookupService(mock(GooglePlacesClient.class),
            Path.of("config/place-mappings.json"), Path.of("config/official-hours.json"));
        @SuppressWarnings("unchecked")
        ObjectProvider<PlaceLookupService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        var mvc = MockMvcBuilders.standaloneSetup(new PlacesController(provider, null, null)).build();
        mvc.perform(get("/places/27558021").param("theme", "culture").param("date", date.toString())
                .param("arrive", "12:00").param("depart", "13:00"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.source").value("manual_research"))
            .andExpect(jsonPath("$.openCheck").value("OPEN"))
            .andExpect(jsonPath("$.openingHours").value("10:00~18:00"));
        mvc.perform(get("/places/568711784").param("theme", "history").param("date", date.toString())
                .param("arrive", "12:00").param("depart", "13:00"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.source").value("manual_research"))
            .andExpect(jsonPath("$.openingHours").value("상시 개방"));
    }

    private void assertDetails(PlaceLookupService service) throws Exception {
        @SuppressWarnings("unchecked")
        ObjectProvider<PlaceLookupService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(service);
        var mvc = MockMvcBuilders.standaloneSetup(new PlacesController(provider, null, null)).build();
        mvc.perform(get("/places/123").param("theme", "food").param("date", date.toString())
                .param("arrive", "17:45").param("depart", "19:15"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.source").value("google"))
            .andExpect(jsonPath("$.openCheck").value("OPEN"))
            .andExpect(jsonPath("$.rating").value(4.5))
            .andExpect(jsonPath("$.openingHours").value("토요일: 오전 11:00 ~ 오후 10:00"))
            .andExpect(jsonPath("$.openingHoursRaw.periods").isArray());
    }
}
