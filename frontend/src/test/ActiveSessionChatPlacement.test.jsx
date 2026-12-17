import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, render, screen, within } from '@testing-library/react';

import { AuthContext } from '../auth/AuthContext.jsx';
import ActiveSession from '../features/session/ActiveSession';
import * as chatApi from '../features/chat/chatApi';
import * as sessionApi from '../services/sessionApi';
import * as inventoryApi from '../features/inventory/inventoryApi';

vi.mock('../features/evidence/EvidenceJournal', () => ({
    default: () => <div data-testid="evidence-journal" />
}));

vi.mock('../features/exploration/InvestigationMap', () => ({
    default: () => <div data-testid="investigation-map" />
}));

vi.mock('../features/inventory/InventoryBar', () => ({
    default: () => <div data-testid="inventory-bar" className="inventory-bar" />
}));

vi.mock('../features/session/MissionResults', () => ({
    default: () => <div data-testid="mission-results" />
}));

async function renderSession(mode) {
    vi.spyOn(inventoryApi, 'getPlayerInventory').mockResolvedValue([]);
    vi.spyOn(sessionApi, 'getSessionState').mockResolvedValue({
        sessionId: 's-1',
        stateVersion: 1,
        status: 'ACTIVE',
        hasChanges: false
    });
    vi.spyOn(chatApi, 'getChatMessages').mockResolvedValue([]);

    const view = render(
        <AuthContext.Provider value={{ user: { id: 'user-1' } }}>
            <ActiveSession
                session={{
                    id: `s-${mode}`,
                    status: 'ACTIVE',
                    mode,
                    missionTitle: 'Footer Mission'
                }}
            />
        </AuthContext.Provider>
    );

    await act(async () => {
        await Promise.resolve();
    });

    return view;
}

describe('ActiveSession footer', () => {
    afterEach(() => {
        cleanup();
        vi.restoreAllMocks();
    });

    it('places the Team Chat button next to the inventory instead of the header', async () => {
        const { container } = await renderSession('TEAM');

        const footer = container.querySelector('.active-session__footer');
        const header = container.querySelector('.active-session__header');

        expect(within(footer).getByTestId('inventory-bar')).toBeInTheDocument();
        expect(within(footer).getByRole('button', { name: /team chat/i })).toBeInTheDocument();
        expect(within(header).queryByRole('button', { name: /team chat/i })).toBeNull();
        expect(within(header).getByRole('button', { name: /abandon mission/i })).toBeInTheDocument();
    });

    it('shows only the inventory in the footer for solo missions', async () => {
        const { container } = await renderSession('SOLO');

        const footer = container.querySelector('.active-session__footer');

        expect(within(footer).getByTestId('inventory-bar')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /team chat/i })).toBeNull();
    });
});
