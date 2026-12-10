import { Pressable, StyleSheet, Text, View } from 'react-native';
import { bench } from '@/constants/parts-bench';

export default function ReviewRating({ value, onChange }: { value: number | null; onChange: (rating: number) => void }) {
  return (
    <View style={styles.group} accessibilityRole="radiogroup" accessibilityLabel="Rating (1–10)">
      <Text style={styles.label}>Rating (1–10)</Text>
      <View style={styles.options}>
        {Array.from({ length: 10 }, (_, index) => index + 1).map(rating => (
          <Pressable key={rating} accessibilityRole="radio" accessibilityLabel={`${rating} out of 10`}
            accessibilityState={{ checked: value === rating }} style={[styles.option, value === rating && styles.selected]}
            onPress={() => onChange(rating)}>
            <Text style={[styles.label, value === rating && styles.selectedText]}>{rating}</Text>
          </Pressable>
        ))}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  group: { gap: 6 },
  options: { flexDirection: 'row', flexWrap: 'wrap', gap: 6 },
  option: { minHeight: 44, minWidth: 44, borderWidth: 1, borderColor: bench.line, alignItems: 'center', justifyContent: 'center', borderRadius: 6 },
  selected: { backgroundColor: bench.cobalt, borderColor: bench.cobalt },
  label: { color: bench.ink, fontWeight: '700' },
  selectedText: { color: bench.surface },
});
