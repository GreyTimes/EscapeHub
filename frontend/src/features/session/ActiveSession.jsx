
import { useCallback, useEffect, useState } from 'react';

import {
    abandonSession,
    getSession,
    MISSION_COMPLETED_EVENT
} from '../../services/sessionApi';

import useSessionSync from '../../hooks/useSessionSync';
import ConnectionStatusBanner from '../../components/ConnectionStatusBanner';

import InvestigationMap from '../exploration/InvestigationMap';
import EvidenceJournal from '../evidence/EvidenceJournal';
import MissionResults from './MissionResults';
import InventoryBar from '../inventory/InventoryBar';
import TeamChat from '../chat/TeamChat';
import {
    getPlayerInventory,
    INVENTORY_SLOTS
} from '../inventory/inventoryApi';
import { apiRequest } from '../../services/api';

import '../../styles/game.css';

function ActiveSession({
                           session,
                           mission,
                           onSessionAbandoned,
                           onLogout,
                           logoutLoading = false,
                           logoutError = ''
                       }) {
    const [currentSession, setCurrentSession] = useState(session);

    const [loading, setLoading] = useState(false);
    const [error, setError] = useState(null);

    const [inventory, setInventory] = useState([]);
    const [inventoryLoading, setInventoryLoading] = useState(true);
    const [inventoryError, setInventoryError] = useState(null);

    const [journalRefreshTrigger, setJournalRefreshTrigger] = useState(0);

    const [playerNames, setPlayerNames] = useState({});
    const [catalogueTitle, setCatalogueTitle] = useState(null);



    useEffect(() => {
        setCurrentSession(session);
    }, [session]);

    const sessionId = currentSession.id;
    const isActive = currentSession.status === 'ACTIVE';
    const isTeamMode = currentSession.mode === 'TEAM';

    const knownTitle =
        mission?.title ??
        currentSession.missionTitle ??
        currentSession.mission?.title ??
        null;

    const missionVersionId = currentSession.missionVersionId;

    useEffect(() => {
        if (knownTitle || !missionVersionId) {
            return undefined;
        }

        let cancelled = false;

        apiRequest('/missions', { silentError: true })
            .then((missions) => {
                if (cancelled || !Array.isArray(missions)) {
                    return;
                }

                const match = missions.find(
                    (entry) => entry.missionVersionId === missionVersionId
                );

                if (match?.title) {
                    setCatalogueTitle(match.title);
                }
            })
            .catch(() => {});

        return () => {
            cancelled = true;
        };
    }, [knownTitle, missionVersionId]);

    const handlePlayersChanged = useCallback((players) => {
        const names = {};

        for (const player of players) {
            names[player.userId] = player.currentPlayer
                ? 'You'
                : player.displayName;
        }

        setPlayerNames((previous) => {
            const previousKeys = Object.keys(previous);
            const nextKeys = Object.keys(names);

            const unchanged =
                previousKeys.length === nextKeys.length &&
                nextKeys.every((key) => previous[key] === names[key]);

            return unchanged ? previous : names;
        });
    }, []);

    async function loadInventory() {
        if (!sessionId) {
            return;
        }

        setInventoryLoading(true);
        setInventoryError(null);

        try {
            const items = await getPlayerInventory(sessionId);
            setInventory(items ?? []);
        } catch (requestError) {
            setInventoryError(requestError.message);
        } finally {
            setInventoryLoading(false);
        }
    }

    useEffect(() => {
        if (isActive) {
            loadInventory();
        }
    }, [sessionId, isActive]);

    const refreshSessionStatus = useCallback(async () => {
        if (!sessionId) {
            return;
        }

        try {
            const latest = await getSession(sessionId);

            if (latest) {
                setCurrentSession(latest);
            }
        } catch {
            // Ignore transient refresh errors
        }
    }, [sessionId]);

    const handleRemoteStateChange = useCallback(
        (remoteState) => {
            setJournalRefreshTrigger((previous) => previous + 1);

            if (
                remoteState?.status &&
                remoteState.status !== currentSession.status
            ) {
                refreshSessionStatus();
            }
        },
        [currentSession.status, refreshSessionStatus]
    );

    const handleReconnect = useCallback(() => {
        refreshSessionStatus();
        loadInventory();
    }, [refreshSessionStatus, sessionId]);

    const { syncVersion, triggerSync, retryNow } = useSessionSync({
        sessionId,
        enabled: isActive,
        onStateChange: handleRemoteStateChange,
        onReconnect: handleReconnect
    });

    useEffect(() => {
        if (!isActive) {
            return undefined;
        }

        function handleMissionCompleted(event) {
            if (event.detail?.sessionId === sessionId) {
                refreshSessionStatus();
            }
        }

        window.addEventListener(
            MISSION_COMPLETED_EVENT,
            handleMissionCompleted
        );

        return () => {
            window.removeEventListener(
                MISSION_COMPLETED_EVENT,
                handleMissionCompleted
            );
        };
    }, [sessionId, isActive, refreshSessionStatus]);

    async function handleAbandon() {
        setError(null);
        setLoading(true);

        try {
            const abandoned = await abandonSession(sessionId);
            onSessionAbandoned?.(abandoned);
        } catch (requestError) {
            setError(requestError.message);
        } finally {
            setLoading(false);
        }
    }

    function handleProgressChanged() {
        setJournalRefreshTrigger((previous) => previous + 1);
        triggerSync();
    }

    if (currentSession.status === 'COMPLETED') {
        return (
            <MissionResults
                sessionId={sessionId}
                onBackToMissions={() => onSessionAbandoned?.(currentSession)}
            />
        );
    }

    if (currentSession.status === 'ABANDONED') {
        return (
            <section className="app-card">
                <span className="app-card__eyebrow">SESSION ENDED</span>
                <h2>Mission Abandoned</h2>

                <p>
                    This mission session has been abandoned and is no longer active.
                </p>

                <button
                    type="button"
                    className="button button--primary"
                    onClick={() => onSessionAbandoned?.(currentSession)}
                >
                    Back to Missions
                </button>
            </section>
        );
    }

    const missionTitle = knownTitle ?? catalogueTitle ?? 'Active Mission';

    const shortSessionId = sessionId
        ? sessionId.substring(0, 8)
        : 'Unknown';

    return (
        <section className="active-session">
            {isActive && <ConnectionStatusBanner onRetry={retryNow} />}

            {/* 1. Scenario information */}

            <header className="active-session__header">
                <div className="active-session__identity">
                    <div className="active-session__eyebrow">
                        ESCAPEHUB / INVESTIGATION
                    </div>

                    <h1>{missionTitle}</h1>

                    <div className="active-session__meta">
                        <span>
                            {currentSession.mode === 'TEAM'
                                ? 'Team investigation'
                                : 'Solo investigation'}
                        </span>

                        <span className="active-session__session-id">
                            Session #{shortSessionId}
                        </span>
                    </div>
                </div>

                <div className="active-session__controls">



                    <span
                        className={`session-status ${
                            isActive
                                ? 'session-status--active'
                                : 'session-status--inactive'
                        }`}
                    >
                        {currentSession.status}
                    </span>

                    {isActive && (
                        <button
                            className="button button--danger"
                            type="button"
                            onClick={handleAbandon}
                            disabled={loading || logoutLoading}
                        >
                            {loading ? 'Abandoning...' : 'Abandon Mission'}
                        </button>
                    )}

                    <button
                        className="button button--secondary"
                        type="button"
                        onClick={onLogout}
                        disabled={logoutLoading || !onLogout}
                    >
                        {logoutLoading ? 'Signing out...' : 'Logout'}
                    </button>
                </div>
            </header>

            {/* 2. Shared evidence journal */}

            <EvidenceJournal
                sessionId={sessionId}
                refreshTrigger={journalRefreshTrigger}
                playerNames={playerNames}
            />

            {/* 3. Investigation Map */}

            {isActive && (
                <InvestigationMap
                    sessionId={sessionId}
                    inventoryFull={inventory.length >= INVENTORY_SLOTS}
                    onInventoryChanged={loadInventory}
                    onProgressChanged={handleProgressChanged}
                    onPlayersChanged={handlePlayersChanged}
                    syncVersion={syncVersion}
                />
            )}

            {(error || logoutError) && (
                <div className="active-session__error" role="alert">
                    {error && <p>{error}</p>}
                    {logoutError && <p>{logoutError}</p>}
                </div>
            )}

            {/* 4. Personal inventory */}

            {isActive && (
                <div className="active-session__footer">
                    <InventoryBar
                        items={inventory}
                        loading={inventoryLoading}
                        error={inventoryError}
                        onRefresh={loadInventory}
                    />

                    {isTeamMode && (
                        <div className="active-session__chat">
                            <TeamChat
                                sessionId={sessionId}
                                enabled={isActive && isTeamMode}
                                syncTrigger={syncVersion}
                                playerNames={playerNames}
                            />
                        </div>
                    )}
                </div>
            )}
        </section>
    );
}

export default ActiveSession;
