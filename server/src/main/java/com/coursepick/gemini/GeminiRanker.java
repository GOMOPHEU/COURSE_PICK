package com.coursepick.gemini;

import com.coursepick.assemble.CourseAssembler.Input;
import com.coursepick.config.CoursepickSettings;
import com.coursepick.dto.RecommendResponse.Course;
import com.coursepick.dto.RecommendResponse.Leg;
import com.coursepick.dto.RecommendResponse.Place;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class GeminiRanker {

    public record Choice(int index, String reason) {
    }

    public record Result(List<Choice> choices, List<String> notes) {
    }

    private static final int MAX_REASON_LENGTH = 120;
    private static final int MAX_PLACE_NAMES = 2;
    private static final List<String> LISTING_WORDS = List.of("경유", "거쳐", "차례로", "순서대로", "→");
    private static final Map<String, String> COMPANIONS = Map.of(
            "solo", "혼자", "friends", "친구", "family", "가족", "couple", "연인");
    private static final Map<String, String> AGE_GROUPS = Map.of(
            "10s", "10대", "20s", "20대", "30s", "30대", "40s", "40대", "50plus", "50대 이상");
    private static final Map<String, String> THEMES = Map.of(
            "cafe", "카페", "food", "맛집", "walk", "산책", "shopping", "쇼핑", "history", "역사", "culture", "전시·문화");

    private static final String SCHEMA = """
            {"type":"OBJECT","properties":{"picks":{"type":"ARRAY","items":{"type":"OBJECT","properties":{
            "courseId":{"type":"STRING"},"reason":{"type":"STRING"}},"required":["courseId","reason"]}}},
            "required":["picks"]}
            """;

    private final ObjectProvider<GeminiClient> clientProvider;
    private final CoursepickSettings settings;
    private final ObjectMapper json = new ObjectMapper();

    public GeminiRanker(ObjectProvider<GeminiClient> clientProvider, CoursepickSettings settings) {
        this.clientProvider = clientProvider;
        this.settings = settings;
    }

    public boolean available() {
        return clientProvider.getIfAvailable() != null
                && settings.root().path("gemini").path("enabled").asBoolean(false);
    }

    public int candidateCourses() {
        return settings.root().path("gemini").path("candidateCourses").asInt(5);
    }

    public Result rank(Input in, List<Course> courses, int count) {
        List<Choice> choices = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        GeminiClient client = clientProvider.getIfAvailable();
        if (client == null) {
            return new Result(choices, notes);
        }
        JsonNode response;
        try {
            response = json.readTree(client.generate(prompt(in, courses, count), json.readTree(SCHEMA)));
        } catch (Exception e) {
            notes.add("제미나이 호출 실패: " + e.getMessage());
            return new Result(choices, notes);
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode pick : response.path("picks")) {
            if (choices.size() >= count) {
                break;
            }
            String id = pick.path("courseId").asText("");
            int index = indexOf(courses, id);
            if (index < 0 || !seen.add(id)) {
                notes.add("제미나이가 없는 코스(" + id + ")를 골랐어요");
                continue;
            }
            String reason = pick.path("reason").asText("").strip();
            if (reason.length() > MAX_REASON_LENGTH) {
                reason = reason.substring(0, MAX_REASON_LENGTH);
            }
            if (claimsMissingTheme(reason, courses.get(index))) {
                notes.add("코스 " + id + "의 추천 이유가 빠진 테마를 언급해 기본 문장으로 바꿨어요");
                reason = "";
            }
            String styleProblem = styleProblem(reason, courses.get(index));
            if (styleProblem != null) {
                notes.add("코스 " + id + "의 추천 이유가 " + styleProblem + " 기본 문장으로 바꿨어요");
                reason = "";
            }
            choices.add(new Choice(index, reason));
        }
        if (choices.isEmpty()) {
            notes.add("제미나이가 코스를 고르지 못해 기본 순서를 썼어요");
        } else {
            notes.add("제미나이가 코스 " + courses.size() + "개 중 " + choices.size() + "개를 골랐어요");
        }
        return new Result(choices, notes);
    }

    private boolean claimsMissingTheme(String reason, Course course) {
        String text = reason;
        for (Place p : course.places()) {
            text = text.replace(p.name(), "");
        }
        for (String note : course.notes()) {
            int colon = note.indexOf(':');
            if (colon > 0 && text.contains(note.substring(0, colon).strip())) {
                return true;
            }
        }
        return false;
    }

    private String styleProblem(String reason, Course course) {
        if (reason.isEmpty()) {
            return null;
        }
        long names = course.places().stream().map(Place::name).distinct().filter(reason::contains).count();
        if (names > MAX_PLACE_NAMES) {
            return "장소 이름을 " + names + "개 나열해";
        }
        for (String word : LISTING_WORDS) {
            if (reason.contains(word)) {
                return "나열 표현(" + word + ")을 써서";
            }
        }
        if (reason.contains("빠듯")) {
            return "'빠듯' 표현을 써서";
        }
        String end = reason.replaceAll("[.!\\s]+$", "");
        if (!end.endsWith("요")) {
            return "해요체가 아니라서";
        }
        return null;
    }

    private int indexOf(List<Course> courses, String id) {
        for (int i = 0; i < courses.size(); i++) {
            if (courses.get(i).courseId().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private String prompt(Input in, List<Course> courses, int count) throws Exception {
        ObjectNode data = json.createObjectNode();
        data.put("출발시각", clock(in.startMin()));
        data.put("종료시각", clock(in.endMin()));
        data.put("동행", COMPANIONS.getOrDefault(nullToEmpty(in.companion()), "정보 없음"));
        data.put("연령대", AGE_GROUPS.getOrDefault(nullToEmpty(in.ageGroup()), "정보 없음"));
        data.put("이동선호", "minimizeWalking".equals(in.mobility()) ? "걷는 거리를 줄이고 싶어함" : "없음");
        ArrayNode chosen = data.putArray("선택테마");
        for (String theme : in.themes()) {
            chosen.add(THEMES.getOrDefault(theme, theme));
        }
        ArrayNode list = data.putArray("코스");
        for (Course course : courses) {
            list.add(courseNode(course));
        }
        StringBuilder text = new StringBuilder();
        text.append("서울 도심 당일 여행 코스를 추천하는 도우미야. 아래 코스들은 이미 서버가 규칙을 검증한 완성본이다. ")
                .append("코스를 고치지 말고, 사용자 조건에 가장 잘 맞는 코스를 ").append(count).append("개 골라 좋은 순서대로 나열해줘.\n");
        text.append("고르는 기준: 선택테마가 잘 반영됐는지, 동행·연령대·이동선호에 어울리는지, 이동이 짧고 흐름이 자연스러운지, ")
                .append("식사가 식사 시간대에 들어가는지, 시간을 알차게 쓰는지, 고른 코스끼리 구성이 다양한지.\n\n");
        text.append("reason 작성 규칙:\n")
                .append("1. 사용자에게 보여줄 추천 이유를 한국어 한 문장, 70자 안팎으로 쓴다.\n")
                .append("2. 왜 이 사용자에게 좋은지 근거를 하나 이상 든다. 근거는 코스의 근거 항목, 구간 이동 시간, ")
                .append("식사시간대, 동행·이동선호에서만 가져온다.\n")
                .append("3. 장소 이름은 최대 2개까지만 쓴다. 근거와 관련된 장소만 고른다.\n")
                .append("4. 장소를 방문 순서대로 늘어놓지 않는다. '~를 경유하며', '~를 거쳐', 'A, B, C를 차례로' 같은 나열 표현은 쓰지 않는다.\n")
                .append("5. 문장은 해요체로 끝낸다(예: ~해요, ~들러요, ~좋아요). 반말이나 '~습니다'는 쓰지 않는다.\n")
                .append("   시간이 꽉 찬 코스는 '빠듯'이 아니라 '알찬 일정'으로 표현한다.\n")
                .append("6. 데이터에 없는 사실(분위기, 가격, 메뉴, 혼잡도 등)은 지어내지 않는다.\n")
                .append("7. 코스의 빠진선택테마에 적힌 테마는 그 코스에 없으니 포함한다고 쓰지 않는다. ")
                .append("장소의 테마는 데이터의 테마 값만 따르고 이름에서 추측하지 않는다.\n\n");
        text.append("좋은 예: \"이동이 모두 10분 안쪽이라 걷는 부담이 적고, 점심 시간에 맞춰 모던김밥에 들러요.\"\n");
        text.append("나쁜 예: \"운현궁, 텐퍼센트커피, 창덕궁을 경유하며 역사와 카페를 즐기는 코스입니다.\"\n\n");
        text.append("데이터:\n").append(json.writeValueAsString(data));
        return text.toString();
    }

    private ObjectNode courseNode(Course course) {
        ObjectNode node = json.createObjectNode();
        node.put("courseId", course.courseId());
        node.put("총소요분", course.totalMinutes());
        node.put("종료", course.endAt());
        node.put("시간여유", "relaxed".equals(course.fit()) ? "여유" : "알찬");
        int longest = 0;
        int walkTotal = 0;
        ArrayNode places = node.putArray("장소");
        for (Place p : course.places()) {
            ObjectNode place = places.addObject();
            place.put("이름", p.name());
            place.put("테마", THEMES.getOrDefault(p.theme(), p.theme()));
            place.put("도착", p.arriveAt());
            place.put("체류분", p.stayMinutes());
            Leg leg = legTo(course, p.order());
            if (leg != null) {
                place.put("직전이동", ("transit".equals(leg.mode()) ? "대중교통 " : "도보 ") + leg.minutes() + "분");
                longest = Math.max(longest, leg.minutes());
                if (!"transit".equals(leg.mode())) {
                    walkTotal += leg.minutes();
                }
            }
            String meal = mealWindow(p);
            if (meal != null) {
                place.put("식사시간대", meal);
            }
        }
        ArrayNode facts = node.putArray("근거");
        if (!course.legs().isEmpty()) {
            facts.add("가장 긴 이동 " + longest + "분");
            facts.add("도보 이동 합계 " + walkTotal + "분");
        }
        for (Place p : course.places()) {
            String meal = mealWindow(p);
            if (meal != null) {
                facts.add(meal + " 시간에 맞춘 식사: " + p.name());
            }
        }
        long confirmed = course.places().stream().filter(p -> "confirmed".equals(p.openStatus())).count();
        if (confirmed == course.places().size()) {
            facts.add("모든 장소가 방문 시간에 영업 중으로 확인됨");
        }
        ArrayNode missing = node.putArray("빠진선택테마");
        for (String note : course.notes()) {
            missing.add(note);
        }
        return node;
    }

    private Leg legTo(Course course, int order) {
        for (Leg leg : course.legs()) {
            if (leg.to() instanceof Number n && n.intValue() == order) {
                return leg;
            }
        }
        return null;
    }

    private String mealWindow(Place p) {
        if (!"food".equals(p.theme())) {
            return null;
        }
        int arrive = minutesOf(p.arriveAt());
        JsonNode windows = settings.root().path("mealWindows");
        for (Map.Entry<String, String> meal : Map.of("lunch", "점심", "dinner", "저녁").entrySet()) {
            JsonNode w = windows.path(meal.getKey());
            int from = minutesOf(w.path("from").asText(""));
            int latest = minutesOf(w.path("latestStart").asText(""));
            if (from >= 0 && latest >= 0 && arrive >= from && arrive <= latest) {
                return meal.getValue();
            }
        }
        return null;
    }

    private int minutesOf(String clock) {
        if (clock == null || !clock.matches("\\d{1,2}:\\d{2}")) {
            return -1;
        }
        String[] parts = clock.split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String clock(int minutes) {
        return String.format("%02d:%02d", (minutes / 60) % 24, minutes % 60);
    }
}
