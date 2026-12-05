# 코스픽 (CoursePick)

안국역 일대에서 방문 날짜, 이용 시간, 이동수단, 선호 테마를 입력하면 **그 시간에 실제로 영업하는 장소로 짠 하루 코스**를 1~3개 추천하는 모바일 앱입니다.

고급모바일프로그래밍 C분반(박필준 교수) 팀 프로젝트입니다.

## 무엇을 하나

1. 출발 지점(안국역, 경복궁역, 종각역, 광화문역), 날짜, 출발·종료 시각, 이동수단, 테마(카페, 맛집, 산책, 쇼핑, 역사, 전시·문화 중 1~3개)를 고릅니다. 동행 유형, 인원, 연령대, 도보 최소화는 선택 항목입니다.
2. 서버가 카카오에서 주변 후보를 모으고, 구글 영업시간, 공식 운영시간, 팀이 직접 조사한 운영시간으로 **방문 시각에 영업하는지** 확인합니다.
3. 동행·연령대 규칙(가족·10대는 술집 제외, 도보 최소화는 구간 10분 이하 등)과 식사 시간대를 반영해 코스를 짜고, 카카오 길찾기로 이동 시간을 확인합니다.
4. Gemini가 후보 코스 중 3개를 고르고 추천 이유를 씁니다. Gemini를 쓸 수 없으면 규칙 기반 순서로 보여 줍니다.
5. 앱에서 코스별 방문 순서와 시각, 장소 상세(주소, 방문일 운영정보와 출처, 별점), 지도와 구간별 카카오맵 길찾기를 볼 수 있고, 코스를 카카오톡 등으로 공유할 수 있습니다.

## 구조

| 폴더 | 내용 | 기술 |
|---|---|---|
| `mobile/` | 앱 | React Native, Expo SDK 58, TypeScript, Expo Router, Zustand |
| `server/` | 추천 서버 | Java 17~24, Spring Boot 3.5, Gradle 8.14.3 (DB 없음, 설정은 `server/config/*.json`) |
| `docs/` | 시나리오, 검증, 장소 데이터 조사, 설정 대조 기록 | |

외부 API: 카카오 로컬·길찾기, Google Places API (New), Gemini (gemini-3.5-flash-lite)

## 실행 방법

### 1. 서버

```powershell
cd server
$env:KAKAO_REST_API_KEY="카카오_키"
$env:GOOGLE_PLACES_API_KEY="구글_장소_키"
$env:GEMINI_API_KEY="제미나이_키"   # 없어도 실행됨(규칙 기반 추천)
.\gradlew.bat bootRun
```

`http://localhost:8080/health`에서 `status: ok`가 나오면 정상입니다. 카카오 키가 없으면 `/recommend`는 화면 개발용 고정 응답을 돌려줍니다. 자세한 내용은 [server/README.md](server/README.md)에 있습니다.

### 2. 앱

`mobile/.env.local`에 서버 주소를 넣습니다.

```
EXPO_PUBLIC_USE_MOCK=false
EXPO_PUBLIC_API_URL=http://10.0.2.2:8080
```

- 안드로이드 에뮬레이터는 `10.0.2.2`, 실제 휴대폰은 서버 PC의 IP(같은 와이파이)를 씁니다.
- `EXPO_PUBLIC_USE_MOCK`이 `false`가 아니면 앱 안의 목데이터로 동작합니다.

```powershell
cd mobile
npm ci
npx expo start -c
```

자세한 내용은 [mobile/README.md](mobile/README.md)에 있습니다.

### 키 관리

API 키는 환경변수나 로컬 설정 파일(`.env.local`, git 제외)로만 넣습니다. 저장소와 단톡방에 올리지 않습니다.

## 문서

| 문서 | 내용 |
|---|---|
| [server/API.md](server/API.md) | 요청·응답 형식, 오류 코드, 추천 흐름 |
| [server/진행현황.md](server/진행현황.md) | 서버 구현 현황과 팀 결정 기록 |
| [docs/scenarios.md](docs/scenarios.md) | 시연 시나리오 3개, 시연 결과, 검증 체크리스트(T01~T14) |
| [docs/config-check.md](docs/config-check.md) | 설정 파일(`coursepick.json`) 항목별 현재 값 |
| [docs/limitations.md](docs/limitations.md) | 알려진 한계와 향후 개선 |
| [docs/place-data/](docs/place-data/) | 장소 매칭 검토, 운영시간 조사 |
| [docs/evaluation/](docs/evaluation/) | 매칭·영업시간 평가 표본과 측정 결과 |

## 팀

| 이름 | 역할 |
|---|---|
| 박태성 | PM, 문서, 추천 규칙 |
| 이진현 | 앱 |
| 임종욱 | 서버, AI 연동 |
| 김정환 | 장소 데이터 |
