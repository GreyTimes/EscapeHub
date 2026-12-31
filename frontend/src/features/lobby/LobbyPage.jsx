import { useCallback, useEffect, useRef, useState } from 'react';

import {
    getLobby,
    startLobbyMission
} from '../../services/lobbyApi';
import {
    getActiveSession,
    getSession
} from '../../services/sessionApi';
import {
    getRetryDelay,
    isConnectionProblem
} from '../../services/connectionMonitor';

import LobbyMembers from './LobbyMembers';

export const DEFAULT_LOBBY_POLL_INTERVAL_MS = 2000;
const MAX_LOBBY_RETRY_DELAY_MS = 10000;

function LobbyPage({
                       initialLobby,
                       currentUserId,
                       memberNames = {},
                       onSessionStarted,
                       onLobbyUpdated,
                       pollIntervalMs = DEFAULT_LOBBY_POLL_INTERVAL_MS
                   }) {
    const [lobby, setLobby] = useState(initialLobby);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState('');
    const [syncNotice, setSyncNotice] = useState('');

    const inFlightRef = useRef(false);
    const startedTriggeredRef = useRef(false);
    const failuresRef = useRef(0);
    const onSessionStartedRef = useRef(onSessionStarted);
    const onLobbyUpdatedRef = useRef(onLobbyUpdated);

    useEffect(() => {
        onSessionStartedRef.current = onSessionStarted;
    }, [onSessionStarted]);

    useEffect(() => {
        onLobbyUpdatedRef.current = onLobbyUpdated;
    }, [onLobbyUpdated]);

    useEffect(() => {
        setLobby(initialLobby);
        startedTriggeredRef.current = false;
        failuresRef.current = 0;
        setSyncNotice('');
    }, [initialLobby?.id]);

    const enterStartedSession = useCallback(async (startedLobby) => {
        if (startedTriggeredRef.current) {
            return;
        }

        startedTriggeredRef.current = true;

        try {
            const session = startedLobby.sessionId
                ? await getSession(startedLobby.sessionId)
                : await getActiveSession();

            if (session) {
                onSessionStartedRef.current?.(session);
            } else {
                startedTriggeredRef.current = false;
            }
        } catch {
            // Allow subsequent poll or manual refresh to retry entering the session.
            startedTriggeredRef.current = false;
        }
    }, []);

    const syncLobby = useCallback(async ({ silent = true } = {}) => {
        if (!lobby?.id || inFlightRef.current) {
            return null;
        }

        inFlightRef.current = true;

        try {
            const updated = await getLobby(
                lobby.id,
                silent ? { silentError: true } : {}
            );

            if (!updated) {
                return null;
            }

            failuresRef.current = 0;
            setSyncNotice('');
            setLobby(updated);
            onLobbyUpdatedRef.current?.(updated);

            if (updated.status === 'STARTED') {
                await enterStartedSession(updated);
            }

            return updated;
        } catch (requestError) {
            if (!silent) {
                throw requestError;
            }

            failuresRef.current += 1;

            if (isConnectionProblem(requestError)) {
                setSyncNotice(
                    'Connection lost while syncing lobby. Retrying automatically...'
                );
            }

            return null;
        } finally {
            inFlightRef.current = false;
        }
    }, [lobby?.id, enterStartedSession]);

    useEffect(() => {
        if (!lobby?.id || lobby.status !== 'WAITING') {
            return undefined;
        }

        let cancelled = false;
        let timerId = null;

        function scheduleNext() {
            if (cancelled || startedTriggeredRef.current) {
                return;
            }

            const delay = failuresRef.current > 0
                ? getRetryDelay(
                    failuresRef.current,
                    pollIntervalMs,
                    MAX_LOBBY_RETRY_DELAY_MS
                )
                : pollIntervalMs;

            timerId = window.setTimeout(runPoll, delay);
        }

        async function runPoll() {
            window.clearTimeout(timerId);

            const updated = await syncLobby({ silent: true });

            if (!cancelled && updated?.status !== 'STARTED') {
                scheduleNext();
            }
        }

        function handleOnline() {
            runPoll();
        }

        window.addEventListener('online', handleOnline);
        scheduleNext();

        return () => {
            cancelled = true;
            window.clearTimeout(timerId);
            window.removeEventListener('online', handleOnline);
        };
    }, [lobby?.id, lobby?.status, pollIntervalMs, syncLobby]);

    async function handleRefresh() {
        setError('');
        setLoading(true);

        try {
            await syncLobby({ silent: false });
        } catch (requestError) {
            setError(requestError.message);
        } finally {
            setLoading(false);
        }
    }

    async function handleStartMission() {
        setError('');
        setLoading(true);

        try {
            const session = await startLobbyMission(lobby.id);
            startedTriggeredRef.current = true;
            onSessionStarted?.(session);
        } catch (requestError) {
            setError(requestError.message);
        } finally {
            setLoading(false);
        }
    }

    const members = lobby.members ?? [];
    const isLeader =
        lobby.createdByUserId === currentUserId;

    const hasEnoughParticipants = members.length >= 2;

    return (
        <section className="app-card lobby-card">
            <h3>Team Lobby</h3>

            <p>
                Mission: The selected mission will begin when
                the team leader starts it.
            </p>

            <p>
                <strong>Status:</strong> {lobby.status}
            </p>

            <p>
                <strong>Players:</strong> {members.length} / 6
            </p>

            {syncNotice && (
                <p role="status">{syncNotice}</p>
            )}

            <LobbyMembers
                members={members}
                createdByUserId={lobby.createdByUserId}
                currentUserId={currentUserId}
                memberNames={memberNames}
            />

            <button
                type="button"
                onClick={handleRefresh}
                disabled={loading}
            >
                {loading ? 'Refreshing...' : 'Refresh Members'}
            </button>

            {lobby.status === 'WAITING' && isLeader && (
                <div className="lobby-card__actions">
                    <button
                        type="button"
                        className="button button--primary"
                        onClick={handleStartMission}
                        disabled={loading || !hasEnoughParticipants}
                    >
                        {loading ? 'Starting...' : 'Start Mission'}
                    </button>

                    {!hasEnoughParticipants && (
                        <p>
                            At least two players are required
                            before the mission can start.
                        </p>
                    )}
                </div>
            )}

            {lobby.status === 'WAITING' && !isLeader && (
                <p>
                    Waiting for the team leader to start the mission...
                </p>
            )}

            {error && (
                <p role="alert">
                    {error}
                </p>
            )}
        </section>
    );
}

export default LobbyPage;