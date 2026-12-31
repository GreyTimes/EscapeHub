import { useEffect, useState } from 'react';

import { getSessionResults } from '../../services/sessionApi';
import ObjectiveIcon from '../../components/ObjectiveIcon';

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
        return (
            <section className="mission-results mission-results--state">
                <p>Loading mission results...</p>
            </section>
        );
    }

    if (error) {
        return (
            <section className="mission-results mission-results--state">
                <h2>Mission Completed</h2>
                <p role="alert">{error}</p>
                {onBackToMissions && (
                    <button
                        type="button"
                        className="button button--primary"
                        onClick={onBackToMissions}
                    >
                        Back to Missions
                    </button>
                )}
            </section>
        );
    }

    const contributions = [...results.playerContributions].sort(
        (a, b) =>
            (b.puzzlesSolved + b.evidenceDiscovered) -
            (a.puzzlesSolved + a.evidenceDiscovered)
    );

    return (
        <section className="mission-results">
            <header className="mission-results__hero">
                <span className="mission-results__badge" aria-hidden="true">
                    <ObjectiveIcon kind="done" size={30} />
                </span>

                <span className="app-card__eyebrow">CASE CLOSED</span>

                <h2>Mission Completed!</h2>

                <p>Congratulations, the mission was solved successfully.</p>
            </header>

            <dl className="mission-results__stats">
                <div>
                    <dt>Total time</dt>
                    <dd>{formatDuration(results.totalDurationSeconds)}</dd>
                </div>

                <div>
                    <dt>Puzzles solved</dt>
                    <dd>{results.solvedPuzzles.length}</dd>
                </div>

                <div>
                    <dt>Evidence found</dt>
                    <dd>{results.discoveredEvidence.length}</dd>
                </div>

                <div>
                    <dt>Players</dt>
                    <dd>{results.playerContributions.length}</dd>
                </div>
            </dl>

            <p className="mission-results__times">
                <span>Started: {formatTime(results.startedAt)}</span>
                <span>Completed: {formatTime(results.completedAt)}</span>
            </p>

            <div className="mission-results__grid">
                <section className="mission-results__panel">
                    <h3>Solved Puzzles ({results.solvedPuzzles.length})</h3>

                    {results.solvedPuzzles.length === 0 ? (
                        <p className="mission-results__empty">No puzzles were solved.</p>
                    ) : (
                        <ul className="mission-results__list">
                            {results.solvedPuzzles.map((puzzle) => (
                                <li
                                    key={puzzle.puzzleId}
                                    className={puzzle.finalPuzzle ? 'mission-results__item--final' : undefined}
                                >
                                    <ObjectiveIcon kind="puzzle" size={15} />

                                    <span>
                                        {puzzle.finalPuzzle && <strong>Final: </strong>}
                                        {puzzle.question}

                                        <small>
                                            Solved by {puzzle.solvedByDisplayName ?? 'unknown'}
                                            {' · '}
                                            {puzzle.attemptsUsed === 1
                                                ? '1 attempt'
                                                : `${puzzle.attemptsUsed} attempts`}
                                        </small>
                                    </span>
                                </li>
                            ))}
                        </ul>
                    )}
                </section>

                <section className="mission-results__panel">
                    <h3>Discovered Evidence ({results.discoveredEvidence.length})</h3>

                    {results.discoveredEvidence.length === 0 ? (
                        <p className="mission-results__empty">No evidence was discovered.</p>
                    ) : (
                        <ul className="mission-results__list">
                            {results.discoveredEvidence.map((evidence) => (
                                <li key={evidence.evidenceId}>
                                    <ObjectiveIcon kind="evidence" size={15} />

                                    <span>
                                        {evidence.title}

                                        <small>
                                            Found by {evidence.discoveredByDisplayName ?? 'unknown'}
                                        </small>
                                    </span>
                                </li>
                            ))}
                        </ul>
                    )}
                </section>
            </div>

            <section className="mission-results__panel">
                <h3>Players</h3>

                <table className="mission-results__table">
                    <thead>
                        <tr>
                            <th scope="col">Player</th>
                            <th scope="col">Puzzles solved</th>
                            <th scope="col">Evidence found</th>
                        </tr>
                    </thead>
                    <tbody>
                        {contributions.map((player) => (
                            <tr key={player.userId}>
                                <td>{player.displayName}</td>
                                <td>{player.puzzlesSolved}</td>
                                <td>{player.evidenceDiscovered}</td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            </section>

            {onBackToMissions && (
                <div className="mission-results__actions">
                    <button
                        type="button"
                        className="button button--primary"
                        onClick={onBackToMissions}
                    >
                        Back to Missions
                    </button>
                </div>
            )}
        </section>
    );
}

export default MissionResults;
