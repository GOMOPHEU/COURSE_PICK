#!/usr/bin/env python3
"""Generate an offline review inventory; never calls place APIs or changes IDs."""
import json
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def render():
    mappings = json.loads((ROOT / 'server/config/place-mappings.json').read_text())['mappings']
    facilities = json.loads((ROOT / 'server/config/official-hours.json').read_text())['facilities']
    official = {row['kakaoId']: row for row in facilities}
    assert len(official) == len(facilities), 'Duplicate official IDs'
    assert len({row['kakaoId'] for row in mappings}) == len(mappings), 'Duplicate mapping IDs'
    counts = Counter(row['status'] for row in mappings)
    rows = ['# 장소 매칭 검토 목록', '',
            '저장된 서버 JSON 기준 오프라인 점검. 후보의 실제 동일 장소 여부를 재조회하거나 수동 확정한 결과는 아니다.', '',
            f"전체 {len(mappings)}곳: matched {counts['matched']}, review {counts['review']}, unmatched {counts['unmatched']}.", '',
            '미매칭 19곳 중 역사·문화·산책이 11곳이며, 나머지는 음식점·카페 4곳과 쇼핑 4곳이다. 공식 시간 수동 입력은 Google 매칭 상태를 바꾸지 않는다.', '',
            '| 카카오 ID | 테마 | 저장 상태 | 후보 수 | 서버 공식정보 | 검토 사항 |',
            '|---|---|---|---:|---|---|']
    for row in mappings:
        if row['status'] not in ('review', 'unmatched'):
            continue
        facility = official.get(row['kakaoId'], {})
        n = len(row.get('candidatePlaceIds', []))
        action = '이름·주소·지점·시설 범위 확인 후 확정'
        if row['status'] == 'review' and n == 1:
            action = '서버 단일 후보 허용 옵션 영향 대상; 동일 건물의 다른 시설 주의'
        elif row['status'] == 'unmatched':
            action = '타당한 Google 후보 미확정; 폐업으로 해석 금지'
        if facility.get('verificationStatus') == 'verified':
            action += '; 서버는 공식 시간 우선 적용'
        rows.append(f"| [{row['kakaoId']}](https://place.map.kakao.com/{row['kakaoId']}) | {', '.join(row['themes'])} | {row['status']} | {n} | {facility.get('verificationStatus', '없음')} | {action} |")
    rows += ['', '후보 Google ID는 `server/config/place-mappings.json`의 동일 카카오 ID에서 확인한다.', '']
    return '\n'.join(rows)


if __name__ == '__main__':
    target = ROOT / 'docs/place-data/matching-review.md'
    target.write_text(render())
    print(target.relative_to(ROOT))
