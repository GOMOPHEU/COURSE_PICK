import { useEffect, useState } from 'react';
import { ActivityIndicator, Image, StyleSheet, Text } from 'react-native';

import { getPlaceDetails } from './api';
import { themes, type Place } from './contracts';
import { visitDateLabel } from './schedule';
import { SeoulIllustration } from './seoul-illustration';
import { Card, colors, Copy, ErrorText, Heading } from './ui';

const unknownHours = '운영시간을 확인하지 못했어요. 방문 전 시설 홈페이지에서 운영시간과 휴관일을 확인해 주세요.';
const operatingStatus = { confirmed: '영업 확인', official: '공식 안내 기준', manual_research: '직접 조사', unknown: unknownHours };
const hoursSourceLabel = { official: '공식 안내', manual_research: '직접 조사', google: 'Google Maps' };

export function PlaceDetails({ place, date, demo }: { place: Place; date: string; demo: boolean }) {
  const [details, setDetails] = useState<Awaited<ReturnType<typeof getPlaceDetails>> | null>(null);
  const [photoFailed, setPhotoFailed] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (demo) return;
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort('timeout'), 15000);
    let active = true;

    getPlaceDetails(place, date, controller.signal)
      .then(value => { if (active) setDetails(value); })
      .catch(cause => {
        if (!active) return;
        setError(controller.signal.aborted ? '장소 상세 응답이 지연됐어요.'
          : cause instanceof Error ? cause.message : '장소 상세 정보를 불러오지 못했어요.');
      })
      .finally(() => clearTimeout(timeout));

    return () => {
      active = false;
      clearTimeout(timeout);
      controller.abort();
    };
  }, [place, date, demo]);

  const address = place.address?.trim() || details?.address?.trim();
  const openCheck = details?.openCheck;
  const hoursUnconfirmed = openCheck === 'UNKNOWN' ? !details?.openingHours : !openCheck && place.openStatus === 'unknown';

  return (
    <>
      {details?.photoUrl && !photoFailed ? <Image source={{ uri: details.photoUrl }} accessibilityLabel="장소 사진"
        style={styles.photo} onError={() => setPhotoFailed(true)} /> : <SeoulIllustration theme={place.theme} />}
      <Text style={styles.title} accessibilityRole="header">{place.name}</Text>
      <Copy>{themes[place.theme]}</Copy>
      {demo && <Copy>시연용 장소 · 실제 사진과 주소는 미확인</Copy>}
      {!demo && (address || details || error) && <Copy>{address ? '주소 (카카오) · ' + address : '주소 미확인'}</Copy>}
      {error && <ErrorText message={error} />}
      {!demo && !details && !error && <ActivityIndicator color={colors.primary} accessibilityLabel="장소 상세 불러오는 중" />}
      <Card style={styles.hours}>
        <Heading>{visitDateLabel(date)} 운영정보</Heading>
        {!openCheck && <Copy>{operatingStatus[place.openStatus]}</Copy>}
        {openCheck && !details?.openingHours && (details?.hoursSource === 'manual_research' || (!details?.hoursSource && place.openStatus === 'manual_research')) && <Copy>직접 조사</Copy>}
        {openCheck === 'OPEN' && <Copy>방문 예정 시간에 영업 중이에요.</Copy>}
        {openCheck === 'CLOSED' && <ErrorText message="방문 예정 시간에 이용할 수 없어요." />}
        {openCheck === 'UNKNOWN' && <Copy>{hoursUnconfirmed ? unknownHours : '방문 예정 시간의 영업 여부를 확인할 수 없어요.'}</Copy>}
        {details?.openingHours && details.hoursSource && (
          <Copy>영업시간 {details.hoursSource === 'google' ? visitDayHours(details.openingHours, date) : details.openingHours}
            {' · '}{hoursSourceLabel[details.hoursSource]}</Copy>
        )}
        {!demo && !hoursUnconfirmed && <Copy>영업시간과 휴무일은 바뀔 수 있어요. 방문 전에 장소의 공식 안내를 확인해 주세요.</Copy>}
      </Card>
      {details?.rating !== undefined && <Copy>별점 {details.rating.toFixed(1)} · Google Maps</Copy>}
    </>
  );
}

const weekdayNames = ['일요일', '월요일', '화요일', '수요일', '목요일', '금요일', '토요일'];

// 구글 영업시간("월요일: … / 화요일: …")에서 방문 요일 한 줄만 고른다. 못 찾으면 전체를 그대로 보여 준다.
function visitDayHours(hours: string, date: string) {
  const day = new Date(date + 'T00:00:00Z').getUTCDay();
  if (Number.isNaN(day)) return hours;
  const prefix = weekdayNames[day] + ':';
  const line = hours.split(' / ').map(part => part.trim()).find(part => part.startsWith(prefix));
  return line ? line.slice(prefix.length).trim() || hours : hours;
}

const styles = StyleSheet.create({
  photo: { width: '100%', aspectRatio: 1.9, borderRadius: 12 },
  title: { color: colors.text, fontSize: 25, fontWeight: '800' },
  hours: { backgroundColor: colors.sand },
});
