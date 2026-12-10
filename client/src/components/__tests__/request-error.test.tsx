import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import { ApiError } from '@/lib/api';
import RequestError from '../request-error';

const mockExpire = jest.fn().mockResolvedValue(undefined);
const mockReplace = jest.fn();

jest.mock('expo-router', () => ({ useRouter: () => ({ replace: mockReplace }) }));
jest.mock('@/auth/session-provider', () => ({
  useSession: () => ({ user: { id: 'owner' }, expire: mockExpire }),
}));

test('401 warns about the draft and opens the sign-in screen after expiring the token', async () => {
  await render(<RequestError error={new ApiError(401, 'Unauthorized')} resource="this build" warnAboutDraft />);
  expect(screen.getByRole('alert')).toHaveTextContent(/Continuing clears your unsaved build changes/);
  expect(mockExpire).not.toHaveBeenCalled();
  await fireEvent.press(screen.getByRole('button', { name: 'Sign in again' }));
  await waitFor(() => expect(mockReplace).toHaveBeenCalledWith('/'));
  expect(mockExpire).toHaveBeenCalledTimes(1);
});

test.each([
  [403, 'Your account does not have permission to access this build.'],
  [404, 'Could not find this build.'],
])('HTTP %s offers recovery without expiring the session or retrying the failed request', async (status, message) => {
  const recover = jest.fn();
  const retry = jest.fn();
  await render(<RequestError error={new ApiError(status, 'API detail')} resource="this build"
    recover={{ label: 'Refresh saved builds', onPress: recover }} retry={{ label: 'Retry', onPress: retry }} />);
  expect(screen.getByRole('alert')).toHaveTextContent(message);
  expect(screen.queryByRole('button', { name: 'Retry' })).toBeNull();
  await fireEvent.press(screen.getByRole('button', { name: 'Refresh saved builds' }));
  expect(recover).toHaveBeenCalledTimes(1);
  expect(mockExpire).not.toHaveBeenCalled();
});

test.each([
  [new ApiError(500, 'Internal detail'), 'The server could not complete the request for the parts catalog. Try again.'],
  [new Error('Could not reach the API.'), 'Could not reach the API.'],
])('offers retry while distinguishing server and connection errors (%s)', async (error, message) => {
  const retry = jest.fn();
  await render(<RequestError error={error} resource="the parts catalog" retry={{ label: 'Retry', onPress: retry }} />);
  expect(screen.getByRole('alert')).toHaveTextContent(message);
  await fireEvent.press(screen.getByRole('button', { name: 'Retry' }));
  expect(retry).toHaveBeenCalledTimes(1);
});
