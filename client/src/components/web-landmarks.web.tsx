import type { PropsWithChildren } from 'react';
import styles from './web-landmarks.module.css';

export function SkipLink({ id = 'main-content' }: { id?: string }) {
  return (
    <a className={styles.skip} href={`#${id}`} onClick={event => {
      const content = document.getElementById(id);
      if (content) {
        event.preventDefault();
        content.focus();
      }
    }}>
      Skip to main content
    </a>
  );
}

export function PageMain({ children, id = 'main-content' }: PropsWithChildren<{ id?: string }>) {
  return <main className={styles.main} id={id} tabIndex={-1}>{children}</main>;
}
