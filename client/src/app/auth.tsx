import { Link, Redirect, type Href } from 'expo-router';
import * as WebBrowser from 'expo-web-browser';
import { useEffect } from 'react';
import { ActivityIndicator, Platform, StyleSheet, Text, View } from 'react-native';
import { useAndroidGitHub } from '@/auth/github-context';
import { useSession } from '@/auth/session-provider';
import { PageMain, SkipLink } from '@/components/web-landmarks';
import { bench } from '@/constants/parts-bench';
import { benchLayout } from '@/constants/bench-layout';

/** Completes browser OAuth handoff and routes authenticated users to the catalog. */
export default function AuthCallback() {
  const { pending } = useAndroidGitHub();
  const { user, loading, error } = useSession();
  useEffect(() => {
    if (Platform.OS === 'web') WebBrowser.maybeCompleteAuthSession();
  }, []);
  if (!loading && user) return <Redirect href={'/parts' as Href} />;

  return <>
    <SkipLink id="auth-main" />
    <PageMain id="auth-main">
      <View style={[benchLayout.screen, styles.page]}>
        <View style={[benchLayout.panel, styles.panel]}>
          <Text accessibilityRole="header" style={benchLayout.title}>Sign-in status</Text>
          {loading || pending ? <>
            <ActivityIndicator accessibilityLabel="Completing sign-in" color={bench.cobalt} />
            <Text style={benchLayout.muted}>{pending ? 'Completing GitHub sign-in…' : 'Completing sign-in…'}</Text>
          </> : <>
            {error && <Text accessibilityRole="alert" style={benchLayout.error}>{error}</Text>}
            <Text style={benchLayout.muted}>No sign-in is in progress. Return home to start again.</Text>
            <Link href="/" style={benchLayout.link}>Return to sign-in</Link>
          </>}
        </View>
      </View>
    </PageMain>
  </>;
}

const styles = StyleSheet.create({
  page: { justifyContent: 'center', padding: 16 },
  panel: { width: '100%', maxWidth: 420, alignSelf: 'center' },
});
