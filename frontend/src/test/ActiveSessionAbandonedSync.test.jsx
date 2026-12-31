import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';

import ActiveSession from '../features/session/ActiveSession';
import { DEFAULT_SYNC_INTERVAL_MS } from '../hooks/useSessionSync';
import * as sessionApi from '../services/sessionApi';
import * as inventoryApi from '../features/inventory/inventoryApi';
import { resetConnectionState } from '../services/connectionMonitor';

vi.mock('../features/evidence/EvidenceJournal', () => ({
    default: () => <div data-testid="evidence-journal" />
}));

vi.mock('../features/exploration/InvestigationMap', () => ({
    default: () => <div data-testid="investigation-map" />
}));

vi.mock('../features/inventory/InventoryBar', () => ({
    default: () => <div data-testid="inventory-bar" />
}));

describe('ActiveSession remote abandonment synchronization', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.useRealTimers();
        resetConnectionState();
    });

    it('notifies teammates and offers Back to Missions when the session is abandoned remotely', async () => {
        const onSessionAbandoned = vi.fn();

        vi.spyOn(inventoryApi, 'getPlayerInventory').mockResolvedValue([]);
        vi.spyOn(sessionApi, 'getSession').mockResolvedValue({
            id: 'session-team-1',
            mode: 'TEAM',
            status: 'ABANDONED'
        });
        vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce({
                sessionId: 'session-team-1',
                stateVersion: 1,
                status: 'ACTIVE',
                hasChanges: false
            })
            .mockResolvedValueOnce({
                sessionId: 'session-team-1',
                stateVersion: 2,
                status: 'ABANDONED',
                hasChanges: true
            });

        render(
            <ActiveSession
                session={{
                    id: 'session-team-1',
                    mode: 'TEAM',
                    status: 'ACTIVE',
                    missionTitle: 'The Blackwood Case'
                }}
                onSessionAbandoned={onSessionAbandoned}
            />
        );

        await act(async () => {
            await Promise.resolve();
        });

        await act(async () => {
            await vi.advanceTimersByTimeAsync(DEFAULT_SYNC_INTERVAL_MS);
        });

        expect(screen.getByRole('heading', { name: 'Mission Abandoned' })).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Back to Missions' }));
        expect(onSessionAbandoned).toHaveBeenCalledTimes(1);
    });
});