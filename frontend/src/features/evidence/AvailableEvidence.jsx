import { useCallback, useEffect, useRef, useState } from 'react';

import {
    getAvailableRoomEvidence,
    discoverEvidence
} from './evidenceApi';

import GameState from '../../components/GameState';

function AvailableEvidence({ sessionId, roomId, onProgressChanged, syncVersion = 0 }) {
    const [evidence, setEvidence] = useState([]);
    const [loading, setLoading] = useState(true);
    const [discoveringId, setDiscoveringId] = useState(null);

    const [loadError, setLoadError] = useState(null);
    const [actionError, setActionError] = useState(null);
    const [message, setMessage] = useState(null);

    const [loadedKey, setLoadedKey] = useState(null);

    const requestVersionRef = useRef(0);

    const requestKey = sessionId && roomId
        ? JSON.stringify([sessionId, roomId])
        : null;

    const loadEvidence = useCallback(async () => {
        const requestVersion = ++requestVersionRef.current;

        if (!sessionId || !roomId) {
            setEvidence([]);
            setLoadedKey(null);
            setLoadError(null);
            setActionError(null);
            setMessage(null);
            setDiscoveringId(null);
            setLoading(false);
            return;
        }

        setLoading(true);
        setLoadError(null);
        setActionError(null);
        setMessage(null);

        try {
            const result = await getAvailableRoomEvidence(
                sessionId,
                roomId
            );

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setEvidence(Array.isArray(result) ? result : []);
            setLoadedKey(requestKey);
        } catch (requestError) {
            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setEvidence([]);
            setLoadedKey(requestKey);
            setLoadError(
                requestError.message || 'Failed to load available evidence.'
            );
        } finally {
            if (requestVersion === requestVersionRef.current) {
                setLoading(false);
            }
        }
    }, [sessionId, roomId, requestKey]);

    useEffect(() => {
        loadEvidence();

        return () => {
            requestVersionRef.current++;
        };
    }, [loadEvidence]);

    useEffect(() => {
        if (!sessionId || !roomId || syncVersion === 0) {
            return undefined;
        }

        let cancelled = false;
        const requestVersion = requestVersionRef.current;

        async function syncEvidence() {
            try {
                const result = await getAvailableRoomEvidence(
                    sessionId,
                    roomId
                );

                if (cancelled || requestVersion !== requestVersionRef.current) {
                    return;
                }

                setEvidence(Array.isArray(result) ? result : []);
                setLoadedKey(requestKey);
                setLoadError(null);
            } catch {
                // Keep existing state on transient network failure; polling will retry.
            }
        }

        syncEvidence();

        return () => {
            cancelled = true;
        };
    }, [sessionId, roomId, syncVersion, requestKey]);

    async function handleExamine(evidenceId) {
        const requestVersion = requestVersionRef.current;

        setDiscoveringId(evidenceId);
        setActionError(null);
        setMessage(null);

        try {
            const discovered = await discoverEvidence(
                sessionId,
                evidenceId
            );

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setEvidence((previous) =>
                previous.filter((item) => item.id !== evidenceId)
            );

            setMessage(`Discovered: ${discovered.title}`);
            onProgressChanged?.();
        } catch (requestError) {
            if (requestVersion === requestVersionRef.current) {
                setActionError(
                    requestError.message || 'Failed to examine evidence.'
                );
            }
        } finally {
            if (requestVersion === requestVersionRef.current) {
                setDiscoveringId(null);
            }
        }
    }

    const hasCurrentData = requestKey !== null &&
        loadedKey === requestKey;

    const isInitialLoading = !hasCurrentData;

    return (
        <section className="room-section available-evidence">
            <h4>Available Evidence</h4>

            <button
                type="button"
                onClick={loadEvidence}
                disabled={!requestKey || loading || discoveringId !== null}
            >
                {loading ? 'Loading...' : 'Refresh Evidence'}
            </button>

            {!requestKey ? (
                <GameState
                    variant="unavailable"
                    title="Evidence unavailable"
                    message="A valid mission session and room are required."
                />
            ) : isInitialLoading ? (
                <GameState
                    variant="loading"
                    message="Loading available evidence..."
                />
            ) : loadError ? (
                <GameState
                    variant="error"
                    title="Unable to load evidence"
                    message={loadError}
                    actionLabel="Retry"
                    onAction={loadEvidence}
                />
            ) : (
                <>
                    {loading && (
                        <GameState
                            variant="loading"
                            message="Refreshing available evidence..."
                            compact
                        />
                    )}

                    {actionError && (
                        <GameState
                            variant="error"
                            message={actionError}
                            compact
                        />
                    )}

                    {message && (
                        <p role="status">{message}</p>
                    )}

                    {evidence.length === 0 ? (
                        <GameState
                            variant="empty"
                            title="No undiscovered evidence"
                            message="There are no remaining evidence items to examine in this room."
                        />
                    ) : (
                        <ul>
                            {evidence.map((item) => (
                                <li key={item.id}>
                                    <strong>{item.title}</strong>

                                    <p>{item.description}</p>

                                    <button
                                        type="button"
                                        onClick={() => handleExamine(item.id)}
                                        disabled={discoveringId !== null}
                                    >
                                        {discoveringId === item.id
                                            ? 'Examining...'
                                            : 'Examine'}
                                    </button>
                                </li>
                            ))}
                        </ul>
                    )}
                </>
            )}
        </section>
    );
}

export default AvailableEvidence;