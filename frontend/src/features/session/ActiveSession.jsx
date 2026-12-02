import { useEffect, useState } from 'react';

import {
    abandonSession,
    getSession,
    MISSION_COMPLETED_EVENT
} from '../../services/sessionApi';
import InvestigationMap from '../exploration/InvestigationMap';
import EvidenceJournal from '../evidence/EvidenceJournal';
import MissionResults from './MissionResults';
import InventoryBar from '../inventory/InventoryBar';
import { getPlayerInventory, INVENTORY_SLOTS } from '../inventory/inventoryApi';

const STATUS_REFRESH_MS = 10000;

function ActiveSession({ session, onSessionAbandoned }) {
    const [currentSession, setCurrentSession] = useState(session);
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState(null);
    const [inventory, setInventory] = useState([]);
    const [inventoryLoading, setInventoryLoading] = useState(false);
    const [inventoryError, setInventoryError] = useState(null);

    useEffect(() => {
        setCurrentSession(session);
    }, [session]);

    const sessionId = currentSession.id;
    const isActive = currentSession.status === 'ACTIVE';

    async function loadInventory() {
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

    useEffect(() => {
        if (!isActive) {
            return undefined;
        }

        let cancelled = false;

        async function refreshStatus() {
            try {
                const latest = await getSession(sessionId);

                if (!cancelled && latest) {
                    setCurrentSession(latest);
                }
            } catch {
                return;
            }
        }

        function handleMissionCompleted(event) {
            if (event.detail?.sessionId === sessionId) {
                refreshStatus();
            }
        }

        window.addEventListener(MISSION_COMPLETED_EVENT, handleMissionCompleted);
        const intervalId = window.setInterval(refreshStatus, STATUS_REFRESH_MS);

        return () => {
            cancelled = true;
            window.removeEventListener(MISSION_COMPLETED_EVENT, handleMissionCompleted);
            window.clearInterval(intervalId);
        };
    }, [sessionId, isActive]);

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

    if (currentSession.status === 'COMPLETED') {
        return (
            <MissionResults
                sessionId={sessionId}
                onBackToMissions={() => onSessionAbandoned?.(currentSession)}
            />
        );
    }

    return (
        <section>
            <h2>Active Mission Session</h2>

            <p><strong>Session ID:</strong> {sessionId}</p>
            <p><strong>Mode:</strong> {currentSession.mode}</p>
            <p><strong>Status:</strong> {currentSession.status}</p>
            {currentSession.teamId && (
                <p><strong>Team ID:</strong> {currentSession.teamId}</p>
            )}

            {isActive && (
                <>
                    <button
                        type="button"
                        onClick={handleAbandon}
                        disabled={loading}
                    >
                        {loading ? 'Abandoning...' : 'Abandon Session'}
                    </button>

                    <InvestigationMap
                        sessionId={sessionId}
                        inventoryFull={inventory.length >= INVENTORY_SLOTS}
                        onInventoryChanged={loadInventory}
                    />
                </>
            )}

            {error && (
                <p role="alert">
                    {error}
                </p>
            )}

            <EvidenceJournal sessionId={sessionId} />

            {isActive && (
                <InventoryBar
                    items={inventory}
                    loading={inventoryLoading}
                    error={inventoryError}
                    onRefresh={loadInventory}
                />
            )}
        </section>
    );
}

export default ActiveSession;
