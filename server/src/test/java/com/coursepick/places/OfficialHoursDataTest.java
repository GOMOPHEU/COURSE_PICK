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
    void repositoryDataLoadsAndManualResearchDoesNotBecomeVerifiedHours() throws Exception {
        var lookup = new PlaceLookupService(new GooglePlacesClient("offline-test-key"),
            Path.of("config/place-mappings.json"), Path.of("config/official-hours.json"));
        for (String id : new String[]{"568711784", "10405648", "8043295", "27495541",
                "27558021", "1490573702", "9290049", "1479985456"}) {
            assertEquals("KEEP_UNKNOWN", lookup.lookup(id, "culture", LocalDate.of(2026, 12, 2)).decision());
            assertEquals(UNKNOWN, OpeningHoursChecker.checkOfficial(facility(id),
                LocalDateTime.parse("2026-12-02T12:00"), LocalDateTime.parse("2026-12-02T13:00")));
        }
        assertEquals("CHECK_HOURS", lookup.lookup("18619553", "history", LocalDate.of(2026, 12, 2)).decision());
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
