import { Link, Redirect, type Href } from 'expo-router';
import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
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
  const busy = loading || pending;

  if (user) return <Redirect href={'/parts' as Href} />;

  return <>
    <SkipLink id="signin-main" />
    <PageMain id="signin-main">
      <SafeAreaView style={styles.safeArea}>
        <View style={[benchLayout.panel, styles.card]}>
          <Text accessibilityRole="header" style={benchLayout.title}>Build a PC</Text>
          <Text style={benchLayout.muted}>
            Browse PC parts as a guest. Sign in to save builds and participate in Community.
          </Text>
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
      </SafeAreaView>
    </PageMain>
  </>;
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, justifyContent: 'center', padding: 16, backgroundColor: bench.canvas },
  card: { width: '100%', maxWidth: 420, alignSelf: 'center', padding: 22, gap: 14 },
  actions: { gap: 8 },
});
