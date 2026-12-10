import { useEffect, useRef } from 'react';
import type { BenchDialogProps } from './bench-dialog';
import styles from './bench-dialog.module.css';

export default function BenchDialog({ visible, label, children, onDismiss }: BenchDialogProps) {
  const dialog = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const element = dialog.current;
    if (!element) return;
    if (visible && !element.open) element.showModal();
    if (!visible && element.open) element.close();
  }, [visible]);

  return (
    <dialog ref={dialog} aria-label={label} className={styles.dialog} onCancel={event => {
      event.preventDefault();
      onDismiss();
    }}>
      {children}
    </dialog>
  );
}
