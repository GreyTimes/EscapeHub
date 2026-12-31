import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

describe('searchExternalPuzzle authentication and error handling', () => {
    let searchExternalPuzzle;
    let registerUnauthorizedHandler;
    let subscribeToApiErrors;
    let resetGlobalApiErrorHandlers;

    beforeEach(async () => {
        vi.resetModules();
        vi.stubEnv('VITE_API_BASE_URL', 'http://localhost:8080/api/v1');
        document.cookie = 'XSRF-TOKEN=test-csrf-token; path=/';

        const puzzleApi = await import('../features/puzzle/puzzleApi');
        const errorHandler = await import('../services/apiErrorHandler');

        searchExternalPuzzle = puzzleApi.searchExternalPuzzle;
        registerUnauthorizedHandler = errorHandler.registerUnauthorizedHandler;
        subscribeToApiErrors = errorHandler.subscribeToApiErrors;
        resetGlobalApiErrorHandlers = errorHandler.resetGlobalApiErrorHandlers;

        resetGlobalApiErrorHandlers();
    });

    afterEach(() => {
        document.cookie = 'XSRF-TOKEN=; Max-Age=0; path=/';
        vi.restoreAllMocks();
        vi.unstubAllEnvs();
    });

    it('sends search requests with credentials include and CSRF header', async () => {
        const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
            new Response(
                JSON.stringify({
                    puzzleId: 'puzzle-1',
                    source: 'WIKIDATA',
                    query: 'Mary Shelley',
                    results: [{ id: 'Q47152', title: 'Mary Shelley' }]
                }),
                {
                    status: 200,
                    headers: { 'content-type': 'application/json' }
                }
            )
        );

        const response = await searchExternalPuzzle(
            'session-1',
            'puzzle-1',
            'Mary Shelley'
        );

        expect(response.results[0].id).toBe('Q47152');
        expect(fetchSpy).toHaveBeenCalledTimes(1);

        const [url, init] = fetchSpy.mock.calls[0];
        expect(url).toBe(
            'http://localhost:8080/api/v1/sessions/session-1/puzzles/puzzle-1/search'
        );
        expect(init.method).toBe('POST');
        expect(init.credentials).toBe('include');
        expect(init.headers.get('X-XSRF-TOKEN')).toBe('test-csrf-token');
    });

    it('does not trigger unauthorized handler on failed search (503)', async () => {
        const onUnauthorized = vi.fn();
        const onGlobalError = vi.fn();
        registerUnauthorizedHandler(onUnauthorized);
        subscribeToApiErrors(onGlobalError);

        vi.spyOn(globalThis, 'fetch').mockResolvedValue(
            new Response(
                JSON.stringify({
                    message: 'External data search is currently unavailable.'
                }),
                {
                    status: 503,
                    headers: { 'content-type': 'application/json' }
                }
            )
        );

        await expect(
            searchExternalPuzzle('session-1', 'puzzle-1', 'Mary Shelley')
        ).rejects.toMatchObject({ status: 503 });

        expect(onUnauthorized).not.toHaveBeenCalled();
        expect(onGlobalError).not.toHaveBeenCalled();
    });
});