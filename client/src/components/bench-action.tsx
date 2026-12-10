import { Pressable, StyleSheet, Text } from 'react-native';
import { bench } from '@/constants/parts-bench';

export default function BenchAction({ label, onPress, disabled = false, tone = 'primary' }: {
  label: string;
  onPress: () => void;
  disabled?: boolean;
  tone?: 'primary' | 'secondary' | 'danger';
}) {
  return (
    <Pressable accessibilityRole="button" disabled={disabled} onPress={onPress}
      style={({ pressed }) => [styles.button, styles[tone], (disabled || pressed) && styles.dimmed]}>
      <Text style={[styles.label, tone === 'secondary' && styles.secondaryText]}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: { minHeight: 44, justifyContent: 'center', alignItems: 'center', paddingHorizontal: 14, borderRadius: 6 },
  label: { color: bench.surface, fontSize: 14, fontWeight: '700' },
  primary: { backgroundColor: bench.cobalt },
  secondary: { backgroundColor: bench.cobaltTint },
  secondaryText: { color: bench.cobalt },
  danger: { backgroundColor: bench.danger },
  dimmed: { opacity: 0.65 },
});
