import { useCallback, useEffect, useRef, useState } from 'react';

import EvidenceEntry from './EvidenceEntry';
import { fetchEvidenceJournal } from './evidenceApi';
import GameState from '../../components/GameState';

export default function EvidenceJournal({ sessionId, refreshTrigger = 0, playerNames = {} }) {
    const [entries, setEntries] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);
    const [loadedSessionId, setLoadedSessionId] = useState(null);

    const requestVersionRef = useRef(0);

    const loadJournal = useCallback(async () => {
        const requestVersion = ++requestVersionRef.current;

        if (!sessionId) {
            setEntries([]);
            setLoadedSessionId(null);
            setError(null);
            setLoading(false);
            return;
        }

        setLoading(true);
        setError(null);

        try {
            const data = await fetchEvidenceJournal(sessionId);

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setEntries(Array.isArray(data) ? data : []);
            setLoadedSessionId(sessionId);
        } catch (requestError) {
            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setEntries([]);
            setLoadedSessionId(sessionId);
            setError(
                requestError.message || 'Failed to load discovered evidence.'
            );
        } finally {
            if (requestVersion === requestVersionRef.current) {
                setLoading(false);
            }
        }
    }, [sessionId]);

    useEffect(() => {
        loadJournal();

        return () => {
            requestVersionRef.current++;
        };
    }, [loadJournal, refreshTrigger]);

    const hasCurrentData = Boolean(sessionId) &&
        loadedSessionId === sessionId;

    const isInitialLoading = !hasCurrentData;

    return (
        <section className="evidence-journal">
            <div className="evidence-journal__header">
                <h3>Evidence Journal</h3>

                <button
                    type="button"
                    onClick={loadJournal}
                    disabled={!sessionId || loading}
                >
                    {loading ? 'Refreshing...' : 'Refresh'}
                </button>
            </div>

            {!sessionId ? (
                <GameState
                    variant="unavailable"
                    title="Evidence unavailable"
                    message="An active mission session is required to view evidence."
                />
            ) : isInitialLoading ? (
                <GameState
                    variant="loading"
                    message="Loading discovered evidence..."
                />
            ) : error ? (
                <GameState
                    variant="error"
                    title="Unable to load evidence"
                    message={error}
                    actionLabel="Retry"
                    onAction={loadJournal}
                />
            ) : (
                <>
                    {loading && (
                        <GameState
                            variant="loading"
                            message="Refreshing evidence..."
                            compact
                        />
                    )}

                    {entries.length === 0 ? (
                        <GameState
                            variant="empty"
                            title="No evidence discovered yet"
                            message="Explore the mission and examine clues to build your evidence journal."
                        />
                    ) : (
                        <div className="evidence-journal__list">
                            {entries.map((entry) => (
                                <EvidenceEntry
                                    key={
                                        entry.discoveryId ||
                                        `${entry.evidenceId}-${entry.discoveredAt}`
                                    }
                                    entry={entry}
                                    discoveredByName={playerNames[entry.discoveredByUserId]}
                                />
                            ))}
                        </div>
                    )}
                </>
            )}
        </section>
    );
}