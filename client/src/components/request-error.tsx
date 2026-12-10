import { useRouter } from 'expo-router';
import { StyleSheet, Text, View } from 'react-native';
import { useSession } from '@/auth/session-provider';
import { bench } from '@/constants/parts-bench';
import { ApiError } from '@/lib/api';
import BenchAction from './bench-action';

type Action = { label: string; onPress: () => void };

/** Presents a failed request with an action appropriate to its HTTP status. */
export default function RequestError({ error, resource, retry, recover, missingMessage, warnAboutDraft }: {
  error: Error;
  resource: string;
  retry?: Action;
  recover?: Action;
  missingMessage?: string;
  warnAboutDraft?: boolean;
}) {
  const router = useRouter();
  const { user, expire } = useSession();
  const status = error instanceof ApiError ? error.status : undefined;
  let message = error.message;
  let action = retry;

  if (status === 401) {
    message = user ? 'Your session ended. Sign in again to continue.' : 'Sign in to continue.';
    if (warnAboutDraft) message += ' Continuing clears your unsaved build changes.';
    action = { label: user ? 'Sign in again' : 'Sign in', onPress: () => {
      if (user) void expire().then(() => router.replace('/'));
      else router.push('/');
    } };
  } else if (status === 403) {
    message = `Your account does not have permission to access ${resource}.`;
    action = recover;
  } else if (status === 404) {
    message = missingMessage ?? `Could not find ${resource}.`;
    action = recover;
  } else if (status !== undefined && status >= 500) {
    message = `The server could not complete the request for ${resource}. Try again.`;
  }

  return <View style={styles.group}>
    <Text accessibilityRole="alert" style={styles.message}>{message}</Text>
    {action && <BenchAction label={action.label} onPress={action.onPress} tone="secondary" />}
  </View>;
}

const styles = StyleSheet.create({
  group: { gap: 6, alignItems: 'flex-start' },
  message: { color: bench.danger },
});
