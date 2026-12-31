import { useCallback, useEffect, useRef, useState } from 'react';

import {
    getRoomPuzzles,
    submitPuzzleAnswer
} from './puzzleApi';

import { notifyMissionCompleted } from '../../services/sessionApi';
import {
    isConnected,
    isConnectionProblem,
    reportConnectionFailure
} from '../../services/connectionMonitor';
import {
    NOT_RECEIVED_MESSAGE,
    OFFLINE_SUBMISSION_MESSAGE,
    RECEIVED_BUT_WRONG_MESSAGE,
    SAVED_BEFORE_DISCONNECT_MESSAGE,
    UNCONFIRMED_SUBMISSION_MESSAGE
} from './submissionMessages';

function createSubmissionError(requestError) {
    const status = Number.isInteger(requestError?.status)
        ? requestError.status
        : null;

    if (isConnectionProblem(requestError)) {
        return {
            message: UNCONFIRMED_SUBMISSION_MESSAGE,
            status,
            retryable: false,
            unconfirmed: true
        };
    }

    return {
        message: requestError?.message ?? 'Failed to submit your answer.',
        status,
        retryable: status === null || status >= 500
    };
}

function useRoomPuzzles({
                            sessionId,
                            roomId,
                            onProgressChanged
                        }) {
    const [puzzles, setPuzzles] = useState([]);
    const [answers, setAnswers] = useState({});
    const [results, setResults] = useState({});
    const [submissionErrors, setSubmissionErrors] = useState({});

    const [loading, setLoading] = useState(true);
    const [loadError, setLoadError] = useState(null);
    const [submittingId, setSubmittingId] = useState(null);

    // Track which session and room the loaded data belongs to.
    const contextKey = sessionId && roomId
        ? JSON.stringify([sessionId, roomId])
        : null;

    const [loadedContextKey, setLoadedContextKey] = useState(null);
    const [errorContextKey, setErrorContextKey] = useState(null);

    // Prevent responses from an old room or session
    // from modifying the state of the currently active room.
    const requestVersionRef = useRef(0);
    const unconfirmedRef = useRef({});

    const loadPuzzles = useCallback(async () => {
        const requestVersion = ++requestVersionRef.current;

        if (!sessionId || !roomId) {
            setPuzzles([]);
            setLoadedContextKey(null);
            setErrorContextKey(null);
            setLoading(false);
            setLoadError(null);

            return;
        }

        setLoading(true);
        setLoadError(null);
        setErrorContextKey(null);

        try {
            const data = await getRoomPuzzles(sessionId, roomId);

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setPuzzles(Array.isArray(data) ? data : []);
            setLoadedContextKey(contextKey);
            setErrorContextKey(null);
        } catch (requestError) {
            if (requestVersion === requestVersionRef.current) {
                setLoadError(
                    requestError.message || 'Failed to load room puzzles.'
                );

                setErrorContextKey(contextKey);
            }
        } finally {
            if (requestVersion === requestVersionRef.current) {
                setLoading(false);
            }
        }
    }, [sessionId, roomId, contextKey]);

    const reconcileUnconfirmed = useCallback((latestPuzzles) => {
        const pending = unconfirmedRef.current;
        const pendingIds = Object.keys(pending);

        if (pendingIds.length === 0) {
            return;
        }

        unconfirmedRef.current = {};

        const resolvedResults = {};
        const resolvedErrors = {};
        const clearedAnswers = [];

        for (const puzzleId of pendingIds) {
            const latest = latestPuzzles.find((puzzle) => puzzle.id === puzzleId);

            if (!latest) {
                continue;
            }

            if (latest.solved) {
                clearedAnswers.push(puzzleId);
                resolvedResults[puzzleId] = {
                    correct: true,
                    solved: true,
                    attemptsUsed: latest.attemptsUsed,
                    message: SAVED_BEFORE_DISCONNECT_MESSAGE
                };
            } else if ((latest.attemptsUsed ?? 0) > pending[puzzleId]) {
                resolvedResults[puzzleId] = {
                    correct: false,
                    solved: false,
                    attemptsUsed: latest.attemptsUsed,
                    message: RECEIVED_BUT_WRONG_MESSAGE
                };
            } else {
                resolvedErrors[puzzleId] = {
                    message: NOT_RECEIVED_MESSAGE,
                    status: null,
                    retryable: false
                };
            }
        }

        setSubmissionErrors((previous) => {
            const updated = { ...previous };

            for (const puzzleId of pendingIds) {
                delete updated[puzzleId];
            }

            return { ...updated, ...resolvedErrors };
        });

        setResults((previous) => ({ ...previous, ...resolvedResults }));

        if (clearedAnswers.length > 0) {
            setAnswers((previous) => {
                const updated = { ...previous };

                for (const puzzleId of clearedAnswers) {
                    updated[puzzleId] = '';
                }

                return updated;
            });
        }
    }, []);

    const syncPuzzles = useCallback(async () => {
        if (!sessionId || !roomId) {
            return;
        }

        const requestVersion = requestVersionRef.current;

        try {
            const data = await getRoomPuzzles(sessionId, roomId);

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            const latestPuzzles = Array.isArray(data) ? data : [];
            const pendingUnconfirmedIds = new Set(
                Object.keys(unconfirmedRef.current)
            );

            setPuzzles(latestPuzzles);
            setLoadedContextKey(contextKey);
            setErrorContextKey(null);
            setLoadError(null);
            reconcileUnconfirmed(latestPuzzles);

            const remotelySolvedIds = latestPuzzles
                .filter(
                    (puzzle) =>
                        puzzle.solved && !pendingUnconfirmedIds.has(puzzle.id)
                )
                .map((puzzle) => puzzle.id);

            if (remotelySolvedIds.length > 0) {
                setSubmissionErrors((previous) => {
                    const updated = { ...previous };
                    let changed = false;

                    for (const puzzleId of remotelySolvedIds) {
                        if (updated[puzzleId]) {
                            delete updated[puzzleId];
                            changed = true;
                        }
                    }

                    return changed ? updated : previous;
                });

                setResults((previous) => {
                    const updated = { ...previous };
                    let changed = false;

                    for (const puzzleId of remotelySolvedIds) {
                        if (updated[puzzleId] && !updated[puzzleId].correct) {
                            delete updated[puzzleId];
                            changed = true;
                        }
                    }

                    return changed ? updated : previous;
                });
            }
        } catch {
            // Transient sync errors are ignored; polling will retry automatically.
        }
    }, [sessionId, roomId, contextKey, reconcileUnconfirmed]);

    // Load puzzles whenever the session or room changes.
    useEffect(() => {
        setPuzzles([]);
        setAnswers({});
        setResults({});
        setSubmissionErrors({});
        setSubmittingId(null);
        unconfirmedRef.current = {};

        // Previous room data must not be considered current.
        setLoadedContextKey(null);
        setErrorContextKey(null);

        loadPuzzles();

        return () => {
            // Invalidate pending requests when leaving this room.
            requestVersionRef.current++;
        };
    }, [loadPuzzles]);

    function handleAnswerChange(puzzleId, value) {
        setAnswers((previous) => ({
            ...previous,
            [puzzleId]: value
        }));

        // A new answer clears the previous submission error.
        setSubmissionErrors((previous) => {
            const updated = { ...previous };
            delete updated[puzzleId];
            return updated;
        });
    }

    async function submitAnswer(puzzleId) {
        const answer = answers[puzzleId]?.trim();

        if (!answer || submittingId || !sessionId) {
            return;
        }

        if (!isConnected()) {
            setSubmissionErrors((previous) => ({
                ...previous,
                [puzzleId]: {
                    message: OFFLINE_SUBMISSION_MESSAGE,
                    status: null,
                    retryable: false
                }
            }));

            return;
        }

        if (unconfirmedRef.current[puzzleId] !== undefined) {
            return;
        }

        const requestVersion = requestVersionRef.current;
        const attemptsBefore =
            puzzles.find((puzzle) => puzzle.id === puzzleId)?.attemptsUsed ?? 0;

        setSubmissionErrors((previous) => {
            const updated = { ...previous };
            delete updated[puzzleId];
            return updated;
        });

        setSubmittingId(puzzleId);

        try {
            const result = await submitPuzzleAnswer(
                sessionId,
                puzzleId,
                answer
            );

            // Ignore responses belonging to a previously selected room.
            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setResults((previous) => ({
                ...previous,
                [puzzleId]: result
            }));

            setPuzzles((previous) =>
                previous.map((puzzle) =>
                    puzzle.id === puzzleId
                        ? {
                            ...puzzle,
                            solved: result.solved,
                            attemptsUsed: result.attemptsUsed
                        }
                        : puzzle
                )
            );

            if (result.solved) {
                setAnswers((previous) => ({
                    ...previous,
                    [puzzleId]: ''
                }));

                onProgressChanged?.();
            }

            if (result.missionCompleted) {
                notifyMissionCompleted(sessionId);
            }
        } catch (requestError) {
            if (requestVersion === requestVersionRef.current) {
                const submissionError = createSubmissionError(requestError);

                if (submissionError.unconfirmed) {
                    unconfirmedRef.current = {
                        ...unconfirmedRef.current,
                        [puzzleId]: attemptsBefore
                    };
                    reportConnectionFailure();
                }

                setSubmissionErrors((previous) => ({
                    ...previous,
                    [puzzleId]: submissionError
                }));
            }
        } finally {
            if (requestVersion === requestVersionRef.current) {
                setSubmittingId(null);
            }
        }
    }

    // Distinguish initial loading, successful empty results and failed requests.
    const available = contextKey !== null;

    const hasCurrentContextData =
        contextKey !== null &&
        loadedContextKey === contextKey;

    const contextLoading =
        contextKey !== null &&
        (
            loading ||
            (
                loadedContextKey !== contextKey &&
                errorContextKey !== contextKey
            )
        );

    const contextLoadError =
        errorContextKey === contextKey
            ? loadError
            : null;

    return {
        puzzles,
        loading,
        loadError,

        // Context-specific loading information.
        available,
        contextLoading,
        contextLoadError,
        hasCurrentContextData,

        answers,
        results,
        submissionErrors,
        submittingId,

        handleAnswerChange,
        submitAnswer,
        reloadPuzzles: loadPuzzles,
        syncPuzzles
    };
}

export default useRoomPuzzles;