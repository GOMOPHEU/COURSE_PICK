package com.coursepick.places;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class OfficialHoursTextTest {

    private JsonNode facility(String id) throws Exception {
        for (JsonNode row : new ObjectMapper().readTree(Path.of("config/official-hours.json").toFile()).path("facilities")) {
            if (row.path("kakaoId").asText().equals(id)) {
                return row;
            }
        }
        throw new AssertionError("Missing facility " + id);
    }

    @Test
    void palaceShowsVisitDayHoursWithLastEntryAndClosedDay() throws Exception {
        assertThat(OfficialHoursText.describe(facility("10771162"), LocalDate.of(2026, 12, 8)))
                .isEqualTo("09:00~17:30 (입장 마감 16:30) · 월요일 휴궁");
    }

    @Test
    void closedVisitDayStillShowsUsualHours() throws Exception {
        assertThat(OfficialHoursText.describe(facility("18619553"), LocalDate.of(2026, 12, 8)))
                .isEqualTo("방문일 휴궁 · 평소 09:00~17:00 (입장 마감 16:00) · 화요일 휴궁");
    }

    @Test
    void exceptionDateIsClosed() throws Exception {
        assertThat(OfficialHoursText.describe(facility("1353140836"), LocalDate.of(2027, 1, 1)))
                .isEqualTo("방문일 휴관 · 평소 09:00~18:00 (입장 마감 17:30) · 월요일 휴관");
    }

    @Test
    void allDayParkIsAlwaysOpenWithoutTeamMemo() throws Exception {
        String text = OfficialHoursText.describe(facility("919042739"), LocalDate.of(2026, 12, 8));
        assertThat(text).isEqualTo("상시 개방");
        assertThat(text).doesNotContain("팀 결정");
    }

    @Test
    void weekdayAndSundayHoursDiffer() throws Exception {
        JsonNode gallery = facility("12447481");
        assertThat(OfficialHoursText.describe(gallery, LocalDate.of(2026, 12, 6))).isEqualTo("10:00~17:00");
        assertThat(OfficialHoursText.describe(gallery, LocalDate.of(2026, 12, 7))).isEqualTo("10:00~18:00");
    }

    @Test
    void noVerifiedFacilityProducesMemoText() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 8);
        for (JsonNode row : new ObjectMapper().readTree(Path.of("config/official-hours.json").toFile()).path("facilities")) {
            if (!"verified".equals(row.path("verificationStatus").asText()) || !row.hasNonNull("hours")) {
                continue;
            }
            for (int i = 0; i < 7; i++) {
                String text = OfficialHoursText.describe(row, date.plusDays(i));
                assertThat(text).isNotBlank().doesNotContain("팀 결정").doesNotContain("2026-");
            }
        }
    }
}
