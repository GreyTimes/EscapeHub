import { useState } from 'react';

import { searchExternalPuzzle } from './puzzleApi';
import GameState from '../../components/GameState';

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

function isSafeExternalUrl(url) {
    return (
        typeof url === 'string' &&
        /^https:\/\/[^\s]+$/i.test(url)
    );
}

function ExternalDataPuzzle({ sessionId, puzzleState }) {
    const [searchQueries, setSearchQueries] = useState({});
    const [searchStates, setSearchStates] = useState({});

    if (!puzzleState) {
        return (
            <section className="external-data-panel">
                <header className="external-data-panel__header">
                    <span className="panel-heading__eyebrow">
                        RESEARCH DATABASE
                    </span>
                    <h2>External Data</h2>
                </header>

                <GameState
                    variant="unavailable"
                    title="External data unavailable"
                    message="Puzzle information is not available for this room."
                />
            </section>
        );
    }

    const {
        puzzles = [],
        answers = {},
        results = {},
        submissionErrors = {},

        loading: originalLoading = false,
        loadError: originalLoadError = null,

        available = true,
        contextLoading = originalLoading,
        contextLoadError = originalLoadError,

        // Compatibility with existing callers and component tests.
        hasCurrentContextData =
            puzzles.length > 0 ||
            (!originalLoading && !originalLoadError),

        submittingId = null,

        handleAnswerChange,
        submitAnswer,
        reloadPuzzles
    } = puzzleState;

    const loading = contextLoading;
    const loadError = contextLoadError;

    const externalPuzzles = puzzles.filter(
        (puzzle) => puzzle.type === 'EXTERNAL_DATA'
    );

    if (!available) {
        return (
            <section className="external-data-panel">
                <header className="external-data-panel__header">
                    <span className="panel-heading__eyebrow">
                        RESEARCH DATABASE
                    </span>
                    <h2>External Data</h2>
                </header>

                <GameState
                    variant="unavailable"
                    title="External data unavailable"
                    message="Select an available room to view its external data puzzles."
                />
            </section>
        );
    }

    // Do not display puzzles belonging to a previously selected room.
    if (!hasCurrentContextData) {
        if (loading) {
            return (
                <section className="external-data-panel">
                    <header className="external-data-panel__header">
                        <span className="panel-heading__eyebrow">
                            RESEARCH DATABASE
                        </span>
                        <h2>External Data</h2>
                    </header>

                    <GameState
                        variant="loading"
                        message="Loading external data puzzles..."
                    />
                </section>
            );
        }

        if (loadError) {
            return (
                <section className="external-data-panel">
                    <header className="external-data-panel__header">
                        <span className="panel-heading__eyebrow">
                            RESEARCH DATABASE
                        </span>
                        <h2>External Data</h2>
                    </header>

                    <GameState
                        variant="error"
                        title="Unable to load external puzzles"
                        message={loadError}
                        actionLabel="Retry"
                        onAction={reloadPuzzles}
                    />
                </section>
            );
        }

        return (
            <section className="external-data-panel">
                <header className="external-data-panel__header">
                    <span className="panel-heading__eyebrow">
                        RESEARCH DATABASE
                    </span>
                    <h2>External Data</h2>
                </header>

                <GameState
                    variant="unavailable"
                    title="External data unavailable"
                    message="External puzzle information could not be retrieved for this room."
                />
            </section>
        );
    }

    function handleSearchQueryChange(puzzleId, value) {
        setSearchQueries((previous) => ({
            ...previous,
            [puzzleId]: value
        }));

        setSearchStates((previous) => ({
            ...previous,
            [puzzleId]: {
                ...previous[puzzleId],
                response: null,
                error: null
            }
        }));
    }

    async function handleSearch(event, puzzle) {
        event.preventDefault();

        const query = (
            searchQueries[puzzle.id] ??
            puzzle.externalQuery ??
            ''
        ).trim();

        if (!query || !sessionId) {
            return;
        }

        if (searchStates[puzzle.id]?.loading) {
            return;
        }

        setSearchStates((previous) => ({
            ...previous,
            [puzzle.id]: {
                loading: true,
                response: null,
                error: null
            }
        }));

        try {
            const response = await searchExternalPuzzle(
                sessionId,
                puzzle.id,
                query
            );

            setSearchStates((previous) => ({
                ...previous,
                [puzzle.id]: {
                    loading: false,
                    response,
                    error: null
                }
            }));
        } catch (requestError) {
            const status = Number.isInteger(requestError?.status)
                ? requestError.status
                : null;

            setSearchStates((previous) => ({
                ...previous,
                [puzzle.id]: {
                    loading: false,
                    response: null,
                    error: {
                        message: requestError?.message ??
                            'External data search failed.',
                        retryable: status === null || status >= 500
                    }
                }
            }));
        }
    }

    return (
        <section className="external-data-panel" id="room-section-external">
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
                    <GameState
                        variant="error"
                        message={loadError}
                        actionLabel="Retry"
                        onAction={reloadPuzzles}
                        compact
                    />
                )}

                {loading && (
                    <GameState
                        variant="loading"
                        message="Refreshing external puzzles..."
                        compact
                    />
                )}

                {externalPuzzles.length === 0 ? (
                    <GameState
                        variant="empty"
                        title="No external data puzzles"
                        message="No external data puzzles in this room."
                    />
                ) : (
                    externalPuzzles.map((puzzle) => {
                        const result = results[puzzle.id];

                        const submissionError =
                            submissionErrors[puzzle.id];

                        const searchState =
                            searchStates[puzzle.id];

                        const searchResponse =
                            searchState?.response;

                        const searchError =
                            searchState?.error;

                        const searchLoading =
                            searchState?.loading ?? false;

                        const searchQuery =
                            searchQueries[puzzle.id] ??
                            puzzle.externalQuery ??
                            '';

                        const isSolved = puzzle.solved;

                        const isSubmitting =
                            submittingId === puzzle.id;

                        const isRetryable =
                            submissionError?.retryable === true;

                        function handleAnswerSubmit(event) {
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
                                                SUGGESTED SEARCH
                                            </span>

                                            <p>
                                                {puzzle.externalQuery}
                                            </p>
                                        </div>
                                    )}

                                    {/* Player-controlled external search */}

                                    <form
                                        className="external-data-puzzle__search"
                                        onSubmit={(event) =>
                                            handleSearch(event, puzzle)
                                        }
                                    >
                                        <label
                                            htmlFor={`external-search-${puzzle.id}`}
                                        >
                                            Search {getSourceLabel(
                                            puzzle.externalSource
                                        )}
                                        </label>

                                        <input
                                            id={`external-search-${puzzle.id}`}
                                            type="text"
                                            maxLength={255}
                                            value={searchQuery}
                                            onChange={(event) =>
                                                handleSearchQueryChange(
                                                    puzzle.id,
                                                    event.target.value
                                                )
                                            }
                                            placeholder="Enter search terms..."
                                            disabled={searchLoading}
                                        />

                                        <button
                                            className="button button--primary"
                                            type="submit"
                                            disabled={
                                                searchLoading ||
                                                !searchQuery.trim()
                                            }
                                        >
                                            {searchLoading
                                                ? 'Searching...'
                                                : searchError?.retryable
                                                    ? 'Retry Search'
                                                    : 'Search'}
                                        </button>
                                    </form>

                                    {/* Search results */}

                                    {searchLoading && (
                                        <GameState
                                            variant="loading"
                                            message={`Searching ${getSourceLabel(puzzle.externalSource)}...`}
                                            compact
                                        />
                                    )}

                                    {searchError && (
                                        <div
                                            className="external-data-puzzle__result external-data-puzzle__result--error"
                                            role="alert"
                                        >
                                            <strong>
                                                {searchError.retryable
                                                    ? 'Temporary search failure'
                                                    : 'Search failed'}
                                            </strong>

                                            <p>
                                                {searchError.message}
                                            </p>

                                            {searchError.retryable && (
                                                <p>
                                                    Your search query has been
                                                    preserved. You can retry.
                                                </p>
                                            )}
                                        </div>
                                    )}

                                    {searchResponse && (
                                        <div className="external-data-puzzle__results">
                                            <div className="external-data-puzzle__results-header">
                                                <strong>Search Results</strong>

                                                <span>
                                                    {searchResponse.results?.length ?? 0}
                                                </span>
                                            </div>

                                            {!searchResponse.results?.length ? (
                                                <GameState
                                                    variant="empty"
                                                    message="No results found. Try a different search query."
                                                    compact
                                                />
                                            ) : (
                                                searchResponse.results.map(
                                                    (item, index) => (
                                                        <article
                                                            key={
                                                                item.id ??
                                                                `${puzzle.id}-${index}`
                                                            }
                                                            className="external-data-result"
                                                        >
                                                            <div className="external-data-result__header">
                                                                <strong>
                                                                    {item.title ??
                                                                        'Untitled result'}
                                                                </strong>

                                                                {item.id &&
                                                                    puzzle.externalSource !== 'OPEN_LIBRARY' && (
                                                                    <span>
                                                                        {item.id}
                                                                    </span>
                                                                )}
                                                            </div>

                                                            {item.description && (
                                                                <p>
                                                                    {item.description}
                                                                </p>
                                                            )}

                                                            {puzzle.externalSource ===
                                                                'OPEN_LIBRARY' && (
                                                                    <div className="external-data-result__details">
                                                                        {item.authors?.length > 0 && (
                                                                            <span>
                                                                            Authors: {
                                                                                item.authors.join(
                                                                                    ', '
                                                                                )
                                                                            }
                                                                        </span>
                                                                        )}

                                                                        {item.firstPublishYear != null && (
                                                                            <span>
                                                                            Published: {
                                                                                item.firstPublishYear
                                                                            }
                                                                        </span>
                                                                        )}

                                                                        {item.editionCount != null && (
                                                                            <span>
                                                                            Editions: {
                                                                                item.editionCount
                                                                            }
                                                                        </span>
                                                                        )}
                                                                    </div>
                                                                )}

                                                            {isSafeExternalUrl(
                                                                item.url
                                                            ) && (
                                                                <a
                                                                    href={item.url}
                                                                    target="_blank"
                                                                    rel="noopener noreferrer"
                                                                >
                                                                    Open original result
                                                                </a>
                                                            )}
                                                        </article>
                                                    )
                                                )
                                            )}
                                        </div>
                                    )}

                                    <div className="external-data-puzzle__answer-section">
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
                                                onSubmit={handleAnswerSubmit}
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
                                            <div
                                                className="external-data-puzzle__result external-data-puzzle__result--error"
                                                role="alert"
                                            >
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
                                                        Your answer has been
                                                        preserved. You can retry
                                                        without losing an attempt.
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