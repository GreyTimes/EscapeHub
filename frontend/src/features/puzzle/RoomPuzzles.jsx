function RoomPuzzles({ puzzleState }) {
    const {
        puzzles = [],
        answers = {},
        results = {},
        submissionErrors = {},
        loading = false,
        loadError = null,
        submittingId = null,
        handleAnswerChange,
        submitAnswer,
        reloadPuzzles
    } = puzzleState ?? {};

    // Until the Backend DTO exposes the type field,
    // missing types are treated as existing QUESTION puzzles.
    const questionPuzzles = puzzles.filter(
        (puzzle) =>
            puzzle.type == null || puzzle.type === 'QUESTION'
    );

    if (loading && puzzles.length === 0) {
        return <p>Loading room puzzles...</p>;
    }

    if (loadError && puzzles.length === 0) {
        return (
            <div className="room-section room-puzzles">
                <h4>Room Puzzles</h4>

                <p role="alert">{loadError}</p>

                <button
                    type="button"
                    onClick={reloadPuzzles}
                >
                    Retry
                </button>
            </div>
        );
    }

    return (
        <div className="room-section room-puzzles">
            <h4>Room Puzzles</h4>

            {loadError && (
                <div>
                    <p role="alert">{loadError}</p>

                    <button
                        type="button"
                        onClick={reloadPuzzles}
                        disabled={loading}
                    >
                        {loading ? 'Refreshing...' : 'Retry'}
                    </button>
                </div>
            )}

            {loading && puzzles.length > 0 && (
                <p>Refreshing puzzles...</p>
            )}

            {questionPuzzles.length === 0 ? (
                <p>
                    There are no classic QUESTION puzzles in this room.
                </p>
            ) : (
                questionPuzzles.map((puzzle) => {
                    const result = results[puzzle.id];
                    const submissionError =
                        submissionErrors[puzzle.id];

                    const isSolved = puzzle.solved;
                    const isSubmitting =
                        submittingId === puzzle.id;

                    return (
                        <div
                            key={puzzle.id}
                            style={{
                                border: '1px solid #d1d5db',
                                borderRadius: '8px',
                                padding: '12px',
                                marginBottom: '12px'
                            }}
                        >
                            <h5>
                                {puzzle.finalPuzzle
                                    ? 'Final Puzzle'
                                    : 'Investigation Puzzle'}
                            </h5>

                            <p>{puzzle.question}</p>

                            {isSolved ? (
                                <p style={{ color: 'green' }}>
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
                                        style={{ marginLeft: '8px' }}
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
                                    style={{
                                        color: result.correct
                                            ? 'green'
                                            : 'crimson'
                                    }}
                                >
                                    {result.message}
                                </p>
                            )}

                            {result?.missionCompleted && (
                                <h4>Mission completed!</h4>
                            )}
                        </div>
                    );
                })
            )}
        </div>
    );
}

export default RoomPuzzles;
