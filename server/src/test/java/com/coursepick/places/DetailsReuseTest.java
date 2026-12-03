package com.coursepick.places;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DetailsReuseTest {
    @TempDir Path dir;
    private final ObjectMapper json = new ObjectMapper();
    private final ZoneId seoul = ZoneId.of("Asia/Seoul");
    private final LocalDate visit = LocalDate.of(2026, 12, 8);

    private PlaceLookupService service(GooglePlacesClient google) throws Exception {
        Path mappings = dir.resolve("mappings.json");
        Path official = dir.resolve("official.json");
        Files.writeString(mappings, """
            {"schemaVersion":1,"mappings":[
              {"kakaoId":"1","status":"matched","googlePlaceId":"g-1"},
              {"kakaoId":"2","status":"matched","googlePlaceId":"g-2"}]}
            """);
        Files.writeString(official, "{\"schemaVersion\":1,\"facilities\":[]}");
        return new PlaceLookupService(google, mappings, official);
    }

    private GooglePlacesClient.Details ok(String id) {
        return new GooglePlacesClient.Details(GooglePlacesClient.State.OK, id, "OPERATIONAL", 4.2, 5,
            null, null, json.createArrayNode(), null, LocalDate.of(2026, 12, 3), null);
    }

    private Clock at(String instant) {
        return Clock.fixed(Instant.parse(instant), seoul);
    }

    @Test
    void sameDayLookupsReuseDetailsAcrossThemesAndRequests() throws Exception {
        var google = mock(GooglePlacesClient.class);
        when(google.fetch("g-1")).thenReturn(ok("g-1"));
        var service = service(google);
        service.useClock(at("2026-12-03T01:00:00Z"));

        service.lookup("1", "food", visit);
        service.lookup("1", "cafe", visit);
        service.lookup("1", "food", visit);

        verify(google, times(1)).fetch("g-1");
        assertThat(service.detailFetchCount()).isEqualTo(1);
        assertThat(service.detailReuseCount()).isEqualTo(2);
    }

    @Test
    void nextDayFetchesAgain() throws Exception {
        var google = mock(GooglePlacesClient.class);
        when(google.fetch("g-1")).thenReturn(ok("g-1"));
        var service = service(google);
        service.useClock(at("2026-12-03T14:59:00Z"));
        service.lookup("1", "food", visit);
        service.useClock(at("2026-12-03T15:01:00Z"));
        service.lookup("1", "food", visit);

        verify(google, times(2)).fetch("g-1");
        assertThat(service.detailFetchCount()).isEqualTo(2);
        assertThat(service.detailReuseCount()).isZero();
    }

    @Test
    void apiErrorsAreNotReused() throws Exception {
        var google = mock(GooglePlacesClient.class);
        when(google.fetch("g-2")).thenReturn(new GooglePlacesClient.Details(GooglePlacesClient.State.API_ERROR,
            "g-2", "UNKNOWN", null, null, null, null, null, null, LocalDate.of(2026, 12, 3), "HTTP_500"));
        var service = service(google);
        service.useClock(at("2026-12-03T01:00:00Z"));
        service.lookup("2", "food", visit);
        service.lookup("2", "food", visit);

        verify(google, times(2)).fetch("g-2");
        assertThat(service.detailReuseCount()).isZero();
    }
}
