import { useEffect, useState } from 'react';

import { getSessionResults } from '../../services/sessionApi';

function formatDuration(totalSeconds) {
    const seconds = Math.max(0, Number(totalSeconds) || 0);
    const hours = Math.floor(seconds / 3600);
    const minutes = Math.floor((seconds % 3600) / 60);
    const rest = seconds % 60;

    if (hours > 0) {
        return `${hours}h ${minutes}m ${rest}s`;
    }

    return `${minutes}m ${rest}s`;
}

function formatTime(value) {
    return value ? new Date(value).toLocaleString() : '-';
}

function MissionResults({ sessionId, onBackToMissions }) {
    const [results, setResults] = useState(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);

    useEffect(() => {
        let cancelled = false;

        async function loadResults() {
            setLoading(true);
            setError(null);

            try {
                const data = await getSessionResults(sessionId);

                if (!cancelled) {
                    setResults(data);
                }
            } catch (requestError) {
                if (!cancelled) {
                    setError(requestError.message);
                }
            } finally {
                if (!cancelled) {
                    setLoading(false);
                }
            }
        }

        loadResults();

        return () => {
            cancelled = true;
        };
    }, [sessionId]);

    if (loading) {
        return <p>Loading mission results...</p>;
    }

    if (error) {
        return (
            <section>
                <h2>Mission Completed</h2>
                <p role="alert">{error}</p>
                {onBackToMissions && (
                    <button type="button" onClick={onBackToMissions}>
                        Back to Missions
                    </button>
                )}
            </section>
        );
    }

    return (
        <section>
            <h2>Mission Completed!</h2>

            <p>Congratulations, the mission was solved successfully.</p>

            <p>
                <strong>Total time:</strong> {formatDuration(results.totalDurationSeconds)}
            </p>
            <p>
                <strong>Started:</strong> {formatTime(results.startedAt)}
                {' · '}
                <strong>Completed:</strong> {formatTime(results.completedAt)}
            </p>

            <h3>Solved Puzzles ({results.solvedPuzzles.length})</h3>
            {results.solvedPuzzles.length === 0 ? (
                <p>No puzzles were solved.</p>
            ) : (
                <ul>
                    {results.solvedPuzzles.map((puzzle) => (
                        <li key={puzzle.puzzleId}>
                            {puzzle.finalPuzzle && <strong>Final: </strong>}
                            {puzzle.question}
                            {' '}
                            <small>
                                (solved by {puzzle.solvedByDisplayName ?? 'unknown'},
                                {' '}attempts: {puzzle.attemptsUsed})
                            </small>
                        </li>
                    ))}
                </ul>
            )}

            <h3>Discovered Evidence ({results.discoveredEvidence.length})</h3>
            {results.discoveredEvidence.length === 0 ? (
                <p>No evidence was discovered.</p>
            ) : (
                <ul>
                    {results.discoveredEvidence.map((evidence) => (
                        <li key={evidence.evidenceId}>
                            {evidence.title}
                            {' '}
                            <small>
                                (found by {evidence.discoveredByDisplayName ?? 'unknown'})
                            </small>
                        </li>
                    ))}
                </ul>
            )}

            <h3>Players</h3>
            <table>
                <thead>
                    <tr>
                        <th style={{ textAlign: 'left', paddingRight: '16px' }}>Player</th>
                        <th style={{ paddingRight: '16px' }}>Puzzles solved</th>
                        <th>Evidence found</th>
                    </tr>
                </thead>
                <tbody>
                    {results.playerContributions.map((player) => (
                        <tr key={player.userId}>
                            <td style={{ paddingRight: '16px' }}>{player.displayName}</td>
                            <td style={{ textAlign: 'center' }}>{player.puzzlesSolved}</td>
                            <td style={{ textAlign: 'center' }}>{player.evidenceDiscovered}</td>
                        </tr>
                    ))}
                </tbody>
            </table>

            {onBackToMissions && (
                <p>
                    <button type="button" onClick={onBackToMissions}>
                        Back to Missions
                    </button>
                </p>
            )}
        </section>
    );
}

export default MissionResults;
