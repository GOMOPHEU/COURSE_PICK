import { Image } from 'expo-image';
import { StyleSheet } from 'react-native';

import type { Theme } from './contracts';

const defaultIllustration = require('../../assets/images/seoul-illustration.jpg');

const illustrations: Record<Theme, number> = {
  cafe: require('../../assets/images/place-theme-cafe.jpg'),
  food: require('../../assets/images/place-theme-food.jpg'),
  walk: require('../../assets/images/place-theme-walk.jpg'),
  shopping: require('../../assets/images/place-theme-shopping.jpg'),
  history: require('../../assets/images/place-theme-history.jpg'),
  culture: require('../../assets/images/place-theme-culture.jpg'),
};

export function SeoulIllustration({ theme }: { theme?: Theme }) {
  const source = theme ? illustrations[theme] : defaultIllustration;
  return <Image source={source} style={styles.image} contentFit="contain" />;
}

const styles = StyleSheet.create({
  image: { width: '100%', aspectRatio: 2, borderRadius: 12 },
});
