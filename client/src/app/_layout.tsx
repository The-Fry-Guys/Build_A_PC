import { DarkTheme, DefaultTheme, Stack, ThemeProvider } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { Platform } from 'react-native';

import { AnimatedSplashOverlay } from '@/components/animated-icon';
import { SessionProvider } from '@/auth/session-provider';
import { AdminQueryProvider } from '@/admin/query-provider';
import { useColorScheme } from '@/hooks/use-color-scheme';
import GitHubProvider from '@/auth/github-provider';

SplashScreen.preventAutoHideAsync();

/** Handles Tab Layout. */
export default function TabLayout() {
  const colorScheme = useColorScheme();
  return (
    <ThemeProvider value={colorScheme === 'dark' ? DarkTheme : DefaultTheme}>
      <AnimatedSplashOverlay />
      <SessionProvider>
        <AdminQueryProvider>
          <GitHubProvider>
              <Stack screenOptions={{ headerShown: false }}>
                  <Stack.Screen name="(tabs)" />
                  <Stack.Screen name="auth" />
                  <Stack.Screen
                      name="community/[buildId]"
                      options={{ headerShown: Platform.OS !== 'web', title: 'Build Reviews' }}
                  />
              </Stack>
          </GitHubProvider>
        </AdminQueryProvider>
      </SessionProvider>
    </ThemeProvider>
  );
}
