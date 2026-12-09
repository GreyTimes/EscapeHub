import { useState } from 'react';

import { PLAY_MODES, startSession } from '../../services/sessionApi';

function PlayModeSelector({
    missionId,
    missionVersionId,
    missionTitle,
    missionDescription,
    onSoloStarted,
    onTeamSelected
}) {

    const [selectedMode, setSelectedMode] = useState(null);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState(null);

    async function handleSolo() {

        setSelectedMode(PLAY_MODES.SOLO);
        setError(null);
        setLoading(true);

        try {
            const session = await startSession(
                missionId,
                missionVersionId,
                PLAY_MODES.SOLO
            );

            onSoloStarted?.(session);

        } catch (requestError) {
            setError(requestError.message);

        } finally {
            setLoading(false);
        }
    }

    function handleTeam() {
        setSelectedMode(PLAY_MODES.TEAM);
        setError(null);

        onTeamSelected?.();
    }

    if (!missionId || !missionVersionId) {
        return <p className="app-card">Select a mission first.</p>;
    }

    return (
        <section className="play-mode">
            <header className="play-mode__header">
                <span className="app-card__eyebrow">CHOOSE HOW TO PLAY</span>

                <h2>
                    How do you want to play{missionTitle ? ` "${missionTitle}"` : ''}?
                </h2>

                {missionDescription && (
                    <p className="play-mode__description">{missionDescription}</p>
                )}
            </header>

            <div className="play-mode__options">
                <button
                    type="button"
                    className="play-mode__option play-mode__option--solo"
                    onClick={handleSolo}
                    disabled={loading}
                    aria-label={loading ? 'Starting...' : 'Solo'}
                >
                    <span className="play-mode__icon" aria-hidden="true">
                        <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                            <circle cx="12" cy="8" r="4" />
                            <path d="M4 21a8 8 0 0 1 16 0" />
                        </svg>
                    </span>

                    <span className="play-mode__title">
                        {loading ? 'Starting...' : 'Solo'}
                    </span>

                    <span className="play-mode__text">
                        Investigate on your own and set your own pace.
                        The mission starts right away.
                    </span>
                </button>

                <button
                    type="button"
                    className="play-mode__option play-mode__option--team"
                    onClick={handleTeam}
                    disabled={loading}
                    aria-label="Team"
                >
                    <span className="play-mode__icon" aria-hidden="true">
                        <svg viewBox="0 0 24 24" width="28" height="28" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
                            <circle cx="9" cy="8" r="3.5" />
                            <circle cx="17" cy="9" r="2.8" />
                            <path d="M2.5 20a6.5 6.5 0 0 1 13 0" />
                            <path d="M15 14.2a5.5 5.5 0 0 1 6.5 5.8" />
                        </svg>
                    </span>

                    <span className="play-mode__title">Team</span>

                    <span className="play-mode__text">
                        Split up, share evidence and solve puzzles together
                        with your team from a shared lobby.
                    </span>
                </button>
            </div>

            {selectedMode === PLAY_MODES.TEAM && !onTeamSelected && (
                <p className="play-mode__note">
                    Team missions are started by your team leader from the team lobby.
                </p>
            )}

            {error && (
                <p className="play-mode__error" role="alert">
                    {error}
                </p>
            )}
        </section>
    );
}

export default PlayModeSelector;
