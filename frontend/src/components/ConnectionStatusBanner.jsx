import { useEffect, useRef, useState } from 'react';

import useConnectionStatus from '../hooks/useConnectionStatus';
import { CONNECTION_STATUS } from '../services/connectionMonitor';

import '../styles/connection.css';

export const RECONNECTED_NOTICE_MS = 4000;

function ConnectionStatusBanner({ onRetry }) {
    const { status, failures, lastRecoveredAt } = useConnectionStatus();
    const [showRecovered, setShowRecovered] = useState(false);
    const [retrying, setRetrying] = useState(false);
    const seenRecoveryRef = useRef(lastRecoveredAt);

    useEffect(() => {
        if (!lastRecoveredAt || lastRecoveredAt === seenRecoveryRef.current) {
            return undefined;
        }

        seenRecoveryRef.current = lastRecoveredAt;
        setShowRecovered(true);

        const timerId = window.setTimeout(() => {
            setShowRecovered(false);
        }, RECONNECTED_NOTICE_MS);

        return () => {
            window.clearTimeout(timerId);
        };
    }, [lastRecoveredAt]);

    useEffect(() => {
        if (status !== CONNECTION_STATUS.CONNECTED) {
            setShowRecovered(false);
        }
    }, [status]);

    async function handleRetry() {
        if (!onRetry || retrying) {
            return;
        }

        setRetrying(true);

        try {
            await onRetry();
        } finally {
            setRetrying(false);
        }
    }

    if (status === CONNECTION_STATUS.RECONNECTING) {
        return (
            <div
                className="connection-banner connection-banner--reconnecting"
                role="status"
                aria-live="polite"
            >
                <span className="connection-banner__dot" aria-hidden="true" />
                <div className="connection-banner__text">
                    <strong>Connection lost. Reconnecting...</strong>
                    <span>Your progress is saved on the server.</span>
                </div>
            </div>
        );
    }

    if (status === CONNECTION_STATUS.OFFLINE) {
        return (
            <div
                className="connection-banner connection-banner--offline"
                role="alert"
            >
                <span className="connection-banner__dot" aria-hidden="true" />
                <div className="connection-banner__text">
                    <strong>You are offline.</strong>
                    <span>
                        {failures > 0
                            ? `Still trying to reconnect (attempt ${failures}). `
                            : 'Waiting for the network to come back. '}
                        Answers are not sent until the connection returns.
                    </span>
                </div>

                {onRetry && (
                    <button
                        type="button"
                        className="button button--secondary connection-banner__retry"
                        onClick={handleRetry}
                        disabled={retrying}
                    >
                        {retrying ? 'Checking...' : 'Retry now'}
                    </button>
                )}
            </div>
        );
    }

    if (showRecovered) {
        return (
            <div
                className="connection-banner connection-banner--recovered"
                role="status"
                aria-live="polite"
            >
                <span className="connection-banner__dot" aria-hidden="true" />
                <div className="connection-banner__text">
                    <strong>Reconnected.</strong>
                    <span>Your game has been restored from the server.</span>
                </div>
            </div>
        );
    }

    return null;
}

export default ConnectionStatusBanner;
