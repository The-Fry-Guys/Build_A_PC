import { act, createElement, useState } from 'react';

import GoogleLogin from '../../components/google-login.web';
import AuthCallback from '../../app/auth';

// DOM rendering exercises the real button/hook wiring without contacting Google.
const { JSDOM } = require('jsdom');
const mockLogin = jest.fn(async () => undefined);
const mockPrompt = jest.fn();
const mockRequest = { state: 'test-state', codeVerifier: 'v'.repeat(43) };
const mockUseAuthRequest = jest.fn();
const mockComplete = jest.fn();

jest.mock('expo-auth-session', () => ({
  makeRedirectUri: () => 'http://localhost:8081/auth',
  ResponseType: { Code: 'code' },
  CodeChallengeMethod: { S256: 'S256' },
  useAuthRequest: (...args: unknown[]) => mockUseAuthRequest(...args),
}), { virtual: true });
jest.mock('../../auth/session-provider', () => ({ useSession: () => ({ loginGoogle: mockLogin }) }));
jest.mock('expo-web-browser', () => ({ maybeCompleteAuthSession: () => mockComplete() }));
jest.mock('expo-router', () => ({
  Link: ({ children, href }: { children: unknown; href: string }) =>
    require('react').createElement('a', { href }, children),
}));
jest.mock('react-native', () => {
  const React = require('react');
  return {
    Platform: { OS: 'web' },
    View: ({ children }: { children: unknown }) => React.createElement('div', null, children),
    StyleSheet: { create: (styles: unknown) => styles },
    Text: ({ children }: { children: unknown }) => React.createElement('span', null, children),
    Pressable: ({ children, disabled, onPress }: { children: unknown; disabled: boolean; onPress: () => void }) =>
      React.createElement('button', { disabled, onClick: onPress }, children),
  };
});
jest.mock('../../components/themed-text', () => ({
  ThemedText: ({ children }: { children: unknown }) => require('react').createElement('span', null, children),
}));

let container: HTMLDivElement;
let dom: { window: Window & { close: () => void } };
let root: { render: (element: ReturnType<typeof createElement>) => void; unmount: () => void };
const originalClientId = process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID;
const originalGlobals = Object.fromEntries(['window', 'document', 'navigator'].map((name) => [name, Object.getOwnPropertyDescriptor(globalThis, name)]));

beforeEach(() => {
  Object.assign(globalThis, { IS_REACT_ACT_ENVIRONMENT: true });
  // Keep Expo's Node preset; its setup conflicts with Jest's jsdom environment.
  dom = new JSDOM('<!doctype html><html><body></body></html>', { url: 'http://localhost:8081' });
  for (const name of ['window', 'document', 'navigator'] as const) {
    const value = name === 'window' ? dom.window : dom.window[name];
    Object.defineProperty(globalThis, name, { configurable: true, value });
  }
  process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID = 'public-client-id';
  mockPrompt.mockReset().mockResolvedValue({ type: 'cancel' });
  mockLogin.mockClear();
  mockComplete.mockClear();
  mockUseAuthRequest.mockReset().mockReturnValue([mockRequest, null, mockPrompt]);
  container = document.createElement('div');
  document.body.appendChild(container);
  root = require('react-dom/client').createRoot(container);
});

afterEach(async () => {
  await act(async () => root.unmount());
  container.remove();
  dom.window.close();
  for (const [name, descriptor] of Object.entries(originalGlobals)) {
    if (descriptor) Object.defineProperty(globalThis, name, descriptor);
    else Reflect.deleteProperty(globalThis, name);
  }
  if (originalClientId === undefined) delete process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID;
  else process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID = originalClientId;
});

test('button requests Google authorization with code flow, state handling, and S256 PKCE', async () => {
  mockPrompt.mockResolvedValue({ type: 'success', params: { code: 'google-code', state: mockRequest.state } });
  await act(async () => root.render(createElement(GoogleLogin)));
  expect(mockUseAuthRequest).toHaveBeenCalledWith(expect.objectContaining({
    clientId: 'public-client-id', redirectUri: 'http://localhost:8081/auth',
    responseType: 'code', usePKCE: true, codeChallengeMethod: 'S256', scopes: ['openid', 'email', 'profile'],
  }), { authorizationEndpoint: 'https://accounts.google.com/o/oauth2/v2/auth' });
  await act(async () => container.querySelector('button')!.click());
  expect(mockPrompt).toHaveBeenCalledTimes(1);
  expect(mockLogin).toHaveBeenCalledWith({ code: 'google-code', codeVerifier: mockRequest.codeVerifier, redirectUri: 'http://localhost:8081/auth' });
});

test('canceling leaves login available for a fresh attempt', async () => {
  await act(async () => root.render(createElement(GoogleLogin)));
  await act(async () => container.querySelector('button')!.click());
  expect(mockLogin).not.toHaveBeenCalled();
  expect(container.querySelector('button')!.disabled).toBe(false);
  expect(container.textContent).toBe('Sign in with Google');
});

test('not-ready requests cannot open a popup', async () => {
  mockUseAuthRequest.mockReturnValue([null, null, mockPrompt]);
  await act(async () => root.render(createElement(GoogleLogin)));
  expect(container.querySelector('button')!.disabled).toBe(true);
  expect(mockPrompt).not.toHaveBeenCalled();
});

test('missing client ID displays configuration guidance', async () => {
  delete process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID;
  await act(async () => root.render(createElement(GoogleLogin)));
  expect(container.textContent).toContain('not configured');
  expect(container.querySelector('button')).toBeNull();
});

test('popup failure is shown and a retry is available', async () => {
  mockPrompt.mockRejectedValue(Object.assign(new Error('blocked'), { code: 'ERR_WEB_BROWSER_BLOCKED' }));
  await act(async () => root.render(createElement(GoogleLogin)));
  await act(async () => container.querySelector('button')!.click());
  expect(container.textContent).toContain('Allow popups');
  expect(container.querySelector('button')!.disabled).toBe(false);
});

test('callback route completes the popup and offers a direct-visit fallback', async () => {
  await act(async () => root.render(createElement(AuthCallback)));
  expect(mockComplete).toHaveBeenCalledTimes(1);
  expect(container.querySelector('a')!.getAttribute('href')).toBe('/');
  expect(mockLogin).not.toHaveBeenCalled();
});


test('retry remounts the request with fresh state and PKCE values', async () => {
  const prepared: typeof mockRequest[] = [];

  mockUseAuthRequest.mockImplementation(function usePreparedRequest() {
    const [request] = useState(() => {
      const next = {
        state: `state-${prepared.length}`,
        codeVerifier: (prepared.length === 0 ? 'a' : 'b').repeat(43),
      };
      prepared.push(next);
      return next;
    });

    return [request, null, mockPrompt];
  });

  await act(async () => root.render(createElement(GoogleLogin)));

  // The default mocked popup result is cancellation.
  await act(async () => container.querySelector('button')!.click());

  expect(prepared).toHaveLength(2);
  expect(prepared[1].state).not.toBe(prepared[0].state);
  expect(prepared[1].codeVerifier).not.toBe(prepared[0].codeVerifier);

  const retry = prepared[1];
  mockPrompt.mockResolvedValueOnce({
    type: 'success',
    params: { code: 'retry-code', state: retry.state },
  });

  await act(async () => container.querySelector('button')!.click());

  expect(mockLogin).toHaveBeenCalledWith({
    code: 'retry-code',
    codeVerifier: retry.codeVerifier,
    redirectUri: 'http://localhost:8081/auth',
  });
});
