import { afterEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../services/apiErrorHandler';
import {
    CONNECTION_STATUS,
    OFFLINE_AFTER_FAILURES,
    getConnectionState,
    getRetryDelay,
    isConnected,
    isConnectionProblem,
    reportBrowserOffline,
    reportConnectionFailure,
    reportConnectionSuccess,
    resetConnectionState,
    subscribeToConnection
} from '../services/connectionMonitor';

describe('connectionMonitor', () => {
    afterEach(() => {
        resetConnectionState();
    });

    it('starts connected', () => {
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
        expect(getConnectionState().failures).toBe(0);
        expect(isConnected()).toBe(true);
    });

    it('moves to reconnecting on the first failure and offline after repeated failures', () => {
        reportConnectionFailure();

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.RECONNECTING);
        expect(isConnected()).toBe(false);

        for (let i = 1; i < OFFLINE_AFTER_FAILURES; i += 1) {
            reportConnectionFailure();
        }

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.OFFLINE);
        expect(getConnectionState().failures).toBe(OFFLINE_AFTER_FAILURES);
    });

    it('reports a recovery only when the connection was not healthy', () => {
        expect(reportConnectionSuccess()).toBe(false);

        reportConnectionFailure();
        reportConnectionFailure();

        expect(reportConnectionSuccess()).toBe(true);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
        expect(getConnectionState().failures).toBe(0);
        expect(getConnectionState().lastRecoveredAt).not.toBeNull();
        expect(reportConnectionSuccess()).toBe(false);
    });

    it('goes offline immediately when the browser reports it', () => {
        reportBrowserOffline();

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.OFFLINE);

        reportConnectionFailure();

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.OFFLINE);
        expect(reportConnectionSuccess()).toBe(true);
    });

    it('notifies subscribers and stops after unsubscribing', () => {
        const listener = vi.fn();
        const unsubscribe = subscribeToConnection(listener);

        reportConnectionFailure();
        expect(listener).toHaveBeenCalledTimes(1);

        unsubscribe();
        reportConnectionFailure();
        expect(listener).toHaveBeenCalledTimes(1);
    });

    it('keeps notifying other subscribers when one of them throws', () => {
        const broken = vi.fn(() => {
            throw new Error('listener failed');
        });
        const healthy = vi.fn();

        const unsubscribeBroken = subscribeToConnection(broken);
        const unsubscribeHealthy = subscribeToConnection(healthy);

        expect(() => reportConnectionFailure()).not.toThrow();
        expect(healthy).toHaveBeenCalledTimes(1);

        unsubscribeBroken();
        unsubscribeHealthy();
    });

    it('treats network and server failures as connection problems only', () => {
        expect(isConnectionProblem(new TypeError('Failed to fetch'))).toBe(true);
        expect(isConnectionProblem(new ApiError('offline', null, null, { category: 'NETWORK' }))).toBe(true);
        expect(isConnectionProblem(new ApiError('down', 503))).toBe(true);
        expect(isConnectionProblem(Object.assign(new Error('bad gateway'), { status: 502 }))).toBe(true);

        expect(isConnectionProblem(new ApiError('forbidden', 403))).toBe(false);
        expect(isConnectionProblem(new ApiError('not found', 404))).toBe(false);
        expect(isConnectionProblem(new ApiError('expired', 401))).toBe(false);
        expect(isConnectionProblem(new Error('plain error'))).toBe(false);
        expect(isConnectionProblem(null)).toBe(false);
    });

    it('doubles the retry delay after every failure up to a maximum', () => {
        expect(getRetryDelay(0, 3000, 15000)).toBe(3000);
        expect(getRetryDelay(1, 3000, 15000)).toBe(3000);
        expect(getRetryDelay(2, 3000, 15000)).toBe(6000);
        expect(getRetryDelay(3, 3000, 15000)).toBe(12000);
        expect(getRetryDelay(4, 3000, 15000)).toBe(15000);
        expect(getRetryDelay(40, 3000, 15000)).toBe(15000);
    });
});
