import { useCallback, useEffect, useRef, useState } from 'react';
import { getSessionState } from '../services/sessionApi';
import {
    getConnectionState,
    getRetryDelay,
    isConnectionProblem,
    reportBrowserOffline,
    reportConnectionFailure,
    reportConnectionSuccess,
    reportNextRetry,
    resetConnectionState
} from '../services/connectionMonitor';

export const DEFAULT_SYNC_INTERVAL_MS = 3000;
export const DEFAULT_MAX_RETRY_DELAY_MS = 15000;

/**
 * Unified polling hook for automatic multiplayer game state synchronization.
 *
 * - Periodically checks GET /sessions/{sessionId}/state?sinceVersion=...
 * - Prevents overlapping requests (in-flight guard)
 * - Avoids unnecessary UI updates when hasChanges is false
 * - Survives temporary network failures without stopping polling
 * - Cleans up intervals and ignores stale responses on unmount or session exit
 */
export function useSessionSync({
                                   sessionId,
                                   enabled = true,
                                   intervalMs = DEFAULT_SYNC_INTERVAL_MS,
                                   maxRetryDelayMs = DEFAULT_MAX_RETRY_DELAY_MS,
                                   onStateChange,
                                   onReconnect
                               }) {
    const [syncVersion, setSyncVersion] = useState(0);
    const [lastState, setLastState] = useState(null);
    const [syncError, setSyncError] = useState(null);
    const [recoveryCount, setRecoveryCount] = useState(0);

    const stateVersionRef = useRef(null);
    const inFlightRef = useRef(false);
    const activeRef = useRef(false);
    const onStateChangeRef = useRef(onStateChange);
    const onReconnectRef = useRef(onReconnect);
    const runNowRef = useRef(null);

    useEffect(() => {
        onStateChangeRef.current = onStateChange;
    }, [onStateChange]);

    useEffect(() => {
        onReconnectRef.current = onReconnect;
    }, [onReconnect]);

    // Reset tracked version when switching sessions
    useEffect(() => {
        stateVersionRef.current = null;
        setSyncVersion(0);
        setLastState(null);
        setSyncError(null);
        setRecoveryCount(0);
    }, [sessionId]);

    const pollOnce = useCallback(async () => {
        if (!sessionId || !activeRef.current || inFlightRef.current) {
            return null;
        }

        inFlightRef.current = true;

        try {
            const response = await getSessionState(
                sessionId,
                stateVersionRef.current
            );

            if (!activeRef.current || !response) {
                return null;
            }

            setSyncError(null);

            const recovered = reportConnectionSuccess();

            const previousVersion = stateVersionRef.current;
            const nextVersion = response.stateVersion;

            const isInitialSync = previousVersion === null;
            const hasVersionChanged =
                nextVersion !== undefined &&
                nextVersion !== null &&
                nextVersion !== previousVersion;

            if (nextVersion !== undefined && nextVersion !== null) {
                stateVersionRef.current = nextVersion;
            }

            if (recovered) {
                setLastState(response);
                setSyncVersion((prev) => prev + 1);
                setRecoveryCount((prev) => prev + 1);
                onStateChangeRef.current?.(response, { recovered: true });
                onReconnectRef.current?.(response);
                return response;
            }

            // Avoid unnecessary UI updates when nothing changed after initial sync
            if (!isInitialSync && !response.hasChanges && !hasVersionChanged) {
                return response;
            }

            setLastState(response);

            if (!isInitialSync && (response.hasChanges || hasVersionChanged)) {
                setSyncVersion((prev) => prev + 1);
                onStateChangeRef.current?.(response);
            } else if (isInitialSync && response.status && response.status !== 'ACTIVE') {
                onStateChangeRef.current?.(response);
            }

            return response;
        } catch (error) {
            // Temporary network failures should not break the polling loop
            if (activeRef.current) {
                setSyncError(error);

                if (isConnectionProblem(error)) {
                    reportConnectionFailure();
                }
            }
            return null;
        } finally {
            inFlightRef.current = false;
        }
    }, [sessionId]);

    useEffect(() => {
        if (!sessionId || !enabled) {
            activeRef.current = false;
            return undefined;
        }

        activeRef.current = true;

        let timerId = null;
        let cancelled = false;

        function nextDelay() {
            const { failures } = getConnectionState();

            return failures > 0
                ? getRetryDelay(failures, intervalMs, maxRetryDelayMs)
                : intervalMs;
        }

        function schedule(delay) {
            window.clearTimeout(timerId);

            if (cancelled) {
                return;
            }

            timerId = window.setTimeout(run, delay);
            reportNextRetry(Date.now() + delay);
        }

        async function run() {
            window.clearTimeout(timerId);

            await pollOnce();

            schedule(nextDelay());
        }

        function handleOffline() {
            reportBrowserOffline();
        }

        function handleOnline() {
            run();
        }

        runNowRef.current = run;

        window.addEventListener('offline', handleOffline);
        window.addEventListener('online', handleOnline);

        // Initial baseline sync
        run();

        return () => {
            cancelled = true;
            activeRef.current = false;
            runNowRef.current = null;
            window.clearTimeout(timerId);
            window.removeEventListener('offline', handleOffline);
            window.removeEventListener('online', handleOnline);
            resetConnectionState();
        };
    }, [sessionId, enabled, intervalMs, maxRetryDelayMs, pollOnce]);

    const retryNow = useCallback(() => {
        return runNowRef.current?.() ?? Promise.resolve();
    }, []);

    return {
        syncVersion,
        lastState,
        syncError,
        recoveryCount,
        triggerSync: pollOnce,
        retryNow
    };
}

export default useSessionSync;
