import type { PropsWithChildren } from 'react';
import { Modal, StyleSheet, View } from 'react-native';

export type BenchDialogProps = PropsWithChildren<{
  visible: boolean;
  label: string;
  onDismiss: () => void;
}>;

export default function BenchDialog({ visible, children, onDismiss }: BenchDialogProps) {
  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onDismiss}>
      <View style={styles.backdrop} accessibilityViewIsModal>{children}</View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: { flex: 1, justifyContent: 'center', padding: 16, backgroundColor: 'rgba(12,24,44,0.6)' },
});
