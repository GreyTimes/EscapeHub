import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';

import ActiveSession from '../features/session/ActiveSession';
import { DEFAULT_SYNC_INTERVAL_MS } from '../hooks/useSessionSync';
import * as sessionApi from '../services/sessionApi';
import * as inventoryApi from '../features/inventory/inventoryApi';

vi.mock('../features/evidence/EvidenceJournal', () => ({
    default: ({ refreshTrigger }) => (
        <div data-testid="evidence-journal" data-refresh={refreshTrigger} />
    )
}));

vi.mock('../features/exploration/InvestigationMap', () => ({
    default: ({ syncVersion, onProgressChanged }) => (
        <div data-testid="investigation-map" data-sync={syncVersion}>
            <button type="button" onClick={onProgressChanged}>
                Complete Local Action
            </button>
        </div>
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

describe('ActiveSession Multiplayer State Synchronization', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        cleanup();
        vi.restoreAllMocks();
        vi.useRealTimers();
    });

    it('synchronizes shared UI on remote changes, updates immediately on local action, and keeps personal inventory isolated', async () => {
        const getInventorySpy = vi
            .spyOn(inventoryApi, 'getPlayerInventory')
            .mockResolvedValue([{ id: 'item-1', name: 'Keycard' }]);

        const getStateSpy = vi
            .spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce({
                sessionId: 'session-abc',
                stateVersion: 1,
                status: 'ACTIVE',
                hasChanges: false
            })
            .mockResolvedValueOnce({
                sessionId: 'session-abc',
                stateVersion: 2,
                status: 'ACTIVE',
                hasChanges: true
            })
            .mockResolvedValueOnce({
                sessionId: 'session-abc',
                stateVersion: 3,
                status: 'ACTIVE',
                hasChanges: true
            });

        render(
            <ActiveSession
                session={{
                    id: 'session-abc',
                    status: 'ACTIVE',
                    mode: 'TEAM',
                    missionTitle: 'Vault Heist'
                }}
            />
        );

        await act(async () => {
            await Promise.resolve();
        });

        const journal = screen.getByTestId('evidence-journal');
        const map = screen.getByTestId('investigation-map');

        expect(journal.getAttribute('data-refresh')).toBe('0');
        expect(map.getAttribute('data-sync')).toBe('0');
        expect(getInventorySpy).toHaveBeenCalledTimes(1);

        // Remote teammate action updates stateVersion to 2
        await act(async () => {
            await vi.advanceTimersByTimeAsync(DEFAULT_SYNC_INTERVAL_MS);
        });

        expect(journal.getAttribute('data-refresh')).toBe('1');
        expect(map.getAttribute('data-sync')).toBe('1');
        // Personal inventory is NOT re-fetched on shared state sync
        expect(getInventorySpy).toHaveBeenCalledTimes(1);

        // Local player action triggers immediate UI update & sync
        await act(async () => {
            fireEvent.click(
                screen.getByRole('button', { name: /complete local action/i })
            );
            await Promise.resolve();
        });

        expect(journal.getAttribute('data-refresh')).toBe('3');
        expect(map.getAttribute('data-sync')).toBe('2');
        expect(getStateSpy).toHaveBeenCalledTimes(3);
    });
});