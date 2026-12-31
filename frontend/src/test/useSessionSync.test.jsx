import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, renderHook } from '@testing-library/react';

import useSessionSync from '../hooks/useSessionSync';
import * as sessionApi from '../services/sessionApi';

describe('useSessionSync', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        cleanup();
        vi.restoreAllMocks();
        vi.useRealTimers();
    });

    it('polls periodically with sinceVersion and triggers updates only when stateVersion changes', async () => {
        const onStateChange = vi.fn();

        const getStateSpy = vi
            .spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 1,
                status: 'ACTIVE',
                hasChanges: false
            })
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 1,
                status: 'ACTIVE',
                hasChanges: false
            })
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 2,
                status: 'ACTIVE',
                hasChanges: true
            });

        const { result } = renderHook(() =>
            useSessionSync({
                sessionId: 'session-1',
                enabled: true,
                intervalMs: 3000,
                onStateChange
            })
        );

        // Initial baseline sync
        await act(async () => {
            await Promise.resolve();
        });

        expect(getStateSpy).toHaveBeenNthCalledWith(1, 'session-1', null);
        expect(result.current.syncVersion).toBe(0);
        expect(onStateChange).not.toHaveBeenCalled();

        // Second poll: no changes -> avoids unnecessary UI updates
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });

        expect(getStateSpy).toHaveBeenNthCalledWith(2, 'session-1', 1);
        expect(result.current.syncVersion).toBe(0);
        expect(onStateChange).not.toHaveBeenCalled();

        // Third poll: stateVersion changed -> notifies UI
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });

        expect(getStateSpy).toHaveBeenNthCalledWith(3, 'session-1', 1);
        expect(result.current.syncVersion).toBe(1);
        expect(onStateChange).toHaveBeenCalledTimes(1);
        expect(onStateChange).toHaveBeenCalledWith(
            expect.objectContaining({ stateVersion: 2, hasChanges: true })
        );
    });

    it('prevents overlapping polling requests while a request is in flight', async () => {
        let resolveSlowRequest;
        const slowPromise = new Promise((resolve) => {
            resolveSlowRequest = resolve;
        });

        const getStateSpy = vi
            .spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 1,
                status: 'ACTIVE',
                hasChanges: false
            })
            .mockReturnValueOnce(slowPromise)
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 3,
                status: 'ACTIVE',
                hasChanges: true
            });

        const { result } = renderHook(() =>
            useSessionSync({
                sessionId: 'session-1',
                enabled: true,
                intervalMs: 3000
            })
        );

        await act(async () => {
            await Promise.resolve();
        });
        expect(getStateSpy).toHaveBeenCalledTimes(1);

        // Start slow second request
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });
        expect(getStateSpy).toHaveBeenCalledTimes(2);

        // Advance another interval while second request is still pending -> skipped
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });
        expect(getStateSpy).toHaveBeenCalledTimes(2);

        // Complete slow request
        await act(async () => {
            resolveSlowRequest({
                sessionId: 'session-1',
                stateVersion: 2,
                status: 'ACTIVE',
                hasChanges: true
            });
            await slowPromise;
        });
        expect(result.current.syncVersion).toBe(1);

        // Next interval can now poll normally with updated stateVersion
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });
        expect(getStateSpy).toHaveBeenNthCalledWith(3, 'session-1', 2);
    });

    it('stops polling when leaving the session or unmounting', async () => {
        const getStateSpy = vi
            .spyOn(sessionApi, 'getSessionState')
            .mockResolvedValue({
                sessionId: 'session-1',
                stateVersion: 1,
                status: 'ACTIVE',
                hasChanges: false
            });

        const { rerender, unmount } = renderHook(
            ({ enabled }) =>
                useSessionSync({
                    sessionId: 'session-1',
                    enabled,
                    intervalMs: 3000
                }),
            { initialProps: { enabled: true } }
        );

        await act(async () => {
            await Promise.resolve();
        });
        expect(getStateSpy).toHaveBeenCalledTimes(1);

        // Disable polling (e.g., player left session)
        rerender({ enabled: false });

        await act(async () => {
            await vi.advanceTimersByTimeAsync(9000);
        });
        expect(getStateSpy).toHaveBeenCalledTimes(1);

        unmount();
    });

    it('survives temporary network failures and recovers on subsequent polls', async () => {
        const onStateChange = vi.fn();

        const getStateSpy = vi
            .spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 1,
                status: 'ACTIVE',
                hasChanges: false
            })
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 2,
                status: 'ACTIVE',
                hasChanges: true
            });

        const { result } = renderHook(() =>
            useSessionSync({
                sessionId: 'session-1',
                enabled: true,
                intervalMs: 3000,
                onStateChange
            })
        );

        await act(async () => {
            await Promise.resolve();
        });
        expect(result.current.syncError).toBeNull();

        // Temporary network failure
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });
        expect(result.current.syncError).toBeInstanceOf(Error);
        expect(onStateChange).not.toHaveBeenCalled();

        // Recovers automatically on next poll
        await act(async () => {
            await vi.advanceTimersByTimeAsync(3000);
        });
        expect(getStateSpy).toHaveBeenCalledTimes(3);
        expect(result.current.syncError).toBeNull();
        expect(result.current.syncVersion).toBe(1);
        expect(onStateChange).toHaveBeenCalledTimes(1);
    });

    it('supports immediate sync via triggerSync after a local action', async () => {
        const getStateSpy = vi
            .spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 1,
                status: 'ACTIVE',
                hasChanges: false
            })
            .mockResolvedValueOnce({
                sessionId: 'session-1',
                stateVersion: 2,
                status: 'ACTIVE',
                hasChanges: true
            });

        const { result } = renderHook(() =>
            useSessionSync({
                sessionId: 'session-1',
                enabled: true,
                intervalMs: 3000
            })
        );

        await act(async () => {
            await Promise.resolve();
        });
        expect(getStateSpy).toHaveBeenCalledTimes(1);

        // Trigger immediate sync without waiting for timer
        await act(async () => {
            await result.current.triggerSync();
        });

        expect(getStateSpy).toHaveBeenNthCalledWith(2, 'session-1', 1);
        expect(result.current.syncVersion).toBe(1);
    });
});