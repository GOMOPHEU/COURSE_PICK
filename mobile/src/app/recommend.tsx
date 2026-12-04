import { router } from 'expo-router';
import { useEffect, useRef, useState } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';

import { recommend, RecommendInputError } from '@/course/api';
import { ConditionSummary } from '@/course/course-summary';
import { SeoulIllustration } from '@/course/seoul-illustration';
import { validate } from '@/course/schedule';
import { useCourseStore } from '@/course/store';
import { Button, colors, Copy, ErrorText, Heading, Screen } from '@/course/ui';

const progressMessages = [
  '주변 장소를 찾고 있어요',
  '방문 시간에 영업하는지 확인하고 있어요',
  '이동 경로를 확인하고 코스를 고르고 있어요',
];

export default function Recommend() {
  const input = useCourseStore(state => state.request);
  const setResult = useCourseStore(state => state.setResult);
  const [error, setError] = useState<{ message: string; editConditions: boolean } | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [progressStage, setProgressStage] = useState(0);
  const cancelled = useRef(false);
  const invalid = validate(input);

  useEffect(() => {
    if (invalid) return;
    const controller = new AbortController();
    cancelled.current = false;
    let active = true;
    const timers = [10_000, 30_000].map((delay, index) => setTimeout(() => {
      if (active && !cancelled.current) setProgressStage(index + 1);
    }, delay));
    const clearTimers = () => timers.forEach(timer => clearTimeout(timer));
    recommend(input, controller.signal)
      .then(result => {
        if (!active || cancelled.current) return;
        setResult(result);
        router.replace('/courses');
      })
      .catch(cause => {
        if (!active || cancelled.current) return;
        setError({
          message: cause instanceof Error ? cause.message : '추천 요청을 완료할 수 없어요.',
          editConditions: cause instanceof RecommendInputError,
        });
      })
      .finally(clearTimers);
    return () => {
      active = false;
      clearTimers();
      controller.abort();
    };
  }, [input, setResult, attempt, invalid]);

  if (invalid || error) {
    return (
      <Screen title="추천을 진행할 수 없어요">
        <ErrorText message={invalid ?? error?.message ?? ''} />
        {!invalid && !error?.editConditions && <Button title="다시 시도" onPress={() => {
          setError(null);
          setProgressStage(0);
          setAttempt(value => value + 1);
        }} />}
        <Button title="조건 수정" secondary onPress={() => router.dismissTo('/survey')} />
      </Screen>
    );
  }

  return (
    <Screen style={styles.page}>
      <View style={styles.content}>
        <View style={styles.art}>
          <SeoulIllustration />
          <View style={styles.spinner}>
            <ActivityIndicator color={colors.primary} size="large" accessibilityLabel="추천 진행 중" />
          </View>
        </View>
      </View>
      <View style={styles.message}>
        <Heading>취향에 맞는 하루를 만들고 있어요</Heading>
        <Copy>{progressMessages[progressStage]}</Copy>
      </View>
      <ConditionSummary request={input} />
      <Button title="취소하고 조건 확인" secondary onPress={() => {
        cancelled.current = true;
        router.dismissTo('/confirm');
      }} />
    </Screen>
  );
}

const styles = StyleSheet.create({
  page: { justifyContent: 'center', gap: 20 },
  content: { alignItems: 'center' },
  art: { width: '86%', maxWidth: 360, justifyContent: 'center', alignItems: 'center' },
  spinner: { position: 'absolute', backgroundColor: colors.surface, borderRadius: 26, padding: 8 },
  message: { alignItems: 'center', gap: 6 },
});
