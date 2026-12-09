import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';

import ActiveSession from '../features/session/ActiveSession';
import { DEFAULT_SYNC_INTERVAL_MS } from '../hooks/useSessionSync';
import * as sessionApi from '../services/sessionApi';
import * as inventoryApi from '../features/inventory/inventoryApi';
import { resetConnectionState } from '../services/connectionMonitor';

vi.mock('../features/evidence/EvidenceJournal', () => ({
    default: ({ refreshTrigger }) => (
        <div data-testid="evidence-journal" data-refresh={refreshTrigger} />
    )
}));

vi.mock('../features/exploration/InvestigationMap', () => ({
    default: ({ syncVersion }) => (
        <div data-testid="investigation-map" data-sync={syncVersion} />
    )
}));

vi.mock('../features/inventory/InventoryBar', () => ({
    default: ({ items }) => (
        <div data-testid="inventory-bar" data-count={items.length} />
    )
}));

vi.mock('../features/session/MissionResults', () => ({
    default: () => <div data-testid="mission-results" />
}));

const INTERVAL = DEFAULT_SYNC_INTERVAL_MS;

const SESSION = {
    id: 'session-abc',
    status: 'ACTIVE',
    mode: 'TEAM',
    missionTitle: 'Vault Heist'
};

function state(version, overrides = {}) {
    return {
        sessionId: SESSION.id,
        stateVersion: version,
        status: 'ACTIVE',
        hasChanges: false,
        ...overrides
    };
}

async function advance(ms) {
    await act(async () => {
        await vi.advanceTimersByTimeAsync(ms);
    });
}

async function renderSession() {
    render(<ActiveSession session={SESSION} />);

    await act(async () => {
        await Promise.resolve();
    });
}

async function loseConnectionThreeTimes() {
    await advance(INTERVAL);
    await advance(INTERVAL);
    await advance(2 * INTERVAL);
}

describe('ActiveSession reconnection and state recovery', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.useRealTimers();
        resetConnectionState();
    });

    it('shows the connection state, then restores the game interface from the backend after reconnecting', async () => {
        const getInventory = vi
            .spyOn(inventoryApi, 'getPlayerInventory')
            .mockResolvedValueOnce([{ id: 'item-1', name: 'Keycard' }])
            .mockResolvedValue([
                { id: 'item-1', name: 'Keycard' },
                { id: 'item-2', name: 'Lantern' }
            ]);

        const getSession = vi
            .spyOn(sessionApi, 'getSession')
            .mockResolvedValue(SESSION);

        vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(5))
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockResolvedValue(state(5));

        await renderSession();

        expect(screen.getByTestId('investigation-map')).toHaveAttribute('data-sync', '0');
        expect(screen.getByTestId('inventory-bar')).toHaveAttribute('data-count', '1');

        await advance(INTERVAL);

        expect(screen.getByRole('status')).toHaveTextContent('Connection lost. Reconnecting...');

        await advance(INTERVAL);
        await advance(2 * INTERVAL);

        expect(screen.getByRole('alert')).toHaveTextContent('You are offline.');
        expect(screen.getByTestId('investigation-map')).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: 'Vault Heist' })).toBeInTheDocument();

        await advance(15000);

        expect(screen.queryByRole('alert')).toBeNull();
        expect(screen.getByRole('status')).toHaveTextContent('Reconnected.');
        expect(screen.getByTestId('investigation-map')).toHaveAttribute('data-sync', '1');
        expect(screen.getByTestId('evidence-journal')).toHaveAttribute('data-refresh', '1');
        expect(getInventory).toHaveBeenCalledTimes(2);
        expect(screen.getByTestId('inventory-bar')).toHaveAttribute('data-count', '2');
        expect(getSession).toHaveBeenCalledWith(SESSION.id);
    });

    it('shows the results when the team completed the mission while the player was offline', async () => {
        vi.spyOn(inventoryApi, 'getPlayerInventory').mockResolvedValue([]);
        vi.spyOn(sessionApi, 'getSession').mockResolvedValue({
            ...SESSION,
            status: 'COMPLETED'
        });
        vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(2))
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockResolvedValue(state(6, { status: 'COMPLETED', hasChanges: true }));

        await renderSession();
        await advance(INTERVAL);
        await advance(INTERVAL);

        expect(screen.getByTestId('mission-results')).toBeInTheDocument();
    });

    it('keeps the session interface usable through repeated failures', async () => {
        vi.spyOn(inventoryApi, 'getPlayerInventory').mockResolvedValue([]);
        vi.spyOn(sessionApi, 'getSession').mockResolvedValue(SESSION);

        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValue(new TypeError('Failed to fetch'));

        await renderSession();
        await loseConnectionThreeTimes();
        await advance(10 * 60 * 1000);

        expect(getState.mock.calls.length).toBeGreaterThan(40);
        expect(screen.getByRole('alert')).toHaveTextContent('You are offline.');
        expect(screen.getByTestId('investigation-map')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /abandon mission/i })).toBeEnabled();
    });

    it('lets the player retry immediately from the offline banner', async () => {
        vi.spyOn(inventoryApi, 'getPlayerInventory').mockResolvedValue([]);
        vi.spyOn(sessionApi, 'getSession').mockResolvedValue(SESSION);

        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockResolvedValue(state(1));

        await renderSession();
        await loseConnectionThreeTimes();

        const callsBefore = getState.mock.calls.length;

        await act(async () => {
            screen.getByRole('button', { name: /retry now/i }).click();
            await Promise.resolve();
        });

        expect(getState.mock.calls.length).toBe(callsBefore + 1);
        expect(screen.getByRole('status')).toHaveTextContent('Reconnected.');
    });
});
