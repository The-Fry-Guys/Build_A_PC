import { createContext, useContext } from 'react';

export interface AndroidGitHubState {
  ready: boolean;
  pending: boolean;
  error: string | null;
  start: () => void;
}

export const AndroidGitHubContext = createContext<AndroidGitHubState>({
  ready: false,
  pending: false,
  error: null,
  start: () => {},
});

/** Handles use Android Git Hub. */
export function useAndroidGitHub() {
  return useContext(AndroidGitHubContext);
}
