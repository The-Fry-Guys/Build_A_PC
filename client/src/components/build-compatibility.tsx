import { useState } from 'react';
import { Link, type Href } from 'expo-router';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useBuildCompatibility } from '@/hooks/use-build-compatibility';
import { useBuild } from '@/hooks/useBuild';

/** Explains server compatibility results, without blocking draft edits or saves. */
export default function BuildCompatibilityPanel({ compact = false }: { compact?: boolean }) {
  const result = useBuildCompatibility();
  const { selectedParts } = useBuild();
  const [details, setDetails] = useState(false);
  const name = (id: string) => selectedParts.find(part => part.part_id === id)?.name ?? id;
  const data = result.data;
  const heading = result.empty ? 'Add parts to check compatibility'
    : result.checking ? 'Checking compatibility…'
      : result.isError ? 'Compatibility unavailable'
        : data?.status === 'RED' ? '✕ Compatibility conflicts'
          : data?.status === 'YELLOW' ? '⚠ Compatibility warnings' : '✓ No detected conflicts';
  return <View style={[styles.panel, data && { borderColor: data.status === 'RED' ? '#b42318' : data.status === 'YELLOW' ? '#9a6700' : '#188038' }]}>
    <Text accessibilityRole="header" accessibilityLiveRegion="polite" style={styles.heading}>{heading}</Text>
    {result.isError && !result.checking && <View>
      <Text style={styles.error}>{result.error.message}</Text>
      <Pressable accessibilityRole="button" onPress={() => { void result.refetch(); }} style={styles.button}><Text style={styles.buttonText}>Retry compatibility</Text></Pressable>
    </View>}
    {compact ? <Link href={'/my-build' as Href} style={styles.link}>View compatibility details in My Build</Link> : <>
      {data?.checks.filter(check => check.outcome !== 'COMPATIBLE').map(check => <View key={check.code} style={[styles.check, check.outcome === 'INCOMPATIBLE' && check.impact === 'HARD_CONFLICT' && { borderLeftColor: '#b42318' }]}>
        <Text style={styles.label}>{check.outcome === 'UNKNOWN' ? 'Unknown — missing information' : check.impact === 'HARD_CONFLICT' ? 'Conflict' : 'Recommendation'}</Text>
        <Text style={styles.text}>{check.message}</Text>
        <Text style={styles.text}>Parts: {check.part_ids.map(name).join(', ')}</Text>
      </View>)}
      {data && <>
        <Text style={styles.text}>Checks apply to selected parts only. Missing components and catalog data can limit verification. Drafts can be saved with conflicts.</Text>
        <Pressable accessibilityRole="button" accessibilityState={{ expanded: details }} onPress={() => setDetails(value => !value)} style={styles.button}>
          <Text style={styles.buttonText}>{details ? 'Hide compatibility evidence' : 'Show compatibility evidence'}</Text>
        </Pressable>
        {details && data.checks.map(check => <View key={check.code} style={styles.check}>
          <Text style={styles.label}>{check.code} — {check.outcome}</Text>
          <Text style={styles.text}>{check.message}</Text>
          <Text style={styles.text}>Evidence: {check.basis.replaceAll('_', ' ').toLowerCase()}</Text>
          {check.compared_specifications.map((spec, index) => <Text key={index} style={styles.text}>{name(spec.part_id)}: {spec.specification} = {spec.value}</Text>)}
          {check.missing_specifications.map((spec, index) => <Text key={index} style={styles.text}>Missing: {name(spec.part_id)} — {spec.specification}</Text>)}
          {check.suggested_parts.map(part => <Text key={part.part_id} style={styles.text}>Alternative: {part.name} — {part.satisfies_requirement}</Text>)}
        </View>)}
        {data.facts.map((fact, index) => <Text key={index} style={styles.text}>{name(fact.part_id)}: {fact.label} — {fact.value}</Text>)}
      </>}
    </>}
  </View>;
}

const styles = StyleSheet.create({
  panel: { backgroundColor: '#fff', borderColor: '#536174', borderWidth: 1, borderRadius: 8, padding: 12, gap: 8 },
  heading: { color: '#171717', fontSize: 17, fontWeight: 'bold' },
  text: { color: '#253044', fontSize: 14 },
  label: { color: '#762b09', fontWeight: 'bold' },
  check: { borderLeftWidth: 3, borderLeftColor: '#9a6700', paddingLeft: 8, gap: 4 },
  error: { color: '#b42318' },
  button: { alignSelf: 'flex-start', backgroundColor: '#e5e7eb', padding: 10, borderRadius: 6 },
  buttonText: { color: '#253044', fontWeight: '600' },
  link: { color: '#174b92', textDecorationLine: 'underline' },
});
