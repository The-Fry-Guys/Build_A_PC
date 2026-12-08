import { useState } from 'react';
import { StyleSheet, Text, TextInput, TouchableOpacity, View } from 'react-native';
import { bench } from '@/constants/parts-bench';

type PriceRange = { min: number; max: number };
type Props = {
  domainMin: number;
  domainMax: number;
  selectedMin: number | null;
  selectedMax: number | null;
  onApply: (range: PriceRange) => void;
};

/** Lets web users enter exact price bounds with a keyboard or touch. */
export default function PriceRangeFilter({ domainMin, domainMax, selectedMin, selectedMax, onApply }: Props) {
  const [min, setMin] = useState(String(selectedMin ?? domainMin));
  const [max, setMax] = useState(String(selectedMax ?? domainMax));
  const [error, setError] = useState('');

  const apply = () => {
    const lower = min.trim() === '' ? domainMin : Number(min);
    const upper = max.trim() === '' ? domainMax : Number(max);
    if (!Number.isFinite(lower) || !Number.isFinite(upper) || lower < 0 || upper < lower) {
      setError('Enter a nonnegative price range with the minimum first.');
      return;
    }
    setError('');
    onApply({ min: lower, max: upper });
  };

  const reset = () => {
    setMin(String(domainMin));
    setMax(String(domainMax));
    setError('');
    onApply({ min: domainMin, max: domainMax });
  };

  return (
    <View style={styles.panel}>
      <Text accessibilityRole="header" style={styles.heading}>Price range</Text>
      <View style={styles.fields}>
        <View style={styles.field}>
          <Text style={styles.label}>Min ($)</Text>
          <TextInput accessibilityLabel="Minimum price" inputMode="decimal" style={styles.input}
            value={min} onChangeText={setMin} onSubmitEditing={apply} />
        </View>
        <View style={styles.field}>
          <Text style={styles.label}>Max ($)</Text>
          <TextInput accessibilityLabel="Maximum price" inputMode="decimal" style={styles.input}
            value={max} onChangeText={setMax} onSubmitEditing={apply} />
        </View>
      </View>
      {error ? <Text accessibilityRole="alert" style={styles.error}>{error}</Text> : null}
      <View style={styles.fields}>
        <TouchableOpacity accessibilityRole="button" accessibilityLabel="Apply price range" style={styles.apply} onPress={apply}>
          <Text style={styles.applyText}>Apply</Text>
        </TouchableOpacity>
        <TouchableOpacity accessibilityRole="button" accessibilityLabel="Reset price range" style={styles.reset} onPress={reset}>
          <Text style={styles.resetText}>Reset</Text>
        </TouchableOpacity>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  panel: { gap: 8 },
  heading: { color: bench.ink, fontSize: 15, fontWeight: '700' },
  label: { color: bench.muted, fontSize: 12, fontWeight: '600' },
  fields: { flexDirection: 'row', gap: 8 },
  field: { flex: 1, minWidth: 0, gap: 4 },
  input: { width: '100%', minWidth: 0, minHeight: 40, borderWidth: 1, borderColor: bench.line, borderRadius: 6, paddingHorizontal: 8, color: bench.ink, backgroundColor: bench.surface, fontVariant: ['tabular-nums'] },
  apply: { backgroundColor: bench.cobalt, minHeight: 40, justifyContent: 'center', paddingHorizontal: 12, borderRadius: 6 },
  applyText: { color: bench.surface, fontWeight: '700' },
  reset: { paddingHorizontal: 8, minHeight: 40, justifyContent: 'center' },
  resetText: { color: bench.cobalt, fontWeight: '600' },
  error: { color: bench.danger, fontSize: 13 },
});
