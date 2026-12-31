import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';

import LobbyPage from './LobbyPage';
import { getLobby } from '../../services/lobbyApi';
import { getSession } from '../../services/sessionApi';

vi.mock('../../services/lobbyApi', () => ({
    getLobby: vi.fn(),
    startLobbyMission: vi.fn()
}));

vi.mock('../../services/sessionApi', () => ({
    getSession: vi.fn(),
    getActiveSession: vi.fn()
}));

const LEADER_ID = '00000000-0000-4000-8000-000000000001';
const PARTNER_ID = '00000000-0000-4000-8000-000000000002';

const INITIAL_LOBBY = {
    id: 'lobby-1',
    teamId: 'team-1',
    missionVersionId: 'ver-1',
    createdByUserId: LEADER_ID,
    status: 'WAITING',
    members: [
        { id: 'lm-1', userId: LEADER_ID, displayName: 'Alice' }
    ]
};

describe('LobbyPage automatic synchronization', () => {
    beforeEach(() => {
        vi.useFakeTimers();
        vi.clearAllMocks();
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('automatically syncs new lobby members and enables Start Mission without manual refresh', async () => {
        const onLobbyUpdated = vi.fn();

        getLobby.mockResolvedValue({
            ...INITIAL_LOBBY,
            members: [
                { id: 'lm-1', userId: LEADER_ID, displayName: 'Alice' },
                { id: 'lm-2', userId: PARTNER_ID, displayName: 'Bob' }
            ]
        });

        render(
            <LobbyPage
                initialLobby={INITIAL_LOBBY}
                currentUserId={LEADER_ID}
                onLobbyUpdated={onLobbyUpdated}
                pollIntervalMs={1000}
            />
        );

        expect(screen.getByRole('button', { name: 'Start Mission' })).toBeDisabled();

        await act(async () => {
            await vi.advanceTimersByTimeAsync(1000);
        });

        expect(screen.getByText('Bob')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Start Mission' })).toBeEnabled();
        expect(onLobbyUpdated).toHaveBeenCalledTimes(1);
    });

    it('automatically enters the active session for non-leader players when the lobby starts', async () => {
        const onSessionStarted = vi.fn();
        const startedSession = {
            id: 'session-99',
            mode: 'TEAM',
            status: 'ACTIVE'
        };

        getLobby.mockResolvedValue({
            ...INITIAL_LOBBY,
            status: 'STARTED',
            sessionId: 'session-99',
            members: [
                { id: 'lm-1', userId: LEADER_ID, displayName: 'Alice' },
                { id: 'lm-2', userId: PARTNER_ID, displayName: 'Bob' }
            ]
        });
        getSession.mockResolvedValue(startedSession);

        render(
            <LobbyPage
                initialLobby={{
                    ...INITIAL_LOBBY,
                    members: [
                        { id: 'lm-1', userId: LEADER_ID, displayName: 'Alice' },
                        { id: 'lm-2', userId: PARTNER_ID, displayName: 'Bob' }
                    ]
                }}
                currentUserId={PARTNER_ID}
                onSessionStarted={onSessionStarted}
                pollIntervalMs={1000}
            />
        );

        await act(async () => {
            await vi.advanceTimersByTimeAsync(1000);
        });

        expect(getSession).toHaveBeenCalledWith('session-99');
        expect(onSessionStarted).toHaveBeenCalledWith(startedSession);
    });

    it('recovers automatically after a temporary network error during lobby polling', async () => {
        getLobby
            .mockRejectedValueOnce(new TypeError('Failed to fetch'))
            .mockResolvedValueOnce({
                ...INITIAL_LOBBY,
                members: [
                    { id: 'lm-1', userId: LEADER_ID, displayName: 'Alice' },
                    { id: 'lm-2', userId: PARTNER_ID, displayName: 'Bob' }
                ]
            });

        render(
            <LobbyPage
                initialLobby={INITIAL_LOBBY}
                currentUserId={LEADER_ID}
                pollIntervalMs={1000}
            />
        );

        await act(async () => {
            await vi.advanceTimersByTimeAsync(1000);
        });

        expect(screen.getByRole('status')).toHaveTextContent(
            /Connection lost while syncing lobby/i
        );

        await act(async () => {
            await vi.advanceTimersByTimeAsync(1000);
        });

        expect(screen.getByText('Bob')).toBeInTheDocument();
        expect(screen.queryByText(/Connection lost/i)).not.toBeInTheDocument();
    });
});