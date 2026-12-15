import { useCallback, useEffect, useRef, useState } from 'react';

import {
    getCollaborativeContribution,
    submitCollaborativeContribution
} from './puzzleApi';
import { notifyMissionCompleted } from '../../services/sessionApi';
import {
    isConnected,
    isConnectionProblem,
    reportConnectionFailure
} from '../../services/connectionMonitor';
import useConnectionStatus from '../../hooks/useConnectionStatus';
import GameState from '../../components/GameState';
import {
    NOT_RECEIVED_MESSAGE,
    OFFLINE_SUBMISSION_MESSAGE,
    RECEIVED_BUT_WRONG_MESSAGE,
    SAVED_BEFORE_DISCONNECT_MESSAGE,
    UNCONFIRMED_SUBMISSION_MESSAGE
} from './submissionMessages';

import '../../styles/CollaborativePuzzle.css';

function isWaitingForPlayersError(error) {
    if (!error) {
        return false;
    }

    const message = String(error.message ?? '').toLowerCase();

    return (
        error.status === 400 &&
        (
            message.includes('not enough active players') ||
            message.includes('enough players') ||
            message.includes('participants')
        )
    );
}

function isUnassignedPlayerError(error) {
    if (!error) {
        return false;
    }

    const message = String(error.message ?? '').toLowerCase();

    return (
        error.status === 403 &&
        message.includes('no contribution')
    );
}

function buildContributionSlots(data) {
    const total = Math.max(0, Number(data?.totalContributions) || 0);
    const completed = Math.max(
        0,
        Math.min(total, Number(data?.completedContributions) || 0)
    );

    if (total === 0) {
        return [];
    }

    const mySolved = Boolean(data?.solved);
    const slots = [
        {
            id: data?.contribution?.id ?? 'mine',
            label: 'Your Contribution',
            completed: mySolved,
            isMine: true
        }
    ];

    const teammateCount = Math.max(0, total - 1);
    const teammateCompleted = Math.max(
        0,
        Math.min(teammateCount, completed - (mySolved ? 1 : 0))
    );

    for (let index = 0; index < teammateCount; index += 1) {
        slots.push({
            id: `teammate-${index + 1}`,
            label: `Teammate #${index + 1}`,
            completed: index < teammateCompleted,
            isMine: false
        });
    }

    return slots;
}

function CollaborativePuzzle({
    sessionId,
    puzzle,
    syncVersion = 0,
    onProgressChanged
}) {
    const puzzleId = puzzle?.id ?? null;
    const isLocked = puzzle?.unlocked === false;

    const [contributionData, setContributionData] = useState(null);
    const [loading, setLoading] = useState(true);
    const [loadError, setLoadError] = useState(null);
    const [waitingMessage, setWaitingMessage] = useState(null);
    const [unassignedMessage, setUnassignedMessage] = useState(null);

    const [answer, setAnswer] = useState('');
    const [submitting, setSubmitting] = useState(false);
    const [feedback, setFeedback] = useState(null);
    const [submissionError, setSubmissionError] = useState(null);
    const [missionCompleted, setMissionCompleted] = useState(false);

    const requestVersionRef = useRef(0);
    const submittingRef = useRef(false);
    const unconfirmedRef = useRef(null);

    const { isConnected: online } = useConnectionStatus();

    const reconcileUnconfirmed = useCallback((data) => {
        const pending = unconfirmedRef.current;

        if (!pending || !data) {
            return;
        }

        unconfirmedRef.current = null;

        if (data.solved) {
            setAnswer('');
            setSubmissionError(null);
            setFeedback({
                correct: true,
                message: SAVED_BEFORE_DISCONNECT_MESSAGE
            });
        } else if ((data.attemptsUsed ?? 0) > pending.attemptsBefore) {
            setSubmissionError(null);
            setFeedback({
                correct: false,
                message: RECEIVED_BUT_WRONG_MESSAGE
            });
        } else {
            setFeedback(null);
            setSubmissionError(NOT_RECEIVED_MESSAGE);
        }
    }, []);

    const loadContribution = useCallback(async ({ silent = false } = {}) => {
        const requestVersion = ++requestVersionRef.current;

        if (!sessionId || !puzzleId) {
            setContributionData(null);
            setLoading(false);
            setLoadError(null);
            setWaitingMessage(null);
            setUnassignedMessage(null);
            return;
        }

        if (!silent) {
            setLoading(true);
            setLoadError(null);
            setWaitingMessage(null);
            setUnassignedMessage(null);
        }

        try {
            const data = await getCollaborativeContribution(
                sessionId,
                puzzleId
            );

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setContributionData(data);
            setLoadError(null);
            setWaitingMessage(null);
            setUnassignedMessage(null);
            reconcileUnconfirmed(data);
        } catch (requestError) {
            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            if (isWaitingForPlayersError(requestError)) {
                setContributionData(null);
                setLoadError(null);
                setUnassignedMessage(null);
                setWaitingMessage(
                    requestError.message ||
                    'Waiting for enough active teammates to activate this collaborative puzzle.'
                );
            } else if (isUnassignedPlayerError(requestError)) {
                setContributionData(null);
                setLoadError(null);
                setWaitingMessage(null);
                setUnassignedMessage(
                    requestError.message ||
                    'All contributions for this puzzle have already been assigned to other teammates.'
                );
            } else if (!silent) {
                setLoadError(
                    requestError.message ||
                    'Failed to load your collaborative contribution.'
                );
            }
        } finally {
            if (requestVersion === requestVersionRef.current && !silent) {
                setLoading(false);
            }
        }
    }, [sessionId, puzzleId, reconcileUnconfirmed]);

    // Initial load and reconnect recovery whenever session or puzzle changes.
    useEffect(() => {
        setContributionData(null);
        setAnswer('');
        setFeedback(null);
        setSubmissionError(null);
        setMissionCompleted(false);
        setWaitingMessage(null);
        setUnassignedMessage(null);
        setLoadError(null);
        unconfirmedRef.current = null;

        if (isLocked) {
            setLoading(false);
            return () => {
                requestVersionRef.current += 1;
            };
        }

        loadContribution({ silent: false });

        return () => {
            requestVersionRef.current += 1;
        };
    }, [loadContribution, isLocked]);

    // Refresh progress automatically via the shared Automatic Game State Synchronization.
    useEffect(() => {
        if (isLocked) {
            return;
        }

        if (!sessionId || !puzzleId || syncVersion === 0) {
            return;
        }

        if (submittingRef.current) {
            return;
        }

        loadContribution({ silent: true });
    }, [sessionId, puzzleId, syncVersion, loadContribution, isLocked]);

    async function handleSubmit(event) {
        event.preventDefault();
        if (isLocked) {
            return;
        }
        const trimmedAnswer = answer.trim();

        if (!trimmedAnswer || submitting || !sessionId || !puzzleId) {
            return;
        }

        if (!isConnected()) {
            setFeedback(null);
            setSubmissionError(OFFLINE_SUBMISSION_MESSAGE);
            return;
        }

        if (unconfirmedRef.current) {
            return;
        }

        const requestVersion = requestVersionRef.current;
        const attemptsBefore = contributionData?.attemptsUsed ?? 0;

        submittingRef.current = true;
        setSubmitting(true);
        setSubmissionError(null);
        setFeedback(null);

        try {
            const response = await submitCollaborativeContribution(
                sessionId,
                puzzleId,
                trimmedAnswer
            );

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setFeedback({
                correct: Boolean(response.correct),
                message: response.message || (
                    response.correct
                        ? 'Correct! Your contribution is complete.'
                        : 'Wrong answer. Try again.'
                )
            });

            setContributionData((previous) => {
                if (!previous) {
                    return previous;
                }

                return {
                    ...previous,
                    attemptsUsed: response.attemptsUsed ?? previous.attemptsUsed,
                    solved: Boolean(response.contributionSolved),
                    totalContributions:
                        response.totalContributions ?? previous.totalContributions,
                    completedContributions:
                        response.completedContributions ?? previous.completedContributions,
                    puzzleSolved: Boolean(response.puzzleSolved)
                };
            });

            if (response.contributionSolved) {
                setAnswer('');
                onProgressChanged?.();
            }

            if (response.missionCompleted) {
                setMissionCompleted(true);
                notifyMissionCompleted(sessionId);
            }
        } catch (requestError) {
            if (requestVersion === requestVersionRef.current) {
                if (isConnectionProblem(requestError)) {
                    unconfirmedRef.current = { attemptsBefore };
                    setSubmissionError(UNCONFIRMED_SUBMISSION_MESSAGE);
                    reportConnectionFailure();
                } else {
                    setSubmissionError(
                        requestError.message ||
                        'Failed to submit your contribution. Please try again.'
                    );
                }
            }
        } finally {
            submittingRef.current = false;
            if (requestVersion === requestVersionRef.current) {
                setSubmitting(false);
            }
        }
    }

    if (!sessionId || !puzzleId) {
        return (
            <article className="collaborative-puzzle">
                <header className="collaborative-puzzle__header">
                    <span className="collaborative-puzzle__badge">
                        Collaborative Puzzle
                    </span>
                </header>

                <div className="collaborative-puzzle__body">
                    <GameState
                        variant="unavailable"
                        title="Collaborative puzzle unavailable"
                        message="A valid session and puzzle are required."
                    />
                </div>
            </article>
        );
    }

    const totalContributions = contributionData?.totalContributions ?? 0;
    const completedContributions = contributionData?.completedContributions ?? 0;
    const progressPercent = totalContributions > 0
        ? Math.round((completedContributions / totalContributions) * 100)
        : 0;
    const slots = buildContributionSlots(contributionData);
    const isPuzzleSolved = Boolean(
        contributionData?.puzzleSolved || puzzle.solved
    );
    const isMyContributionSolved = Boolean(contributionData?.solved);

    const statusBadgeText = waitingMessage
        ? 'Waiting for teammates'
        : isPuzzleSolved
            ? 'Puzzle completed'
            : isMyContributionSolved
                ? 'Your part completed'
                : 'In progress';

    const statusBadgeModifier = waitingMessage
        ? 'waiting'
        : isPuzzleSolved || isMyContributionSolved
            ? 'solved'
            : 'pending';

    return (
        <article
            className="collaborative-puzzle"
            aria-label={puzzle.question || 'Collaborative puzzle'}
        >
            <header className="collaborative-puzzle__header">
                <span className="collaborative-puzzle__badge">
                    {puzzle.finalPuzzle
                        ? 'Final Collaborative Puzzle'
                        : 'Collaborative Puzzle'}
                </span>

                <span
                    className={`collaborative-puzzle__status-pill collaborative-puzzle__status-pill--${statusBadgeModifier}`}
                >
                    {statusBadgeText}
                </span>
            </header>

            <div className="collaborative-puzzle__body">
                {puzzle.question && (
                    <h5 className="collaborative-puzzle__title">
                        {puzzle.question}
                    </h5>
                )}

                <p className="collaborative-puzzle__instructions">
                    Each team member receives an individual contribution to solve.
                    Submit your assigned part below — the puzzle completes once
                    every teammate finishes their contribution.
                </p>

                {isLocked ? (
                    <GameState
                        variant="unavailable"
                        title="Puzzle locked"
                        message="Complete the required puzzles first to unlock this puzzle."
                    />
                ) : loading && !contributionData ? (
                    <GameState
                        variant="loading"
                        message="Loading your assigned contribution..."
                    />
                ) : waitingMessage ? (
                    <div
                        className="collaborative-puzzle__banner collaborative-puzzle__banner--waiting"
                        role="status"
                    >
                        <strong>Waiting for teammates</strong>
                        <p>{waitingMessage}</p>

                        <div className="collaborative-puzzle__waiting-actions">
                            <button
                                type="button"
                                className="button button--secondary"
                                onClick={() => loadContribution({ silent: false })}
                                disabled={loading}
                            >
                                {loading ? 'Checking...' : 'Check Again'}
                            </button>
                        </div>
                    </div>
                ) : unassignedMessage ? (
                    <GameState
                        variant="unavailable"
                        title="No contribution assigned"
                        message={unassignedMessage}
                    />
                ) : loadError && !contributionData ? (
                    <GameState
                        variant="error"
                        title="Unable to load collaborative puzzle"
                        message={loadError}
                        actionLabel="Retry"
                        onAction={() => loadContribution({ silent: false })}
                    />
                ) : contributionData ? (
                    <>
                        {/* Shared team progress */}
                        <div className="collaborative-puzzle__progress">
                            <div className="collaborative-puzzle__progress-header">
                                <strong>Team Progress</strong>
                                <span>
                                    {completedContributions} / {totalContributions} contributions completed
                                </span>
                            </div>

                            <div
                                className="collaborative-puzzle__progress-bar"
                                role="progressbar"
                                aria-label="Team collaborative puzzle progress"
                                aria-valuemin={0}
                                aria-valuemax={totalContributions}
                                aria-valuenow={completedContributions}
                            >
                                <div
                                    className="collaborative-puzzle__progress-fill"
                                    style={{ width: `${progressPercent}%` }}
                                />
                            </div>

                            {slots.length > 0 && (
                                <ul
                                    className="collaborative-puzzle__slots"
                                    aria-label="Contribution statuses"
                                >
                                    {slots.map((slot) => (
                                        <li
                                            key={slot.id}
                                            className={[
                                                'collaborative-puzzle__slot',
                                                slot.completed
                                                    ? 'collaborative-puzzle__slot--completed'
                                                    : 'collaborative-puzzle__slot--pending',
                                                slot.isMine
                                                    ? 'collaborative-puzzle__slot--mine'
                                                    : ''
                                            ].filter(Boolean).join(' ')}
                                        >
                                            <span>{slot.label}:</span>
                                            <span>
                                                {slot.completed
                                                    ? 'Completed'
                                                    : 'Pending'}
                                            </span>
                                        </li>
                                    ))}
                                </ul>
                            )}
                        </div>

                        {/* Overall puzzle completion notification */}
                        {isPuzzleSolved && (
                            <div
                                className="collaborative-puzzle__completed-notice"
                                role="status"
                            >
                                <strong>Collaborative puzzle completed!</strong>
                                <p>
                                    All team contributions have been solved.
                                </p>
                            </div>
                        )}

                        {missionCompleted && (
                            <div
                                className="collaborative-puzzle__completed-notice"
                                role="status"
                            >
                                <strong>Mission completed!</strong>
                                <p>
                                    Your team solved the final collaborative objective.
                                </p>
                            </div>
                        )}

                        {/* Current player's assigned contribution only */}
                        <div className="collaborative-puzzle__assigned">
                            <div className="collaborative-puzzle__assigned-header">
                                <span className="collaborative-puzzle__assigned-label">
                                    Your Assigned Contribution
                                    {contributionData.contribution?.key
                                        ? ` (${contributionData.contribution.key})`
                                        : ''}
                                </span>

                                <span
                                    className={`collaborative-puzzle__status-pill collaborative-puzzle__status-pill--${
                                        isMyContributionSolved ? 'solved' : 'pending'
                                    }`}
                                >
                                    {isMyContributionSolved
                                        ? 'Completed'
                                        : 'Pending'}
                                </span>
                            </div>

                            <p className="collaborative-puzzle__question">
                                {contributionData.contribution?.question}
                            </p>

                            {isMyContributionSolved ? (
                                <div
                                    className="collaborative-puzzle__banner collaborative-puzzle__banner--success"
                                    role="status"
                                >
                                    <strong>Contribution solved</strong>
                                    <p>
                                        {isPuzzleSolved
                                            ? 'Your contribution is complete and the team puzzle is solved.'
                                            : 'Your contribution is complete. Waiting for teammates to finish their parts.'}
                                    </p>
                                </div>
                            ) : (
                                <form
                                    className="collaborative-puzzle__form"
                                    onSubmit={handleSubmit}
                                >
                                    <input
                                        type="text"
                                        aria-label="Your contribution answer"
                                        maxLength={255}
                                        value={answer}
                                        onChange={(event) => {
                                            setAnswer(event.target.value);
                                            setSubmissionError(null);
                                        }}
                                        placeholder="Enter your answer..."
                                        disabled={submitting}
                                    />

                                    <button
                                        type="submit"
                                        className="button button--primary"
                                        disabled={submitting || !answer.trim() || !online}
                                    >
                                        {submitting
                                            ? 'Checking...'
                                            : online
                                                ? 'Submit Contribution'
                                                : 'Waiting for connection'}
                                    </button>
                                </form>
                            )}

                            <div className="collaborative-puzzle__meta">
                                Attempts: {contributionData.attemptsUsed ?? 0}
                            </div>

                            {submissionError && (
                                <div
                                    className="collaborative-puzzle__banner collaborative-puzzle__banner--error"
                                    role="alert"
                                >
                                    <strong>Submission failed</strong>
                                    <p>{submissionError}</p>
                                </div>
                            )}

                            {feedback && (
                                <div
                                    className={`collaborative-puzzle__banner ${
                                        feedback.correct
                                            ? 'collaborative-puzzle__banner--success'
                                            : 'collaborative-puzzle__banner--error'
                                    }`}
                                    role="status"
                                >
                                    <strong>
                                        {feedback.correct
                                            ? 'Correct answer'
                                            : 'Incorrect answer'}
                                    </strong>
                                    <p>{feedback.message}</p>
                                </div>
                            )}
                        </div>
                    </>
                ) : null}
            </div>
        </article>
    );
}

export default CollaborativePuzzle;