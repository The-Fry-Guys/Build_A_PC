import {
    createBuildReview,
    deleteBuildReview,
    getBuildReviews,
} from '../api';
import { tokenStore } from '../tokenStore';

/** Unit tests for build review API helpers. */
describe('build review API functions', () => {
    const originalApiUrl = process.env.EXPO_PUBLIC_API_URL;
    const originalFetch = global.fetch;

    beforeEach(() => {
        process.env.EXPO_PUBLIC_API_URL = 'http://localhost:8080/api/v1';
        jest.restoreAllMocks();
        jest.spyOn(tokenStore, 'get').mockResolvedValue('test-jwt');
    });

    afterAll(() => {
        process.env.EXPO_PUBLIC_API_URL = originalApiUrl;
        global.fetch = originalFetch;
    });

    /** Verifies that getBuildReviews requests the expected paginated endpoint for a build. */
    test('getBuildReviews fetches paginated reviews for a build', async () => {
        const mockPage = {
            content: [
                {
                    id: 'rev-1',
                    build_id: 'build-1',
                    user_id: 'user-2',
                    author_display_name: 'Sam',
                    rating: 8,
                    comment: 'Great value!',
                    created_at: '2026-11-21T00:00:00Z',
                },
            ],
            page: 1,
            size: 5,
            totalElements: 6,
            totalPages: 2,
        };

        const fetchMock = jest.fn().mockResolvedValue({
            ok: true,
            status: 200,
            json: async () => mockPage,
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        const result = await getBuildReviews('build-1', { page: 1, size: 5 });

        expect(result).toEqual(mockPage);
        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('http://localhost:8080/api/v1/builds/build-1/reviews?page=1&size=5');
        expect(init.method).toBe('GET');
    });

    /** Verifies that createBuildReview sends a POST request with the JSON rating and comment payload. */
    test('createBuildReview sends POST with rating and comment JSON body', async () => {
        const created = {
            id: 'rev-2',
            build_id: 'build-1',
            user_id: 'user-1',
            author_display_name: 'Alex',
            rating: 9,
            comment: 'Clean cable management',
            created_at: '2026-11-24T00:00:00Z',
        };

        const fetchMock = jest.fn().mockResolvedValue({
            ok: true,
            status: 201,
            json: async () => created,
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        const result = await createBuildReview('build-1', {
            rating: 9,
            comment: 'Clean cable management',
        });

        expect(result).toEqual(created);
        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('http://localhost:8080/api/v1/builds/build-1/reviews');
        expect(init.method).toBe('POST');
        expect((init.headers as Headers).get('Content-Type')).toBe('application/json');
        expect(JSON.parse(init.body)).toEqual({
            rating: 9,
            comment: 'Clean cable management',
        });
    });

    /** Verifies that deleteBuildReview succeeds on 204 No Content (empty body) and surfaces 403 Forbidden errors. */
    test('deleteBuildReview handles 204 No Content and surfaces 403 Forbidden', async () => {
        const fetchMock = jest
            .fn()
            .mockResolvedValueOnce({
                ok: true,
                status: 204,
                json: async () => {
                    throw new SyntaxError('Unexpected end of JSON input');
                },
            })
            .mockResolvedValueOnce({
                ok: false,
                status: 403,
                json: async () => ({ detail: 'You do not have permission to delete this review.' }),
            });
        global.fetch = fetchMock as unknown as typeof fetch;

        await expect(deleteBuildReview('build-1', 'rev-1')).resolves.toBeUndefined();

        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('http://localhost:8080/api/v1/builds/build-1/reviews/rev-1');
        expect(init.method).toBe('DELETE');

        await expect(deleteBuildReview('build-1', 'rev-2')).rejects.toMatchObject({
            status: 403,
            message: 'You do not have permission to delete this review.',
        });
    });
});