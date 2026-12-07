import { useCallback, useEffect, useRef, useState } from 'react';
import { getSessionState } from '../services/sessionApi';

export const DEFAULT_SYNC_INTERVAL_MS = 3000;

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
                                   onStateChange
                               }) {
    const [syncVersion, setSyncVersion] = useState(0);
    const [lastState, setLastState] = useState(null);
    const [syncError, setSyncError] = useState(null);

    const stateVersionRef = useRef(null);
    const inFlightRef = useRef(false);
    const activeRef = useRef(false);
    const onStateChangeRef = useRef(onStateChange);

    useEffect(() => {
        onStateChangeRef.current = onStateChange;
    }, [onStateChange]);

    // Reset tracked version when switching sessions
    useEffect(() => {
        stateVersionRef.current = null;
        setSyncVersion(0);
        setLastState(null);
        setSyncError(null);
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

        // Initial baseline sync
        pollOnce();

        const intervalId = window.setInterval(() => {
            pollOnce();
        }, intervalMs);

        return () => {
            activeRef.current = false;
            window.clearInterval(intervalId);
        };
    }, [sessionId, enabled, intervalMs, pollOnce]);

    return {
        syncVersion,
        lastState,
        syncError,
        triggerSync: pollOnce
    };
}

export default useSessionSync;