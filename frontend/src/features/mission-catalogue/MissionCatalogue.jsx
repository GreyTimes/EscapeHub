
import { useEffect, useState } from 'react';
import { getAvailableMissions } from '../../services/missionApi';

function MissionCatalogue({ onSelectMission }) {
    const [missions, setMissions] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(null);
    const [refreshAttempt, setRefreshAttempt] = useState(0);

    useEffect(() => {
        let cancelled = false;

        async function loadMissions() {
            setLoading(true);
            setError(null);

            try {
                const data = await getAvailableMissions();

                if (!cancelled) {
                    setMissions(Array.isArray(data) ? data : []);
                }
            } catch (requestError) {
                if (!cancelled) {
                    setError(
                        requestError.message || 'Failed to load missions.'
                    );
                }
            } finally {
                if (!cancelled) {
                    setLoading(false);
                }
            }
        }

        loadMissions();

        return () => {
            cancelled = true;
        };
    }, [refreshAttempt]);

    function handleRefresh() {
        setRefreshAttempt((previous) => previous + 1);
    }

    return (
        <section className="mission-catalogue">
            <header className="mission-catalogue__header">
                <div>
                    <span className="mission-catalogue__eyebrow">
                        ESCAPEHUB / MISSION ARCHIVE
                    </span>

                    <h2>Choose Your Investigation</h2>

                    <p>
                        Every mystery has a story. Every room holds a clue.
                        Choose a mission and uncover what lies beneath.
                    </p>
                </div>

                <div className="mission-catalogue__header-actions">
                    {!loading && !error && (
                        <span className="mission-catalogue__count">
                            {missions.length} {
                            missions.length === 1
                                ? 'MISSION'
                                : 'MISSIONS'
                        } AVAILABLE
                        </span>
                    )}

                    <button
                        className="button button--secondary"
                        type="button"
                        onClick={handleRefresh}
                        disabled={loading}
                    >
                        {loading ? 'Loading...' : 'Refresh'}
                    </button>
                </div>
            </header>

            {loading ? (
                <div className="mission-catalogue__state">
                    <div className="mission-catalogue__loader" />
                    <h3>Loading investigations</h3>
                    <p>Retrieving available missions...</p>
                </div>
            ) : error ? (
                <div className="mission-catalogue__state mission-catalogue__state--error">
                    <h3>Unable to load missions</h3>
                    <p>{error}</p>

                    <button
                        className="button button--primary"
                        type="button"
                        onClick={handleRefresh}
                    >
                        Try Again
                    </button>
                </div>
            ) : missions.length === 0 ? (
                <div className="mission-catalogue__state">
                    <div className="mission-catalogue__empty-icon">
                        ?
                    </div>

                    <h3>No investigations available</h3>
                    <p>
                        There are currently no missions available.
                        Check again later.
                    </p>
                </div>
            ) : (
                <div className="mission-catalogue__grid">
                    {missions.map((mission, index) => (
                        <article
                            className="mission-card"
                            key={mission.missionId}
                        >
                            <div className="mission-card__art">
                                <span className="mission-card__number">
                                    {String(index + 1).padStart(2, '0')}
                                </span>

                                <span className="mission-card__symbol">
                                    {String(index + 1).padStart(2, '0')}
                                </span>

                                <span className="mission-card__tag">
                                    INVESTIGATION
                                </span>
                            </div>

                            <div className="mission-card__content">
                                <h3>{mission.title}</h3>

                                <p>
                                    {mission.description ||
                                        'No description available for this mission.'}
                                </p>

                                <div className="mission-card__footer">
                                    <span>
                                        Available to investigate
                                    </span>

                                    <button
                                        className="button button--primary"
                                        type="button"
                                        onClick={() =>
                                            onSelectMission(mission)
                                        }
                                    >
                                        Select Mission
                                        <span aria-hidden="true">→</span>
                                    </button>
                                </div>
                            </div>
                        </article>
                    ))}
                </div>
            )}
        </section>
    );
}

export default MissionCatalogue;
