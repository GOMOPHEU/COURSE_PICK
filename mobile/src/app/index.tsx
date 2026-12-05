import { Image } from 'expo-image';
import { router } from 'expo-router';
import { ScrollView, StyleSheet, Text, View, useWindowDimensions } from 'react-native';
import { SafeAreaView, useSafeAreaInsets } from 'react-native-safe-area-context';

import { startPoints } from '@/course/contracts';
import { useCourseStore } from '@/course/store';
import { Button, colors } from '@/course/ui';

const maxWidth = 560;

const steps = [
  { title: '날짜와 시간, 취향을 골라요', detail: '테마 1~3개와 동행, 이동 수단까지' },
  { title: '그 시간에 문 연 곳만 남겨요', detail: '영업시간과 휴관일을 장소마다 확인해요' },
  { title: '순서까지 짠 코스를 받아요', detail: '이동 시간과 추천 이유를 함께 보여 줘요' },
];

export default function Home() {
  const reset = useCourseStore(state => state.reset);
  const insets = useSafeAreaInsets();
  const { width } = useWindowDimensions();
  const heroHeight = Math.min(Math.min(width, maxWidth) * 0.78, 330) + insets.top;
  const start = () => { reset(); router.navigate('/survey'); };

  return (
    <SafeAreaView edges={['bottom']} style={styles.page}>
      <ScrollView contentContainerStyle={styles.body} bounces={false}>
        <View style={[styles.hero, { height: heroHeight }]}>
          <Image source={require('../../assets/images/home-hero.jpg')} style={StyleSheet.absoluteFill}
            contentFit="cover" contentPosition="bottom" accessible={false} />
          <View style={[styles.brand, { top: insets.top + 18 }]}>
            <Image source={require('../../assets/images/logo-mark.png')} style={styles.logo} accessible={false} />
            <View style={styles.brandText}>
              <Text style={styles.brandName} accessibilityRole="header">코스픽</Text>
              <Text style={styles.brandLatin}>CoursePick</Text>
            </View>
          </View>
        </View>

        <View style={styles.content}>
          <View style={styles.intro}>
            <Text style={styles.headline} accessibilityRole="header">{'헛걸음 없는\n서울 반나절 코스'}</Text>
            <Text style={styles.lead}>가는 날, 가는 시간에 문 연 곳만 골라{'\n'}방문 순서까지 짜 드려요.</Text>
          </View>

          <View>
            {steps.map((step, index) => {
              const last = index === steps.length - 1;
              return (
                <View key={step.title} style={styles.step}>
                  <View style={styles.rail}>
                    <View style={[styles.stepNumber, last && styles.stepNumberLast]}>
                      <Text style={[styles.stepNumberText, last && styles.stepNumberTextLast]}>{index + 1}</Text>
                    </View>
                    {!last && (
                      <View style={styles.dots} accessible={false}>
                        <View style={styles.dot} /><View style={styles.dot} /><View style={styles.dot} />
                      </View>
                    )}
                  </View>
                  <View style={styles.stepText}>
                    <Text style={styles.stepTitle}>{step.title}</Text>
                    <Text style={styles.stepDetail}>{step.detail}</Text>
                  </View>
                </View>
              );
            })}
          </View>

          <View style={styles.action}>
            <Text style={styles.area}>{startPoints.map(point => point.name).join(' · ')}에서 출발할 수 있어요</Text>
            <Button title="원하는 코스 찾아 떠나기" arrow onPress={start} />
          </View>
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  page: { flex: 1, backgroundColor: colors.bg },
  body: { flexGrow: 1, width: '100%', maxWidth, alignSelf: 'center' },
  hero: { width: '100%', backgroundColor: colors.pale },
  brand: { position: 'absolute', left: 22, flexDirection: 'row', alignItems: 'center', gap: 10 },
  logo: { width: 48, height: 48, borderRadius: 12 },
  brandText: { gap: 2 },
  brandName: { color: colors.primary, fontSize: 34, lineHeight: 40, fontWeight: '900', letterSpacing: -1.4 },
  brandLatin: { color: '#4f8a75', fontSize: 13, lineHeight: 16, fontWeight: '700', letterSpacing: 0.2 },
  content: { flexGrow: 1, paddingHorizontal: 22, paddingBottom: 24, marginTop: -6, gap: 24 },
  intro: { gap: 10 },
  headline: { color: colors.text, fontSize: 32, lineHeight: 40, fontWeight: '800', letterSpacing: -1.2 },
  lead: { color: colors.muted, fontSize: 15, lineHeight: 23 },
  step: { flexDirection: 'row', gap: 14 },
  rail: { width: 28, alignItems: 'center' },
  stepNumber: { width: 28, height: 28, borderRadius: 14, backgroundColor: colors.pale, alignItems: 'center',
    justifyContent: 'center' },
  stepNumberLast: { backgroundColor: colors.primary },
  stepNumberText: { color: colors.primary, fontSize: 13, fontWeight: '800' },
  stepNumberTextLast: { color: colors.surface },
  dots: { flex: 1, minHeight: 26, paddingVertical: 4, alignItems: 'center', justifyContent: 'space-evenly' },
  dot: { width: 3, height: 3, borderRadius: 2, backgroundColor: '#9fc2b0' },
  stepText: { flex: 1, paddingTop: 3, paddingBottom: 16, gap: 2 },
  stepTitle: { color: colors.text, fontSize: 15, fontWeight: '700' },
  stepDetail: { color: colors.muted, fontSize: 13, lineHeight: 19 },
  action: { marginTop: 'auto', gap: 10 },
  area: { color: colors.muted, fontSize: 12 },
});
