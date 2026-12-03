import React, { type PropsWithChildren } from 'react';
import { renderHook, waitFor } from '@testing-library/react-native';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { useBuildCompatibility } from '../use-build-compatibility';
import { previewCompatibility, type BuildCompatibility } from '@/lib/api';
import type { Part } from '@/types/build';

let mockParts: Part[] = [];
let mockAccount = 'account-a';
jest.mock('../useBuild', () => ({ useBuild: () => ({ selectedParts: mockParts }) }));
jest.mock('@/auth/session-provider', () => ({ useSession: () => ({ user: { id: mockAccount } }) }));
jest.mock('@/lib/api', () => ({ previewCompatibility: jest.fn() }));
const preview = jest.mocked(previewCompatibility);
const clear: BuildCompatibility = { status: 'GREEN', summary: 'No issues', compatible: true, checks: [], facts: [] };
const drive: Part = { part_id: 'drive', category: 'internal-hard-drive', name: 'Drive', price: 50 };

beforeEach(() => { mockParts = []; mockAccount = 'account-a'; preview.mockReset(); });
function setup() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  const wrapper = ({ children }: PropsWithChildren) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  return renderHook(() => useBuildCompatibility(), { wrapper });
}

test('empty drafts do not request a preview', async () => {
  const { result, unmount } = await setup();
  expect(result.current.empty).toBe(true);
  expect(preview).not.toHaveBeenCalled();
  await unmount();
});

test('edits hide previous results immediately and use the new quantity', async () => {
  mockParts = [drive];
  preview.mockResolvedValue(clear);
  const { result, rerender, unmount } = await setup();
  await waitFor(() => expect(result.current.data?.status).toBe('GREEN'));
  mockParts = [{ ...drive, quantity: 3 }];
  await rerender({});
  expect(result.current.checking).toBe(true);
  expect(result.current.data).toBeUndefined();
  await waitFor(() => expect(preview).toHaveBeenLastCalledWith([{ partId: 'drive', quantity: 3 }], expect.any(AbortSignal)));
  await waitFor(() => expect(result.current.checking).toBe(false));
  await unmount();
});

test('changing selection aborts pending requests and ignores their late responses', async () => {
  mockParts = [drive];
  let oldSignal: AbortSignal | undefined;
  let resolveOld!: (value: BuildCompatibility) => void;
  preview.mockImplementationOnce((_parts, signal) => { oldSignal = signal; return new Promise(resolve => { resolveOld = resolve; }); });
  const { result, rerender, unmount } = await setup();
  await waitFor(() => expect(preview).toHaveBeenCalledTimes(1));
  mockParts = [{ ...drive, quantity: 2 }];
  preview.mockResolvedValue(clear);
  await rerender({});
  await waitFor(() => expect(result.current.data?.status).toBe('GREEN'));
  expect(oldSignal?.aborted).toBe(true);
  resolveOld({ ...clear, status: 'RED' });
  expect(result.current.data?.status).toBe('GREEN');
  await unmount();
});

test('errors are visible and another account never reuses the prior account result', async () => {
  mockParts = [drive];
  preview.mockResolvedValue(clear);
  const { result, rerender, unmount } = await setup();
  await waitFor(() => expect(result.current.data?.status).toBe('GREEN'));
  mockAccount = 'account-b';
  preview.mockRejectedValue(new Error('Offline'));
  await rerender({});
  expect(result.current.data).toBeUndefined();
  await waitFor(() => expect(result.current.error?.message).toBe('Offline'));
  preview.mockResolvedValue(clear);
  await result.current.refetch();
  await waitFor(() => expect(result.current.data?.status).toBe('GREEN'));
  await unmount();
});

test('a failed refresh never presents a cached pass as the current result', async () => {
  mockParts = [drive];
  preview.mockResolvedValue(clear);
  const { result, unmount } = await setup();
  await waitFor(() => expect(result.current.data?.status).toBe('GREEN'));
  preview.mockRejectedValue(new Error('Connection lost'));
  await result.current.refetch();
  await waitFor(() => expect(result.current.isError).toBe(true));
  expect(result.current.data).toBeUndefined();
  await unmount();
});
