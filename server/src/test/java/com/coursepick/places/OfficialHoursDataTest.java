package com.coursepick.places;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static com.coursepick.places.OpeningHoursChecker.Status.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class OfficialHoursDataTest {
    private JsonNode facility(String id) throws Exception {
        for (JsonNode row : new ObjectMapper().readTree(Path.of("config/official-hours.json").toFile()).path("facilities")) {
            if (row.path("kakaoId").asText().equals(id)) return row;
        }
        throw new AssertionError("Missing facility " + id);
    }

    @Test
    void acceptedManualHoursAreUsedWithTheirOwnSource() throws Exception {
        var lookup = new PlaceLookupService(new GooglePlacesClient("offline-test-key"),
            Path.of("config/place-mappings.json"), Path.of("config/official-hours.json"));
        var date = LocalDate.of(2026, 12, 2);
        for (String id : new String[]{"568711784", "10405648", "8043295", "27495541", "27558021", "1479985456"}) {
            var result = lookup.lookup(id, "culture", date);
            assertEquals("CHECK_HOURS", result.decision());
            assertEquals("manual_research", result.source());
            assertEquals("OPEN", com.coursepick.dto.PlaceLookupResponse.from(result, date,
                date.atTime(12, 0), date.atTime(13, 0)).openCheck());
        }
        assertEquals("official", lookup.lookup("18619553", "history", date).source());
        assertEquals("KEEP_UNKNOWN", lookup.lookup("798993249", "culture", date).decision());
    }

    @Test
    void excludedResearchIsAppliedWithoutGoogleSearch() throws Exception {
        var google = org.mockito.Mockito.mock(GooglePlacesClient.class);
        var lookup = new PlaceLookupService(google,
            Path.of("config/place-mappings.json"), Path.of("config/official-hours.json"));
        lookup.enableRuntimeMatching(null, 10);
        for (String id : new String[]{"1490573702", "9290049"}) {
            assertEquals(true, lookup.isRecommendationExcluded(id));
            var result = lookup.lookup(new com.coursepick.kakao.KakaoPlace(
                id, "excluded", "", "", "", "", 37.57, 126.98, 0, ""), "culture", LocalDate.of(2026, 12, 2));
            assertEquals("EXCLUDE", result.decision());
            assertEquals("manual_research", result.source());
        }
        org.mockito.Mockito.verifyNoInteractions(google);
    }

    @Test
    void manualHoursRespectClosingTimesAndDays() throws Exception {
        assertEquals(CLOSED, OpeningHoursChecker.checkOfficial(facility("27495541"),
            LocalDateTime.parse("2026-12-03T12:00"), LocalDateTime.parse("2026-12-03T13:00")));
        assertEquals(CLOSED, OpeningHoursChecker.checkOfficial(facility("27558021"),
            LocalDateTime.parse("2026-12-02T17:30"), LocalDateTime.parse("2026-12-02T18:30")));
        assertEquals(CLOSED, OpeningHoursChecker.checkOfficial(facility("1479985456"),
            LocalDateTime.parse("2026-12-05T11:00"), LocalDateTime.parse("2026-12-05T11:30")));
        assertEquals(OPEN, OpeningHoursChecker.checkOfficial(facility("568711784"),
            LocalDateTime.parse("2026-12-02T23:00"), LocalDateTime.parse("2026-12-03T00:00")));
    }

    @Test
    void presentationExampleRespectsWinterHoursLastEntryAndClosedDay() throws Exception {
        JsonNode palace = facility("18619553");
        assertEquals(OPEN, OpeningHoursChecker.checkOfficial(palace,
            LocalDateTime.parse("2026-12-02T15:00"), LocalDateTime.parse("2026-12-02T16:00")));
        assertEquals(CLOSED, OpeningHoursChecker.checkOfficial(palace,
            LocalDateTime.parse("2026-12-02T16:01"), LocalDateTime.parse("2026-12-02T16:30")));
        assertEquals(CLOSED, OpeningHoursChecker.checkOfficial(palace,
            LocalDateTime.parse("2026-12-01T15:00"), LocalDateTime.parse("2026-12-01T16:00")));
    }

    @Test
    void parkPolicyIsNotReplacedByExhibitionHallResearch() throws Exception {
        assertEquals(OPEN, OpeningHoursChecker.checkOfficial(facility("919042739"),
            LocalDateTime.parse("2026-12-07T20:00"), LocalDateTime.parse("2026-12-07T21:00")));
    }
}
