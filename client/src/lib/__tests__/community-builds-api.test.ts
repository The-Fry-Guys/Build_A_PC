import { ApiError, getCommunityBuilds } from '../api';
import { tokenStore } from '../tokenStore';

/** Unit tests for getCommunityBuilds covering query formatting, auth headers, and API error handling. */
describe('getCommunityBuilds', () => {
    const originalApiUrl = process.env.EXPO_PUBLIC_API_URL;
    const originalFetch = global.fetch;

    beforeEach(() => {
        process.env.EXPO_PUBLIC_API_URL = 'http://localhost:8080/api/v1';
        jest.restoreAllMocks();
    });

    afterAll(() => {
        process.env.EXPO_PUBLIC_API_URL = originalApiUrl;
        global.fetch = originalFetch;
    });

    /** Verifies that search queries are trimmed, pagination params are appended, and the bearer token is sent. */
    test('sends trimmed query, pagination params, and bearer token', async () => {
        jest.spyOn(tokenStore, 'get').mockResolvedValue('test-jwt');

        const mockPage = {
            content: [
                {
                    build_id: 'build-1',
                    user_id: 'user-1',
                    author_display_name: 'Alex',
                    name: 'Airflow Rig',
                    budget: 1500,
                    total_price: 1420.5,
                    average_rating: 9.0,
                    review_count: 2,
                    created_at: '2026-11-20T00:00:00Z',
                },
            ],
            page: 0,
            size: 10,
            totalElements: 1,
            totalPages: 1,
        };

        const fetchMock = jest.fn().mockResolvedValue({
            ok: true,
            status: 200,
            json: async () => mockPage,
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        const result = await getCommunityBuilds({ q: '  Airflow  ', page: 0, size: 10 });

        expect(result).toEqual(mockPage);
        expect(fetchMock).toHaveBeenCalledTimes(1);

        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('http://localhost:8080/api/v1/builds/community?q=Airflow&page=0&size=10');
        expect(init.method).toBe('GET');
        expect((init.headers as Headers).get('Authorization')).toBe('Bearer test-jwt');
    });

    /** Verifies that missing credentials fail fast with a 401 ApiError without making a network request. */
    test('throws 401 ApiError when no token is stored', async () => {
        jest.spyOn(tokenStore, 'get').mockResolvedValue(null);
        const fetchMock = jest.fn();
        global.fetch = fetchMock as unknown as typeof fetch;

        await expect(getCommunityBuilds({ q: '', page: 0 })).rejects.toMatchObject({
            name: 'ApiError',
            status: 401,
        });
        expect(fetchMock).not.toHaveBeenCalled();
    });

    /** Verifies that non-2xx server responses surface the problem detail inside an ApiError. */
    test('throws ApiError with problem detail when server returns an error', async () => {
        jest.spyOn(tokenStore, 'get').mockResolvedValue('test-jwt');
        global.fetch = jest.fn().mockResolvedValue({
            ok: false,
            status: 500,
            json: async () => ({ detail: 'Database unavailable' }),
        }) as unknown as typeof fetch;

        await expect(getCommunityBuilds({ q: '', page: 0 })).rejects.toThrow(ApiError);
        await expect(getCommunityBuilds({ q: '', page: 0 })).rejects.toMatchObject({
            status: 500,
            message: 'Database unavailable',
        });
    });
});