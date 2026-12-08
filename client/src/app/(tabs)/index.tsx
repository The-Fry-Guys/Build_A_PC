import { Link, Redirect, type Href } from 'expo-router';
import { ActivityIndicator, StyleSheet, Text, View, useWindowDimensions } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { useAndroidGitHub } from '@/auth/github-context';
import { useSession } from '@/auth/session-provider';
import GitHubLogin from '@/components/github-login';
import GoogleLogin from '@/components/google-login';
import BenchAction from '@/components/bench-action';
import { PageMain, SkipLink } from '@/components/web-landmarks';
import { bench } from '@/constants/parts-bench';
import { benchLayout } from '@/constants/bench-layout';

/** Sign-in entry point; authenticated users start at the parts catalog. */
export default function HomeScreen() {
  const { user, error, retry, loading } = useSession();
  const { pending } = useAndroidGitHub();
  const wide = useWindowDimensions().width >= 760;
  const busy = loading || pending;

  if (user) return <Redirect href={'/parts' as Href} />;

  return <>
    <SkipLink id="signin-main" />
    <PageMain id="signin-main">
      <SafeAreaView style={styles.safeArea}>
        <View style={[styles.shell, wide && styles.shellWide]}>
          <View style={styles.intro}>
            <View style={styles.introLead}>
              <Text accessibilityRole="header" style={styles.introTitle}>Build a PC</Text>
              <Text style={styles.introCopy}>A practical workspace for choosing parts that work together and stay within your plan.</Text>
            </View>
            <View style={styles.principles}>
              <View style={styles.principle}>
                <Text style={styles.principleTitle}>Browse with context</Text>
                <Text style={styles.principleCopy}>Search the full parts catalog before you create an account.</Text>
              </View>
              <View style={styles.principle}>
                <Text style={styles.principleTitle}>Check as you build</Text>
                <Text style={styles.principleCopy}>See compatibility concerns where they affect your selected parts.</Text>
              </View>
              <View style={styles.principle}>
                <Text style={styles.principleTitle}>Keep the work</Text>
                <Text style={styles.principleCopy}>Sign in to save builds and take part in the Community.</Text>
              </View>
            </View>
          </View>

          <View style={[benchLayout.panel, styles.card, wide && styles.cardWide]}>
            <Text accessibilityRole="header" style={benchLayout.title}>Start your build</Text>
            <Text style={benchLayout.muted}>Sign in to save progress, or explore the catalog first.</Text>
            {busy ? <ActivityIndicator accessibilityLabel="Loading session" color={bench.cobalt} /> : (
              <View style={styles.actions}>
                <GitHubLogin />
                <GoogleLogin />
              </View>
            )}
            <Link href={'/parts' as Href} style={benchLayout.link}>Browse parts as a guest</Link>
            {error && <>
              <Text accessibilityRole="alert" style={benchLayout.error}>{error}</Text>
              <BenchAction label="Retry" tone="secondary" onPress={() => { void retry(); }} disabled={busy} />
            </>}
          </View>
        </View>
      </SafeAreaView>
    </PageMain>
  </>;
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, justifyContent: 'center', padding: 16, backgroundColor: bench.canvas },
  shell: { width: '100%', maxWidth: 980, alignSelf: 'center', gap: 16 },
  shellWide: { flexDirection: 'row', alignItems: 'center', gap: 24 },
  intro: { backgroundColor: bench.navy, borderRadius: 8, padding: 24, gap: 28 },
  introLead: { gap: 10 },
  introTitle: { color: bench.surface, fontSize: 34, lineHeight: 40, letterSpacing: -0.9, fontWeight: '800' },
  introCopy: { color: bench.onNavy, fontSize: 16, lineHeight: 23, maxWidth: 430 },
  principles: { gap: 0 },
  principle: { paddingVertical: 13, gap: 3, borderTopWidth: 1, borderTopColor: '#385373' },
  principleTitle: { color: bench.surface, fontSize: 14, lineHeight: 20, fontWeight: '800' },
  principleCopy: { color: bench.onNavy, fontSize: 14, lineHeight: 20, maxWidth: 420 },
  card: { width: '100%', maxWidth: 420, alignSelf: 'center', padding: 22, gap: 14 },
  cardWide: { width: 400, flexShrink: 0 },
  actions: { gap: 8 },
});
