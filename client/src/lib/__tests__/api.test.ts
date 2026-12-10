import { ApiError, exchangeGitHubCode, exchangeGoogleCode, exchangeGoogleIdToken, getCatalogPart, getMe, previewCompatibility, updateProfile, updateSavedBuild, updateSavedBuildBudget, type SavedBuildDetail, type SavedBuildInput } from '../api';
import { tokenStore } from '../tokenStore';

jest.mock('../tokenStore', () => ({
  tokenStore: {
    get: jest.fn(),
    set: jest.fn(),
    clear: jest.fn(),
  },
}));

const fetchMock = jest.fn();
const originalFetch = globalThis.fetch;
const originalUrl = process.env.EXPO_PUBLIC_API_URL;

const input = {
  code: 'fake-code',
  codeVerifier: 'a'.repeat(43),
  redirectUri: 'http://localhost:8081/auth',
};

const user = {
  id: 'test-user-id',
  email: 'user@example.com',
  display_name: 'Test User',
  role: 'USER' as const,
  created_at: '2026-01-01T00:00:00Z',
};

/** Verifies response. */
function response(status: number, body: unknown): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: jest.fn().mockResolvedValue(body),
  } as unknown as Response;
}

beforeEach(() => {
  fetchMock.mockReset();
  globalThis.fetch = fetchMock;
  process.env.EXPO_PUBLIC_API_URL = 'http://localhost:8080/api/v1/';
  jest.mocked(tokenStore.get).mockResolvedValue(null);
});

afterEach(() => {
  globalThis.fetch = originalFetch;

  if (originalUrl === undefined) {
    delete process.env.EXPO_PUBLIC_API_URL;
  } else {
    process.env.EXPO_PUBLIC_API_URL = originalUrl;
  }
});

test('login sends JSON without an existing app token', async () => {
  fetchMock.mockResolvedValue(response(200, { token: 'new-app-jwt', user }));

  await expect(exchangeGitHubCode(input)).resolves.toEqual({
    token: 'new-app-jwt',
    user,
  });

  const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  const headers = new Headers(options.headers);

  expect(url).toBe('http://localhost:8080/api/v1/auth/github');
  expect(options.method).toBe('POST');
  expect(options.credentials).toBe('omit');
  expect(JSON.parse(options.body as string)).toEqual(input);
  expect(headers.get('Content-Type')).toBe('application/json');
  expect(headers.get('Accept')).toBe('application/json');
  expect(headers.has('Authorization')).toBe(false);
  expect(tokenStore.get).not.toHaveBeenCalled();
  expect(tokenStore.set).not.toHaveBeenCalled();
});

test('me sends the stored app JWT', async () => {
  jest.mocked(tokenStore.get).mockResolvedValue('stored-app-jwt');
  fetchMock.mockResolvedValue(response(200, user));

  await expect(getMe()).resolves.toEqual(user);

  const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit];

  expect(url).toBe('http://localhost:8080/api/v1/me');
  expect(options.method).toBe('GET');
  expect(new Headers(options.headers).get('Authorization')).toBe(
    'Bearer stored-app-jwt',
  );
});

test('part detail loads public compatibility specifications without a JWT', async () => {
  fetchMock.mockResolvedValue(response(200, {
    part_id: 'part-1', category: 'cpu', name: 'Example CPU', price: 199.99, created_at: '2026-01-01T00:00:00Z',
    specification_verified: true,
    compatibility_specifications: [{ label: 'CPU socket', value: 'AM5' }],
  }));

  await expect(getCatalogPart('part-1')).resolves.toMatchObject({
    compatibility_specifications: [{ label: 'CPU socket', value: 'AM5' }],
  });

  const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  expect(url).toBe('http://localhost:8080/api/v1/parts/part-1');
  expect(options.method).toBe('GET');
  expect(new Headers(options.headers).has('Authorization')).toBe(false);
});

test('missing token rejects me before making a request', async () => {
  await expect(getMe()).rejects.toMatchObject({
    status: 401,
    message: 'Sign in to continue.',
  });

  expect(fetchMock).not.toHaveBeenCalled();
});

test('missing API configuration fails before making a request', async () => {
  delete process.env.EXPO_PUBLIC_API_URL;

  await expect(exchangeGitHubCode(input)).rejects.toThrow(
    'EXPO_PUBLIC_API_URL is not configured.',
  );

  expect(fetchMock).not.toHaveBeenCalled();
});

test('Problem Details errors retain their status and detail', async () => {
  fetchMock.mockResolvedValue(
    response(409, { title: 'Conflict', detail: 'Sign in with Google.' }),
  );

  await expect(exchangeGitHubCode(input)).rejects.toMatchObject({
    name: 'ApiError',
    status: 409,
    message: 'Sign in with Google.',
  });
});

test('errors fall back to the Problem Details title', async () => {
  fetchMock.mockResolvedValue(response(403, { title: 'Forbidden' }));

  await expect(exchangeGitHubCode(input)).rejects.toMatchObject({
    status: 403,
    message: 'Forbidden',
  });
});

test('non-JSON errors have a safe generic message', async () => {
  const result = response(502, null);
  jest.spyOn(result, 'json').mockRejectedValue(
    new Error('Private response content'),
  );
  fetchMock.mockResolvedValue(result);

  await expect(exchangeGitHubCode(input)).rejects.toMatchObject({
    status: 502,
    message: 'Request failed (HTTP 502).',
  });
});

test('JSON errors without readable details use the HTTP status', async () => {
  fetchMock.mockResolvedValue(response(500, null));

  await expect(exchangeGitHubCode(input)).rejects.toMatchObject({
    status: 500,
    message: 'Request failed (HTTP 500).',
  });
});

test('successful responses with invalid JSON are rejected', async () => {
  const result = response(200, null);
  jest.spyOn(result, 'json').mockRejectedValue(new Error('Invalid JSON'));
  fetchMock.mockResolvedValue(result);

  await expect(exchangeGitHubCode(input)).rejects.toBeInstanceOf(ApiError);
});

test('network failures produce a readable error', async () => {
  fetchMock.mockRejectedValue(new Error('Internal network details'));

  await expect(exchangeGitHubCode(input)).rejects.toThrow(
    'Could not reach the API. Check your connection and try again.',
  );
});

test('Google exchange sends the documented JSON without an existing JWT', async () => {
  jest.mocked(tokenStore.get).mockResolvedValue('old-app-jwt');
  fetchMock.mockResolvedValue(response(200, { token: 'google-app-jwt', user }));

  await expect(exchangeGoogleCode(input)).resolves.toEqual({
    token: 'google-app-jwt',
    user,
  });

  expect(fetchMock).toHaveBeenCalledTimes(1);

  const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  const headers = new Headers(options.headers);

  expect(url).toBe('http://localhost:8080/api/v1/auth/google');
  expect(options.method).toBe('POST');
  expect(options.credentials).toBe('omit');
  expect(JSON.parse(options.body as string)).toEqual({
    code: input.code,
    code_verifier: input.codeVerifier,
    redirect_uri: input.redirectUri,
  });
  expect(headers.get('Content-Type')).toBe('application/json');
  expect(headers.get('Accept')).toBe('application/json');
  expect(headers.has('Authorization')).toBe(false);
  expect(tokenStore.get).not.toHaveBeenCalled();
  expect(tokenStore.set).not.toHaveBeenCalled();
});

test.each([
  [409, 'Sign in with GitHub.'],
  [502, 'Google sign-in could not be completed.'],
  [503, 'Google sign-in is not configured.'],
])('Google exchange preserves HTTP %s error details', async (status, detail) => {
  fetchMock.mockResolvedValue(response(status, { detail }));

  await expect(exchangeGoogleCode(input)).rejects.toMatchObject({
    name: 'ApiError',
    status,
    message: detail,
  });
});

test('native Google sends only the ID token without an app bearer token', async () => {
  fetchMock.mockResolvedValue(response(200, { token: 'app-jwt', user }));
  await expect(exchangeGoogleIdToken('native-token')).resolves.toEqual({ token: 'app-jwt', user });
  const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  expect(url).toBe('http://localhost:8080/api/v1/auth/google');
  expect(JSON.parse(options.body as string)).toEqual({ idToken: 'native-token' });
  expect(new Headers(options.headers).has('Authorization')).toBe(false);
  expect(tokenStore.get).not.toHaveBeenCalled();
  expect(tokenStore.set).not.toHaveBeenCalled();
});


test('preview sends draft quantities and an abort signal with the app JWT', async () => {
  jest.mocked(tokenStore.get).mockResolvedValue('fixture-token');
  const result = { status: 'GREEN', summary: 'No issues', compatible: true, checks: [], facts: [] };
  fetchMock.mockResolvedValue(response(200, result));
  const controller = new AbortController();
  const parts = [{ partId: 'drive-id', quantity: 3 }];
  await expect(previewCompatibility(parts, controller.signal)).resolves.toEqual(result);
  const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  expect(url).toBe('http://localhost:8080/api/v1/builds/compatibility/preview');
  expect(options.method).toBe('POST');
  expect(options.signal).toBe(controller.signal);
  expect(JSON.parse(options.body as string)).toEqual({ parts });
  expect(new Headers(options.headers).get('Authorization')).toBe('Bearer fixture-token');
});

test('profile editing uses authenticated PATCH with only the display name', async () => {
  jest.mocked(tokenStore.get).mockResolvedValue('app-token');
  fetchMock.mockResolvedValue(response(200, user));
  await expect(updateProfile('Austin')).resolves.toEqual(user);
  const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  expect(url).toBe('http://localhost:8080/api/v1/me');
  expect(options.method).toBe('PATCH');
  expect(JSON.parse(options.body as string)).toEqual({ displayName: 'Austin' });
  expect(new Headers(options.headers).get('Authorization')).toBe('Bearer app-token');
});

const saved: SavedBuildDetail = {
  id: 'build-id', name: 'My PC', budget: 100, createdAt: '2026-01-01T00:00:00Z',
  parts: [
    { part_id: 'cpu', category: 'cpu', name: 'CPU', price: 20, quantity: 1, created_at: '2026-01-01T00:00:00Z' },
    { part_id: 'ram', category: 'memory', name: 'RAM', price: 10, quantity: 2, created_at: '2026-01-01T00:00:00Z' },
  ],
};
const budgetChange: SavedBuildInput = {
  name: saved.name, budget: 500,
  parts: [{ partId: 'ram', quantity: 2 }, { partId: 'cpu', quantity: 1 }],
};

test.each([500, null])('budget-only saves PATCH just the budget (%s), independent of part order', async budget => {
  jest.mocked(tokenStore.get).mockResolvedValue('app-token');
  fetchMock.mockResolvedValue(response(200, { ...saved, budget }));
  await updateSavedBuild(saved.id, { ...budgetChange, budget }, saved);
  const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  expect(url).toBe('http://localhost:8080/api/v1/builds/build-id');
  expect(options.method).toBe('PATCH');
  expect(JSON.parse(options.body as string)).toEqual({ budget });
  expect(new Headers(options.headers).get('Authorization')).toBe('Bearer app-token');
});

test.each([
  { ...budgetChange, name: 'New name' },
  { ...budgetChange, parts: [{ partId: 'cpu', quantity: 1 }] },
  { ...budgetChange, parts: [{ partId: 'cpu', quantity: 1 }, { partId: 'ram', quantity: 3 }] },
  { ...budgetChange, parts: [{ partId: 'cpu', quantity: 1 }, { partId: 'cpu', quantity: 1 }] },
])('name or part changes use full PUT so edits are not lost: %j', async input => {
  jest.mocked(tokenStore.get).mockResolvedValue('app-token');
  fetchMock.mockResolvedValue(response(200, saved));
  await updateSavedBuild(saved.id, input, saved);
  const [, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  expect(options.method).toBe('PUT');
  expect(JSON.parse(options.body as string)).toEqual(input);
});

test.each([undefined, { ...saved, id: 'another-build' }])('without a matching baseline the complete build is saved', async previous => {
  jest.mocked(tokenStore.get).mockResolvedValue('app-token');
  fetchMock.mockResolvedValue(response(200, saved));
  await updateSavedBuild(saved.id, budgetChange, previous);
  const [, options] = fetchMock.mock.calls[0] as [string, RequestInit];
  expect(options.method).toBe('PUT');
  expect(JSON.parse(options.body as string)).toEqual(budgetChange);
});

test('budget PATCH preserves ownership errors for the caller', async () => {
  jest.mocked(tokenStore.get).mockResolvedValue('app-token');
  fetchMock.mockResolvedValue(response(403, { detail: 'You do not own this build.' }));
  await expect(updateSavedBuildBudget(saved.id, 500)).rejects.toMatchObject({ status: 403, message: 'You do not own this build.' });
});
