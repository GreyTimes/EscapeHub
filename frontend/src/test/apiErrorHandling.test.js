import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

describe('Global API Error Handling', () => {
    let apiRequest;
    let ApiError;
    let API_ERROR_CATEGORY;
    let registerUnauthorizedHandler;
    let subscribeToApiErrors;
    let resetGlobalApiErrorHandlers;

    beforeEach(async () => {
        vi.resetModules();
        vi.stubEnv('VITE_API_BASE_URL', 'http://localhost:8080/api');

        const apiModule = await import('../services/api');
        const handlerModule = await import('../services/apiErrorHandler');

        apiRequest = apiModule.apiRequest;
        ApiError = apiModule.ApiError;
        API_ERROR_CATEGORY = handlerModule.API_ERROR_CATEGORY;
        registerUnauthorizedHandler = handlerModule.registerUnauthorizedHandler;
        subscribeToApiErrors = handlerModule.subscribeToApiErrors;
        resetGlobalApiErrorHandlers = handlerModule.resetGlobalApiErrorHandlers;

        resetGlobalApiErrorHandlers();
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllEnvs();
    });

    it('handles 401 Unauthorized and triggers the unauthorized handler', async () => {
        const onUnauthorized = vi.fn();
        registerUnauthorizedHandler(onUnauthorized);

        vi.spyOn(globalThis, 'fetch').mockResolvedValue(
            new Response(JSON.stringify({ message: 'Session expired' }), {
                status: 401,
                headers: { 'content-type': 'application/json' }
            })
        );

        await expect(apiRequest('/missions')).rejects.toMatchObject({
            name: 'ApiError',
            status: 401,
            category: API_ERROR_CATEGORY.UNAUTHORIZED,
            isUnauthorized: true,
            message: 'Session expired'
        });

        expect(onUnauthorized).toHaveBeenCalledTimes(1);
    });

    it('handles 403 Forbidden with a safe user-friendly message', async () => {
        vi.spyOn(globalThis, 'fetch').mockResolvedValue(
            new Response(JSON.stringify({ message: 'Access denied' }), {
                status: 403,
                headers: { 'content-type': 'application/json' }
            })
        );

        await expect(apiRequest('/teams/1')).rejects.toMatchObject({
            status: 403,
            category: API_ERROR_CATEGORY.FORBIDDEN,
            isForbidden: true,
            message: 'Access denied'
        });
    });

    it('handles 400 validation errors and preserves safe validation message', async () => {
        vi.spyOn(globalThis, 'fetch').mockResolvedValue(
            new Response(JSON.stringify({ message: 'Team name is required.' }), {
                status: 400,
                headers: { 'content-type': 'application/json' }
            })
        );

        await expect(apiRequest('/teams')).rejects.toMatchObject({
            status: 400,
            category: API_ERROR_CATEGORY.VALIDATION,
            isValidationError: true,
            message: 'Team name is required.'
        });
    });

    it('handles 500 server errors and hides internal backend details', async () => {
        vi.spyOn(globalThis, 'fetch').mockResolvedValue(
            new Response(
                JSON.stringify({
                    message: 'org.springframework.dao.DataAccessException: SQL error'
                }),
                {
                    status: 500,
                    headers: { 'content-type': 'application/json' }
                }
            )
        );

        await expect(apiRequest('/missions')).rejects.toMatchObject({
            status: 500,
            category: API_ERROR_CATEGORY.SERVER,
            isServerError: true,
            message: 'Something went wrong on our end. Please try again later.'
        });
    });

    it('handles network failures when backend is unreachable', async () => {
        vi.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('Failed to fetch'));

        await expect(apiRequest('/health')).rejects.toMatchObject({
            status: null,
            category: API_ERROR_CATEGORY.NETWORK,
            isNetworkError: true,
            message: 'Unable to reach the server. Please check your connection and try again.'
        });
    });

    it('notifies subscribers and still propagates ApiError even if a subscriber throws', async () => {
        const brokenSubscriber = vi.fn(() => {
            throw new Error('Listener failure');
        });
        const healthySubscriber = vi.fn();

        subscribeToApiErrors(brokenSubscriber);
        subscribeToApiErrors(healthySubscriber);

        vi.spyOn(globalThis, 'fetch').mockResolvedValue(
            new Response(JSON.stringify({ message: 'Not found' }), {
                status: 404,
                headers: { 'content-type': 'application/json' }
            })
        );

        await expect(apiRequest('/missing')).rejects.toBeInstanceOf(ApiError);
        expect(brokenSubscriber).toHaveBeenCalledTimes(1);
        expect(healthySubscriber).toHaveBeenCalledTimes(1);
    });
});