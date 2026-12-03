function getSourceLabel(source) {
    switch (source) {
        case 'WIKIDATA':
            return 'Wikidata';

        case 'OPEN_LIBRARY':
            return 'Open Library';

        default:
            return source || 'Unknown source';
    }
}

function ExternalDataPuzzle({ puzzleState }) {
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

    const externalPuzzles = puzzles.filter(
        (puzzle) => puzzle.type === 'EXTERNAL_DATA'
    );

    if (loading && puzzles.length === 0) {
        return (
            <section className="external-data-panel">
                <header className="external-data-panel__header">
                    <span className="panel-heading__eyebrow">
                        RESEARCH DATABASE
                    </span>
                    <h2>External Data</h2>
                </header>

                <p className="game-loading">
                    Loading external data puzzles...
                </p>
            </section>
        );
    }

    if (loadError && puzzles.length === 0) {
        return (
            <section className="external-data-panel">
                <header className="external-data-panel__header">
                    <span className="panel-heading__eyebrow">
                        RESEARCH DATABASE
                    </span>
                    <h2>External Data</h2>
                </header>

                <div className="external-data-panel__state">
                    <p className="game-error" role="alert">
                        {loadError}
                    </p>

                    <button
                        type="button"
                        onClick={reloadPuzzles}
                    >
                        Retry
                    </button>
                </div>
            </section>
        );
    }

    return (
        <section className="external-data-panel">
            <header className="external-data-panel__header">
                <div>
                    <span className="panel-heading__eyebrow">
                        RESEARCH DATABASE
                    </span>
                    <h2>External Data</h2>
                </div>
            </header>

            <div className="external-data-panel__scroll">
                {loadError && (
                    <div className="external-data-panel__state">
                        <p className="game-error" role="alert">
                            {loadError}
                        </p>

                        <button
                            type="button"
                            onClick={reloadPuzzles}
                            disabled={loading}
                        >
                            {loading ? 'Refreshing...' : 'Retry'}
                        </button>
                    </div>
                )}

                {externalPuzzles.length === 0 ? (
                    <div className="external-data-panel__empty">
                        <p>No external data puzzles in this room.</p>
                    </div>
                ) : (
                    externalPuzzles.map((puzzle) => {
                        const result = results[puzzle.id];

                        const submissionError =
                            submissionErrors[puzzle.id];

                        const isSolved = puzzle.solved;

                        const isSubmitting =
                            submittingId === puzzle.id;

                        const isRetryable =
                            submissionError?.retryable === true;

                        function handleSubmit(event) {
                            event.preventDefault();
                            submitAnswer(puzzle.id);
                        }

                        return (
                            <article
                                key={puzzle.id}
                                className="external-data-puzzle"
                            >
                                <header className="external-data-puzzle__header">
                                    <span className="external-data-puzzle__type">
                                        {puzzle.finalPuzzle
                                            ? 'FINAL PUZZLE'
                                            : 'EXTERNAL DATA PUZZLE'}
                                    </span>

                                    <span className="external-data-puzzle__source">
                                        {getSourceLabel(
                                            puzzle.externalSource
                                        )}
                                    </span>
                                </header>

                                <div className="external-data-puzzle__content">
                                    <h3>{puzzle.question}</h3>

                                    {puzzle.externalQuery && (
                                        <div className="external-data-puzzle__query">
                                            <span>
                                                SEARCH PROMPT
                                            </span>

                                            <p>
                                                {puzzle.externalQuery}
                                            </p>
                                        </div>
                                    )}

                                    {isSolved ? (
                                        <div className="external-data-puzzle__result external-data-puzzle__result--success">
                                            <strong>Puzzle solved</strong>

                                            <p>
                                                {result?.message ??
                                                    'This puzzle has already been solved.'}
                                            </p>
                                        </div>
                                    ) : (
                                        <form
                                            className="external-data-puzzle__form"
                                            onSubmit={handleSubmit}
                                        >
                                            <label
                                                htmlFor={`external-answer-${puzzle.id}`}
                                            >
                                                Your answer
                                            </label>

                                            <input
                                                id={`external-answer-${puzzle.id}`}
                                                type="text"
                                                maxLength={255}
                                                value={
                                                    answers[puzzle.id] ?? ''
                                                }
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
                                                className="button button--primary"
                                                type="submit"
                                                disabled={
                                                    isSubmitting ||
                                                    !answers[puzzle.id]?.trim()
                                                }
                                            >
                                                {isSubmitting
                                                    ? 'Checking...'
                                                    : isRetryable
                                                        ? 'Retry Submission'
                                                        : 'Submit Answer'}
                                            </button>
                                        </form>
                                    )}

                                    <div className="external-data-puzzle__meta">
                                        <span>
                                            Attempts: {
                                            puzzle.attemptsUsed ?? 0
                                        }
                                        </span>
                                    </div>

                                    {submissionError && (
                                        <div className="external-data-puzzle__result external-data-puzzle__result--error">
                                            <strong>
                                                {isRetryable
                                                    ? 'Temporary failure'
                                                    : 'Submission failed'}
                                            </strong>

                                            <p>
                                                {submissionError.message}
                                            </p>

                                            {isRetryable && (
                                                <p>
                                                    Your answer has been preserved.
                                                    You can retry without losing
                                                    an attempt.
                                                </p>
                                            )}
                                        </div>
                                    )}

                                    {result && (
                                        <div
                                            className={`external-data-puzzle__result ${
                                                result.correct
                                                    ? 'external-data-puzzle__result--success'
                                                    : 'external-data-puzzle__result--error'
                                            }`}
                                            role="status"
                                        >
                                            <strong>
                                                {result.correct
                                                    ? 'Correct answer'
                                                    : 'Incorrect answer'}
                                            </strong>

                                            <p>{result.message}</p>
                                        </div>
                                    )}

                                    {result?.missionCompleted && (
                                        <h3 className="external-data-puzzle__completed">
                                            Mission completed!
                                        </h3>
                                    )}
                                </div>
                            </article>
                        );
                    })
                )}
            </div>
        </section>
    );
}

export default ExternalDataPuzzle;
