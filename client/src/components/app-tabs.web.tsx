import {
  Tabs,
  TabList,
  TabTrigger,
  TabSlot,
  TabTriggerSlotProps,
  TabListProps,
} from 'expo-router/ui';
import type { ComponentProps } from 'react';
import type { Href } from 'expo-router';
import { Pressable, Text, View, StyleSheet } from 'react-native';

import { bench } from '@/constants/parts-bench';
import { PageMain, SkipLink } from '@/components/web-landmarks';
import { useSession } from '@/auth/session-provider';


/** Handles App Tabs. */
export default function AppTabs() {
  const { user } = useSession();
  return (
    <Tabs style={styles.tabs}>
      <SkipLink />
      <TabList asChild>
        <CustomTabList>
          <TabTrigger name="index" href="/" asChild>
            <TabButton hidden={!!user}>Sign in</TabButton>
          </TabTrigger>
          <TabTrigger name="parts" href={'/parts' as Href} asChild>
            <TabButton>Parts</TabButton>
          </TabTrigger>
          <TabTrigger name="my-build" href={'/my-build' as Href} asChild>
            <TabButton hidden={!user}>My Build</TabButton>
          </TabTrigger>
          <TabTrigger name="builds" href={'/builds' as Href} asChild>
            <TabButton hidden={!user}>Builds</TabButton>
          </TabTrigger>
          <TabTrigger name="community" href={'/community' as Href} asChild>
            <TabButton hidden={!user}>Community</TabButton>
          </TabTrigger>
          <TabTrigger name="profile" href={'/profile' as Href} asChild>
            <TabButton hidden={!user}>Profile</TabButton>
          </TabTrigger>
          <TabTrigger name="admin" href="/admin" asChild>
            <TabButton hidden={user?.role !== 'ADMIN'}>Admin</TabButton>
          </TabTrigger>
        </CustomTabList>
      </TabList>
      <PageMain><TabSlot style={styles.slot} /></PageMain>
    </Tabs>
  );
}

// Router's slot ref uses the component type; Pressable expects its instance type.
type TabButtonProps = Omit<TabTriggerSlotProps, 'ref'> & Pick<ComponentProps<typeof Pressable>, 'ref'> & { hidden?: boolean };

/** Renders a browser navigation link while keeping hidden admin links out of accessibility navigation. */
export function TabButton({ children, isFocused, hidden, ...props }: TabButtonProps) {
  const currentPage = isFocused ? { 'aria-current': 'page' as const } : {};
  return (
    <Pressable {...props} {...currentPage} accessibilityRole="link"
      style={({ pressed }) => [styles.tab, hidden && styles.hidden, isFocused && styles.tabActive, pressed && styles.pressed]}>
      <Text style={[styles.tabText, isFocused && styles.tabTextActive]}>{children}</Text>
    </Pressable>
  );
}

/** Handles Custom Tab List. */
export function CustomTabList(props: TabListProps) {
  return (
    <View {...props} style={styles.tabListContainer}>
      <View style={styles.innerContainer}>
        <Text style={styles.brandText}>Build a PC</Text>
        <nav aria-label="Primary" style={{ display: 'flex', flexWrap: 'wrap', gap: 2, alignItems: 'center', maxWidth: '100%' }}>
          {props.children}
        </nav>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  tabs: { flex: 1, minHeight: 0, height: '100dvh', overflow: 'hidden' },
  slot: { flex: 1, minHeight: 0, overflow: 'hidden' },
  tabListContainer: { backgroundColor: bench.navy },
  innerContainer: {
    width: '100%', maxWidth: bench.contentWidth, alignSelf: 'center',
    paddingHorizontal: 14, paddingVertical: 7, minHeight: 54, columnGap: 24,
    flexDirection: 'row', alignItems: 'center', flexWrap: 'wrap',
  },
  brandText: { color: bench.surface, fontSize: 16, fontWeight: '800', paddingVertical: 6 },
  tab: { paddingHorizontal: 9, minHeight: 40, justifyContent: 'center', borderRadius: 5 },
  tabActive: { backgroundColor: bench.cobalt },
  tabText: { color: bench.onNavy, fontSize: 13, fontWeight: '700' },
  tabTextActive: { color: bench.surface },
  pressed: { opacity: 0.8 },
  hidden: { display: 'none' },
});
