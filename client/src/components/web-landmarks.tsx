import type { PropsWithChildren } from 'react';

export function SkipLink(_props: { id?: string }) {
  return null;
}

export function PageMain({ children }: PropsWithChildren<{ id?: string }>) {
  return children;
}
