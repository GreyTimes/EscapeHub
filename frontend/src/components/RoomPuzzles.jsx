import React from 'react';

export function RoomPuzzles({
                                missionConfig,
                                currentNodeId,
                                onSelectPuzzle,
                            }) {
    if (!missionConfig) {
        return null;
    }

    const gameMode = missionConfig.gameMode;
    const rawPuzzles = Array.isArray(missionConfig.puzzles) ? missionConfig.puzzles : [];

    const visiblePuzzles = rawPuzzles.filter((puzzle) => {
        if (!puzzle) return false;
        if (currentNodeId && puzzle.nodeId && puzzle.nodeId !== currentNodeId) {
            return false;
        }
        if (puzzle.available === false) {
            return false;
        }
        if (
            gameMode === 'SOLO' &&
            puzzle.type === 'COLLABORATIVE' &&
            puzzle.optional &&
            puzzle.available !== true
        ) {
            return false;
        }
        return true;
    });

    return (
        <section aria-label="Διαθέσιμοι Γρίφοι">
            <h3>Γρίφοι Δωματίου</h3>

            {visiblePuzzles.length === 0 ? (
                <p>Δεν υπάρχουν διαθέσιμοι γρίφοι σε αυτόν τον χώρο.</p>
            ) : (
                <ul>
                    {visiblePuzzles.map((puzzle) => {
                        const soloAlternatives =
                            gameMode === 'SOLO' && Array.isArray(puzzle.soloAlternatives)
                                ? puzzle.soloAlternatives.filter((alt) => alt && alt.available !== false)
                                : [];

                        return (
                            <li key={puzzle.id}>
                                <div>
                                    <strong>{puzzle.title || puzzle.id}</strong>
                                    {puzzle.prompt && <p>{puzzle.prompt}</p>}
                                    {typeof onSelectPuzzle === 'function' && (
                                        <button type="button" onClick={() => onSelectPuzzle(puzzle)}>
                                            Άνοιγμα γρίφου
                                        </button>
                                    )}
                                </div>

                                {soloAlternatives.length > 0 && (
                                    <div aria-label="Εναλλακτικές Solo">
                                        <span>Εναλλακτικές Solo:</span>
                                        <ul>
                                            {soloAlternatives.map((alt) => (
                                                <li key={alt.id || `${puzzle.id}-${alt.title}`}>
                                                    <span>{alt.title || alt.id}</span>
                                                    {typeof onSelectPuzzle === 'function' && (
                                                        <button type="button" onClick={() => onSelectPuzzle(alt)}>
                                                            Επιλογή εναλλακτικής
                                                        </button>
                                                    )}
                                                </li>
                                            ))}
                                        </ul>
                                    </div>
                                )}
                            </li>
                        );
                    })}
                </ul>
            )}
        </section>
    );
}

export default RoomPuzzles;