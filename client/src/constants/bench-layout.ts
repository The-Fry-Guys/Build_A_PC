import { StyleSheet } from 'react-native';
import { bench } from './parts-bench';

export const benchLayout = StyleSheet.create({
  screen: { flex: 1, minHeight: 0, backgroundColor: bench.canvas },
  frame: { width: '100%', maxWidth: bench.contentWidth, alignSelf: 'center', padding: 16, gap: 12 },
  title: { color: bench.ink, fontSize: 29, lineHeight: 34, letterSpacing: -0.7, fontWeight: '800' },
  subtitle: { color: bench.ink, fontSize: 17, fontWeight: '800' },
  muted: { color: bench.muted, fontSize: 14, lineHeight: 20 },
  text: { color: bench.ink, fontSize: 14, lineHeight: 20 },
  panel: { padding: 14, gap: 10, backgroundColor: bench.surface, borderColor: bench.line, borderWidth: 1, borderRadius: 8 },
  input: { color: bench.ink, backgroundColor: bench.surface, borderColor: bench.line, borderWidth: 1, borderRadius: 6, minHeight: 44, paddingHorizontal: 12, paddingVertical: 8, fontSize: 16 },
  link: { color: bench.cobalt, fontWeight: '700', textDecorationLine: 'underline', fontSize: 14 },
  error: { color: bench.danger, fontSize: 14, lineHeight: 20 },
});
