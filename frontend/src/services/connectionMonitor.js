import { ApiError } from './apiErrorHandler';

export const CONNECTION_STATUS = Object.freeze({
    CONNECTED: 'connected',
    RECONNECTING: 'reconnecting',
    OFFLINE: 'offline'
});

export const OFFLINE_AFTER_FAILURES = 3;

const INITIAL_STATE = Object.freeze({
    status: CONNECTION_STATUS.CONNECTED,
    failures: 0,
    lastFailureAt: null,
    lastRecoveredAt: null,
    nextRetryAt: null
});

let state = INITIAL_STATE;
const listeners = new Set();

function update(changes) {
    state = Object.freeze({ ...state, ...changes });

    for (const listener of listeners) {
        try {
            listener(state);
        } catch {
            continue;
        }
    }
}

export function getConnectionState() {
    return state;
}

export function subscribeToConnection(listener) {
    if (typeof listener !== 'function') {
        return () => {};
    }

    listeners.add(listener);

    return () => {
        listeners.delete(listener);
    };
}

export function isConnected() {
    return state.status === CONNECTION_STATUS.CONNECTED;
}

export function isConnectionProblem(error) {
    if (!error) {
        return false;
    }

    if (error instanceof ApiError) {
        return error.isNetworkError || error.isServerError;
    }

    if (error instanceof TypeError || error.name === 'AbortError') {
        return true;
    }

    if (typeof error.status === 'number') {
        return error.status >= 500;
    }

    return false;
}

export function reportConnectionFailure({ nextRetryAt = null } = {}) {
    const failures = state.failures + 1;

    update({
        failures,
        status: failures >= OFFLINE_AFTER_FAILURES || state.status === CONNECTION_STATUS.OFFLINE
            ? CONNECTION_STATUS.OFFLINE
            : CONNECTION_STATUS.RECONNECTING,
        lastFailureAt: Date.now(),
        nextRetryAt
    });

    return failures;
}

export function reportBrowserOffline() {
    update({
        status: CONNECTION_STATUS.OFFLINE,
        lastFailureAt: Date.now()
    });
}

export function reportNextRetry(nextRetryAt) {
    if (state.status !== CONNECTION_STATUS.CONNECTED) {
        update({ nextRetryAt });
    }
}

export function reportConnectionSuccess() {
    if (state.status === CONNECTION_STATUS.CONNECTED && state.failures === 0) {
        return false;
    }

    update({
        status: CONNECTION_STATUS.CONNECTED,
        failures: 0,
        lastRecoveredAt: Date.now(),
        nextRetryAt: null
    });

    return true;
}

export function resetConnectionState() {
    if (state === INITIAL_STATE) {
        return;
    }

    update(INITIAL_STATE);
}

export function getRetryDelay(failures, baseDelayMs, maxDelayMs) {
    if (failures <= 0) {
        return baseDelayMs;
    }

    const delay = baseDelayMs * 2 ** (failures - 1);

    return Math.min(delay, maxDelayMs);
}
