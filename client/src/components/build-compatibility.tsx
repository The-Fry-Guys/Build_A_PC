import { useState } from 'react';
import { Link, useRouter, type Href } from 'expo-router';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useBuildCompatibility } from '@/hooks/use-build-compatibility';
import { useBuild } from '@/hooks/useBuild';
import { bench } from '@/constants/parts-bench';
import type { CompatibilityCheck } from '@/lib/api';
import RequestError from './request-error';

/** Gives the build rows and their matching checks the same visible reference. */
export function issueLabel(check: CompatibilityCheck, index: number): string {
  const label = check.outcome === 'UNKNOWN' ? 'Unknown'
    : check.impact === 'HARD_CONFLICT' ? 'Conflict' : 'Recommendation';
  return `${label} ${index + 1}`;
}

/** Explains server compatibility results, without blocking draft edits or saves. */
export default function BuildCompatibilityPanel({ compact = false, onIssueLayout }: {
  compact?: boolean;
  onIssueLayout?: (code: string, top: number) => void;
}) {
  const result = useBuildCompatibility();
  const router = useRouter();
  const { selectedParts, hasUnsavedChanges } = useBuild();
  const [details, setDetails] = useState(false);
  const name = (id: string) => selectedParts.find(part => part.part_id === id)?.name ?? id;
  const data = result.data;
  const heading = result.empty ? 'Add parts to check compatibility'
    : result.checking ? 'Checking compatibility…'
      : result.isError ? 'Compatibility unavailable'
        : data?.status === 'RED' ? '✕ Compatibility conflicts'
          : data?.status === 'YELLOW' ? '⚠ Compatibility warnings' : '✓ No detected conflicts';
  const tone = data?.status === 'RED' || result.isError ? 'danger' : data?.status === 'YELLOW' ? 'warning' : data?.status === 'GREEN' ? 'success' : null;
  return <View style={[styles.panel, compact && styles.compact, tone && { backgroundColor: bench[`${tone}Tint`] }]}>
    <Text accessibilityRole="header" accessibilityLiveRegion="polite" style={[styles.heading, tone && { color: bench[tone] }]}>{heading}</Text>
    {result.isError && !result.checking && <RequestError error={result.error} resource="compatibility checks"
      missingMessage="Compatibility could not be checked. Review your selected parts for unavailable items."
      warnAboutDraft={hasUnsavedChanges}
      retry={{ label: 'Retry compatibility', onPress: () => { void result.refetch(); } }}
      recover={compact
        ? { label: 'Review selected parts', onPress: () => router.push('/my-build') }
        : { label: 'Browse parts', onPress: () => router.push('/parts') }} />}
    {compact ? !result.isError && <Link href={'/my-build' as Href} style={styles.link}>View compatibility details in My Build</Link> : <>
      {data?.checks.filter(check => check.outcome !== 'COMPATIBLE').map((check, index) => <View key={check.code} style={styles.check}
        onLayout={event => onIssueLayout?.(check.code, event.nativeEvent.layout.y)}>
        <Text style={styles.label}>{issueLabel(check, index)}{check.outcome === 'UNKNOWN' ? ' · Missing information' : ''}</Text>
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
  panel: { backgroundColor: bench.surface, borderColor: bench.line, borderWidth: 1, borderRadius: 8, padding: 12, gap: 8 },
  compact: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', columnGap: 16, rowGap: 4 },
  heading: { color: bench.ink, fontSize: 16, fontWeight: '800' },
  text: { color: bench.muted, fontSize: 14, lineHeight: 20 },
  label: { color: bench.ink, fontWeight: '800' },
  check: { borderTopWidth: 1, borderColor: bench.line, paddingTop: 8, gap: 4 },
  button: { alignSelf: 'flex-start', backgroundColor: bench.surface, padding: 10, borderRadius: 6, borderWidth: 1, borderColor: bench.line },
  buttonText: { color: bench.cobalt, fontWeight: '700' },
  link: { color: bench.cobalt, textDecorationLine: 'underline', fontSize: 13 },
});
