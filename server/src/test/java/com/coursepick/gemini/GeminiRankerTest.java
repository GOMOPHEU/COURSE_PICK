package com.coursepick.gemini;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.coursepick.assemble.CourseAssembler.Input;
import com.coursepick.config.CoursepickSettings;
import com.coursepick.dto.RecommendResponse.Course;
import com.coursepick.dto.RecommendResponse.Leg;
import com.coursepick.dto.RecommendResponse.Place;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

class GeminiRankerTest {

    private GeminiClient client;
    private GeminiRanker ranker;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        CoursepickSettings settings = new CoursepickSettings(
                new ObjectMapper().readTree("{\"gemini\": {\"enabled\": true, \"candidateCourses\": 5}, "
                        + "\"mealWindows\": {\"lunch\": {\"from\": \"11:00\", \"latestStart\": \"13:30\"}}}"));
        client = mock(GeminiClient.class);
        ObjectProvider<GeminiClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        ranker = new GeminiRanker(provider, settings);
    }

    private Course course(String id) {
        Place place = new Place(1, "k" + id, "장소" + id, "walk", 37.57, 126.98, "14:00", 60, "confirmed");
        return new Course(id, "basic", List.of(place), List.of(), 120, "16:00", "relaxed", "기본", List.of());
    }

    private Input input() {
        return new Input(LocalDate.parse("2026-11-28"), 840, 1080, 37.57, 126.98, List.of("walk"), "family", null, null);
    }

    @Test
    void returnsChoicesInTheOrderGeminiPicked() {
        when(client.generate(any(), any())).thenReturn("""
                {"picks":[{"courseId":"c3","reason":"세 번째가 좋아요"},{"courseId":"c1","reason":"첫 번째도 좋아요"}]}
                """);

        GeminiRanker.Result result = ranker.rank(input(), List.of(course("c1"), course("c2"), course("c3")), 2);

        assertThat(result.choices()).extracting(GeminiRanker.Choice::index).containsExactly(2, 0);
        assertThat(result.choices().get(0).reason()).isEqualTo("세 번째가 좋아요");
    }

    @Test
    void ignoresUnknownAndDuplicateCourseIds() {
        when(client.generate(any(), any())).thenReturn("""
                {"picks":[{"courseId":"zzz","reason":"x"},{"courseId":"c2","reason":"둘째"},{"courseId":"c2","reason":"또"}]}
                """);

        GeminiRanker.Result result = ranker.rank(input(), List.of(course("c1"), course("c2")), 2);

        assertThat(result.choices()).extracting(GeminiRanker.Choice::index).containsExactly(1);
    }

    @Test
    void dropsReasonsThatClaimAThemeTheCourseIsMissing() {
        Place place = new Place(1, "k1", "대한민국역사박물관", "culture", 37.57, 126.98, "10:00", 60, "confirmed");
        Course missingHistory = new Course("c1", "basic", List.of(place), List.of(), 120, "12:00", "tight", "기본",
                List.of("역사: 후보 2곳 중 휴관일 1곳"));
        when(client.generate(any(), any())).thenReturn("""
                {"picks":[{"courseId":"c1","reason":"대한민국역사박물관에서 역사 테마를 즐기는 코스예요"}]}
                """);

        GeminiRanker.Result result = ranker.rank(input(), List.of(missingHistory, course("c2")), 1);

        assertThat(result.choices().get(0).reason()).isEmpty();
    }

    @Test
    void keepsReasonsThatOnlyMentionPlaceNamesContainingAThemeWord() {
        Place place = new Place(1, "k1", "대한민국역사박물관", "culture", 37.57, 126.98, "10:00", 60, "confirmed");
        Course missingHistory = new Course("c1", "basic", List.of(place), List.of(), 120, "12:00", "tight", "기본",
                List.of("역사: 후보 2곳 중 휴관일 1곳"));
        when(client.generate(any(), any())).thenReturn("""
                {"picks":[{"courseId":"c1","reason":"대한민국역사박물관을 둘러보는 코스예요"}]}
                """);

        GeminiRanker.Result result = ranker.rank(input(), List.of(missingHistory, course("c2")), 1);

        assertThat(result.choices().get(0).reason()).isEqualTo("대한민국역사박물관을 둘러보는 코스예요");
    }

    @Test
    void returnsNoChoicesWhenGeminiFails() {
        when(client.generate(any(), any())).thenThrow(new GeminiException("Gemini 응답 오류 503"));

        GeminiRanker.Result result = ranker.rank(input(), List.of(course("c1"), course("c2")), 2);

        assertThat(result.choices()).isEmpty();
        assertThat(result.notes()).anyMatch(n -> n.contains("503"));
    }

    private Course threePlaces() {
        List<Place> places = List.of(
                new Place(1, "k1", "운현궁", "history", 37.57, 126.98, "11:06", 30, "confirmed"),
                new Place(2, "k2", "모던김밥", "food", 37.57, 126.98, "11:40", 60, "confirmed"),
                new Place(3, "k3", "창덕궁", "history", 37.57, 126.98, "12:50", 90, "confirmed"));
        List<Leg> legs = List.of(
                new Leg("start", 1, "walk", 6), new Leg(1, 2, "walk", 4), new Leg(2, 3, "transit", 10));
        return new Course("c1", "basic", places, legs, 230, "14:20", "relaxed", "기본", List.of());
    }

    @Test
    void sendsLegMinutesMealWindowAndCompanionAsEvidence() {
        when(client.generate(any(), any())).thenReturn("{\"picks\":[]}");

        ranker.rank(input(), List.of(threePlaces(), course("c2")), 1);

        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(client).generate(prompt.capture(), any());
        assertThat(prompt.getValue())
                .contains("\"직전이동\":\"도보 4분\"")
                .contains("\"식사시간대\":\"점심\"")
                .contains("점심 시간에 맞춘 식사: 모던김밥")
                .contains("\"동행\":\"가족\"")
                .contains("가장 긴 이동 10분")
                .contains("\"시간여유\":\"여유\"")
                .doesNotContain("\"시간여유\":\"빠듯\"");
    }

    @Test
    void dropsReasonsThatListMoreThanTwoPlaceNames() {
        when(client.generate(any(), any())).thenReturn("""
                {"picks":[{"courseId":"c1","reason":"운현궁과 모던김밥, 창덕궁을 둘러보는 코스예요"}]}
                """);

        GeminiRanker.Result result = ranker.rank(input(), List.of(threePlaces(), course("c2")), 1);

        assertThat(result.choices().get(0).reason()).isEmpty();
        assertThat(result.notes()).anyMatch(n -> n.contains("3개 나열"));
    }

    @Test
    void dropsReasonsWithListingWords() {
        when(client.generate(any(), any())).thenReturn("""
                {"picks":[{"courseId":"c1","reason":"운현궁을 경유하며 산책하는 코스예요"}]}
                """);

        GeminiRanker.Result result = ranker.rank(input(), List.of(threePlaces(), course("c2")), 1);

        assertThat(result.choices().get(0).reason()).isEmpty();
    }

    @Test
    void dropsReasonsNotInHaeyoStyle() {
        when(client.generate(any(), any())).thenReturn("""
                {"picks":[{"courseId":"c1","reason":"이동이 짧아 걷는 부담이 적은 코스입니다."}]}
                """);

        GeminiRanker.Result result = ranker.rank(input(), List.of(threePlaces(), course("c2")), 1);

        assertThat(result.choices().get(0).reason()).isEmpty();
    }

    @Test
    void keepsReasonsThatGiveEvidenceInHaeyoStyle() {
        String reason = "이동이 모두 10분 안쪽이라 걷는 부담이 적고, 점심 시간에 맞춰 모던김밥에 들러요.";
        when(client.generate(any(), any())).thenReturn("{\"picks\":[{\"courseId\":\"c1\",\"reason\":\"" + reason + "\"}]}");

        GeminiRanker.Result result = ranker.rank(input(), List.of(threePlaces(), course("c2")), 1);

        assertThat(result.choices().get(0).reason()).isEqualTo(reason);
    }

    @Test
    void dropsReasonsThatSayTight() {
        when(client.generate(any(), any())).thenReturn("""
                {"picks":[{"courseId":"c1","reason":"일정이 빠듯하지만 창덕궁을 넉넉히 둘러봐요"}]}
                """);

        GeminiRanker.Result result = ranker.rank(input(), List.of(threePlaces(), course("c2")), 1);

        assertThat(result.choices().get(0).reason()).isEmpty();
    }
}
