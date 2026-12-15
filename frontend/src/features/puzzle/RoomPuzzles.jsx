import GameState from '../../components/GameState';
import CollaborativePuzzle from './CollaborativePuzzle';

function RoomPuzzles({
    sessionId,
    puzzleState,
    syncVersion = 0,
    onProgressChanged
}) {
    if (!puzzleState) {
        return (
            <div className="room-section room-puzzles">
                <h4>Room Puzzles</h4>

                <GameState
                    variant="unavailable"
                    title="Puzzles unavailable"
                    message="Puzzle information is not available for this room."
                />
            </div>
        );
    }

    const {
        puzzles = [],
        answers = {},
        results = {},
        submissionErrors = {},

        available = true,
        loading = false,
        loadError = null,

        contextLoading = loading,
        contextLoadError = loadError,
        hasCurrentContextData = true,

        submittingId = null,

        handleAnswerChange,
        submitAnswer,
        reloadPuzzles
    } = puzzleState;

    // Until the Backend DTO exposes the type field,
    // missing types are treated as existing QUESTION puzzles.
    const questionPuzzles = puzzles.filter(
        (puzzle) =>
            puzzle.type == null || puzzle.type === 'QUESTION'
    );

    const collaborativePuzzles = puzzles.filter(
        (puzzle) => puzzle.type === 'COLLABORATIVE'
    );

    const hasRoomPuzzles =
        questionPuzzles.length > 0 || collaborativePuzzles.length > 0;

    if (!available) {
        return (
            <div className="room-section room-puzzles">
                <h4>Room Puzzles</h4>

                <GameState
                    variant="unavailable"
                    title="Puzzles unavailable"
                    message="Select an available room to view its puzzles."
                />
            </div>
        );
    }

    // A previous room's puzzles must never be shown
    // while the current room is loading.
    if (!hasCurrentContextData) {
        if (contextLoading) {
            return (
                <div className="room-section room-puzzles">
                    <h4>Room Puzzles</h4>

                    <GameState
                        variant="loading"
                        message="Loading room puzzles..."
                    />
                </div>
            );
        }

        if (contextLoadError) {
            return (
                <div className="room-section room-puzzles">
                    <h4>Room Puzzles</h4>

                    <GameState
                        variant="error"
                        title="Unable to load puzzles"
                        message={contextLoadError}
                        actionLabel="Retry"
                        onAction={reloadPuzzles}
                    />
                </div>
            );
        }

        return (
            <div className="room-section room-puzzles">
                <h4>Room Puzzles</h4>

                <GameState
                    variant="unavailable"
                    title="Puzzle data unavailable"
                    message="Puzzle information could not be retrieved for this room."
                />
            </div>
        );
    }

    return (
        <div className="room-section room-puzzles">
            <h4>Room Puzzles</h4>

            {contextLoadError && (
                <GameState
                    variant="error"
                    message={contextLoadError}
                    actionLabel="Retry"
                    onAction={reloadPuzzles}
                    compact
                />
            )}

            {contextLoading && (
                <GameState
                    variant="loading"
                    message="Refreshing puzzles..."
                    compact
                />
            )}

            {!hasRoomPuzzles ? (
                <GameState
                    variant="empty"
                    title={
                        puzzles.length > 0
                            ? 'No classic puzzles in this room'
                            : 'No puzzles available'
                    }
                    message={
                        puzzles.length > 0
                            ? 'This room does not contain any classic question puzzles.'
                            : 'There are currently no puzzles available in this room.'
                    }
                />
            ) : (
                <>
                    {questionPuzzles.map((puzzle) => {
                        const result = results[puzzle.id];

                        const submissionError =
                            submissionErrors[puzzle.id];

                        const isSolved = puzzle.solved;
                        const isLocked = puzzle.unlocked === false;

                        const isSubmitting =
                            submittingId === puzzle.id;

                        return (
                            <div
                                key={puzzle.id}
                                className={
                                    isSolved
                                        ? 'room-puzzle-card room-puzzle-card--solved'
                                        : 'room-puzzle-card'
                                }
                            >
                                <h5>
                                    {puzzle.finalPuzzle
                                        ? 'Final Puzzle'
                                        : 'Investigation Puzzle'}
                                </h5>

                                <p>{puzzle.question}</p>

                                {isLocked ? (
                                    <p className="room-puzzle-card__locked">
                                        🔒 Locked — Complete the required puzzles first.
                                    </p>
                                ) : isSolved ? (
                                    <p className="room-puzzle-card__solved">
                                        Puzzle solved.
                                    </p>
                                ) : (
                                    <>
                                        <input
                                            type="text"
                                            value={answers[puzzle.id] ?? ''}
                                            onChange={(event) =>
                                                handleAnswerChange(
                                                    puzzle.id,
                                                    event.target.value
                                                )
                                            }
                                            placeholder="Enter your answer..."
                                            disabled={isSubmitting}
                                        />

                                        <button
                                            type="button"
                                            onClick={() =>
                                                submitAnswer(puzzle.id)
                                            }
                                            disabled={
                                                isSubmitting ||
                                                !answers[puzzle.id]?.trim()
                                            }
                                            className="button button--primary room-puzzle-card__submit"
                                        >
                                            {isSubmitting
                                                ? 'Checking...'
                                                : submissionError?.retryable
                                                    ? 'Retry'
                                                    : 'Submit Answer'}
                                        </button>
                                    </>
                                )}

                                <p>
                                    <small>
                                        Attempts: {puzzle.attemptsUsed ?? 0}
                                    </small>
                                </p>

                                {submissionError && (
                                    <p role="alert">
                                        {submissionError.message}
                                    </p>
                                )}

                                {result && (
                                    <p
                                        role="status"
                                        className={
                                            result.correct
                                                ? 'room-puzzle-card__result room-puzzle-card__result--correct'
                                                : 'room-puzzle-card__result room-puzzle-card__result--wrong'
                                        }
                                    >
                                        {result.message}
                                    </p>
                                )}

                                {result?.missionCompleted && (
                                    <h4>Mission completed!</h4>
                                )}
                            </div>
                        );
                    })}

                    {collaborativePuzzles.map((puzzle) => (
                        <CollaborativePuzzle
                            key={puzzle.id}
                            sessionId={sessionId}
                            puzzle={puzzle}
                            syncVersion={syncVersion}
                            onProgressChanged={onProgressChanged}
                        />
                    ))}
                </>
            )}
        </div>
    );
}

export default RoomPuzzles;