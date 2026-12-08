
import { useCallback, useEffect, useRef, useState } from 'react';

import {
    getRoomPuzzles,
    submitPuzzleAnswer
} from './puzzleApi';

import { notifyMissionCompleted } from '../../services/sessionApi';

function createSubmissionError(requestError) {
    const status = Number.isInteger(requestError?.status)
        ? requestError.status
        : null;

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

            setPuzzles(Array.isArray(data) ? data : []);
        } catch {
            // Transient sync errors are ignored; polling will retry automatically.
        }
    }, [sessionId, roomId]);

    // Load puzzles whenever the session or room changes.
    useEffect(() => {
        setPuzzles([]);
        setAnswers({});
        setResults({});
        setSubmissionErrors({});
        setSubmittingId(null);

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

        const requestVersion = requestVersionRef.current;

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
                setSubmissionErrors((previous) => ({
                    ...previous,
                    [puzzleId]: createSubmissionError(requestError)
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
