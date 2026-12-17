import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
    act,
    cleanup,
    fireEvent,
    render,
    screen
} from '@testing-library/react';

import { AuthContext } from '../auth/AuthContext.jsx';
import TeamChat from '../features/chat/TeamChat';
import { CHAT_POLL_INTERVAL_MS } from '../features/chat/useTeamChat';
import * as chatApi from '../features/chat/chatApi';
import ActiveSession from '../features/session/ActiveSession';
import * as sessionApi from '../services/sessionApi';
import * as inventoryApi from '../features/inventory/inventoryApi';

vi.mock('../features/evidence/EvidenceJournal', () => ({
    default: () => <div data-testid="evidence-journal" />
}));

vi.mock('../features/exploration/InvestigationMap', () => ({
    default: () => <div data-testid="investigation-map" />
}));

vi.mock('../features/inventory/InventoryBar', () => ({
    default: () => <div data-testid="inventory-bar" />
}));

vi.mock('../features/session/MissionResults', () => ({
    default: () => <div data-testid="mission-results" />
}));

function renderWithAuth(ui, userId = 'user-self-1234') {
    return render(
        <AuthContext.Provider value={{ user: userId ? { id: userId } : null }}>
            {ui}
        </AuthContext.Provider>
    );
}

describe('TeamChat', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        cleanup();
        vi.restoreAllMocks();
        vi.useRealTimers();
    });

    it('shows loading state, then empty state when no messages exist', async () => {
        let resolveMessages;
        const pendingPromise = new Promise((resolve) => {
            resolveMessages = resolve;
        });

        vi.spyOn(chatApi, 'getChatMessages').mockReturnValueOnce(
            pendingPromise
        );

        renderWithAuth(
            <TeamChat sessionId="session-1" enabled defaultOpen />
        );

        expect(
            screen.getByText(/loading team messages/i)
        ).toBeInTheDocument();

        await act(async () => {
            resolveMessages([]);
            await pendingPromise;
        });

        expect(
            screen.getByText(/no messages yet/i)
        ).toBeInTheDocument();
    });

    it('renders load error state and recovers on retry', async () => {
        const getMessagesSpy = vi
            .spyOn(chatApi, 'getChatMessages')
            .mockRejectedValueOnce(new Error('Chat service unavailable'))
            .mockResolvedValueOnce([
                {
                    id: 'msg-1',
                    senderUserId: 'user-teammate-9999',
                    content: 'Check the study desk.',
                    sentAt: '2026-12-14T15:30:00Z'
                }
            ]);

        renderWithAuth(
            <TeamChat sessionId="session-1" enabled defaultOpen />
        );

        await act(async () => {
            await Promise.resolve();
            await Promise.resolve();
        });

        expect(screen.getByRole('alert')).toHaveTextContent(
            'Chat service unavailable'
        );

        await act(async () => {
            fireEvent.click(screen.getByRole('button', { name: /retry/i }));
            await Promise.resolve();
            await Promise.resolve();
        });

        expect(getMessagesSpy).toHaveBeenCalledTimes(2);
        expect(
            screen.getByText('Check the study desk.')
        ).toBeInTheDocument();
        expect(screen.getByText('Agent #user-tea')).toBeInTheDocument();
    });

    it('distinguishes self vs teammate messages, displays timestamps, and sends via button or Enter', async () => {
        vi.spyOn(chatApi, 'getChatMessages').mockResolvedValueOnce([
            {
                id: 'msg-1',
                senderUserId: 'user-teammate-5678',
                content: 'Found a cipher note.',
                sentAt: '2026-12-14T15:30:00Z'
            },
            {
                id: 'msg-2',
                senderUserId: 'user-self-1234',
                content: 'Heading to the library now.',
                sentAt: '2026-12-14T15:31:00Z'
            }
        ]);

        let resolveSend;
        const slowSendPromise = new Promise((resolve) => {
            resolveSend = resolve;
        });

        const sendSpy = vi
            .spyOn(chatApi, 'sendChatMessage')
            .mockReturnValueOnce(slowSendPromise)
            .mockResolvedValueOnce({
                id: 'msg-4',
                senderUserId: 'user-self-1234',
                content: 'Sent with Enter key',
                sentAt: '2026-12-14T15:33:00Z'
            });

        renderWithAuth(
            <TeamChat sessionId="session-1" enabled defaultOpen />
        );

        await act(async () => {
            await Promise.resolve();
            await Promise.resolve();
        });

        expect(screen.getByText('Found a cipher note.')).toBeInTheDocument();
        expect(screen.getByText('Agent #user-tea')).toBeInTheDocument();
        expect(
            screen.getByText('Heading to the library now.')
        ).toBeInTheDocument();
        expect(screen.getByText('You')).toBeInTheDocument();

        const input = screen.getByLabelText(/team chat message/i);
        const sendButton = screen.getByRole('button', { name: /^send$/i });

        // Send via button click -> temporarily disables input while sending
        fireEvent.change(input, { target: { value: 'Code is 4815' } });
        fireEvent.click(sendButton);

        expect(input).toBeDisabled();
        expect(
            screen.getByRole('button', { name: /sending/i })
        ).toBeDisabled();

        await act(async () => {
            resolveSend({
                id: 'msg-3',
                senderUserId: 'user-self-1234',
                content: 'Code is 4815',
                sentAt: '2026-12-14T15:32:00Z'
            });
            await slowSendPromise;
        });

        expect(sendSpy).toHaveBeenNthCalledWith(
            1,
            'session-1',
            'Code is 4815'
        );
        expect(screen.getByText('Code is 4815')).toBeInTheDocument();
        expect(input).toHaveValue('');
        expect(input).not.toBeDisabled();

        // Send via Enter key
        fireEvent.change(input, { target: { value: 'Sent with Enter key' } });
        await act(async () => {
            fireEvent.keyDown(input, { key: 'Enter', shiftKey: false });
            await Promise.resolve();
            await Promise.resolve();
        });

        expect(sendSpy).toHaveBeenNthCalledWith(
            2,
            'session-1',
            'Sent with Enter key'
        );
        expect(screen.getByText('Sent with Enter key')).toBeInTheDocument();
    });

    it('shows an error alert and preserves draft text when sending fails', async () => {
        vi.spyOn(chatApi, 'getChatMessages').mockResolvedValueOnce([]);
        vi.spyOn(chatApi, 'sendChatMessage').mockRejectedValueOnce(
            new Error('Network error while sending')
        );

        renderWithAuth(
            <TeamChat sessionId="session-1" enabled defaultOpen />
        );

        await act(async () => {
            await Promise.resolve();
            await Promise.resolve();
        });

        const input = screen.getByLabelText(/team chat message/i);
        fireEvent.change(input, { target: { value: 'Important clue' } });

        await act(async () => {
            fireEvent.click(screen.getByRole('button', { name: /^send$/i }));
            await Promise.resolve();
            await Promise.resolve();
        });

        expect(screen.getByRole('alert')).toHaveTextContent(
            'Network error while sending'
        );
        expect(input).toHaveValue('Important clue');
    });

    it('polls for new messages with afterMessageId, tracks unread badge when closed, and avoids forced scroll when reading history', async () => {
        const getMessagesSpy = vi
            .spyOn(chatApi, 'getChatMessages')
            .mockResolvedValueOnce([
                {
                    id: 'msg-1',
                    senderUserId: 'user-teammate-9999',
                    content: 'First message',
                    sentAt: '2026-12-14T15:30:00Z'
                }
            ])
            .mockResolvedValueOnce([
                {
                    id: 'msg-2',
                    senderUserId: 'user-teammate-9999',
                    content: 'Second message while closed',
                    sentAt: '2026-12-14T15:31:00Z'
                }
            ])
            .mockResolvedValueOnce([
                {
                    id: 'msg-3',
                    senderUserId: 'user-teammate-9999',
                    content: 'Third message while scrolled up',
                    sentAt: '2026-12-14T15:32:00Z'
                }
            ]);

        renderWithAuth(
            <TeamChat
                sessionId="session-1"
                enabled
                defaultOpen={false}
            />
        );

        await act(async () => {
            await Promise.resolve();
            await Promise.resolve();
        });

        expect(getMessagesSpy).toHaveBeenNthCalledWith(1, 'session-1', null, {});

        // Next poll arrives while drawer is closed -> increments unread badge
        await act(async () => {
            await vi.advanceTimersByTimeAsync(CHAT_POLL_INTERVAL_MS);
        });

        expect(getMessagesSpy).toHaveBeenNthCalledWith(
            2,
            'session-1',
            'msg-1',
            { silentError: true }
        );
        expect(
            screen.getByLabelText(/2 unread messages/i)
        ).toBeEmptyDOMElement();
        expect(
            screen.getByRole('button', { name: /team chat/i })
        ).toHaveTextContent(/^Team Chat$/);

        // Open drawer -> clears badge and displays messages
        fireEvent.click(screen.getByRole('button', { name: /team chat/i }));
        expect(
            screen.queryByLabelText(/unread messages/i)
        ).not.toBeInTheDocument();
        expect(
            screen.getByText('Second message while closed')
        ).toBeInTheDocument();

        // Simulate user scrolling up to read older messages
        const logEl = screen.getByRole('log', { name: /team messages/i });
        Object.defineProperty(logEl, 'scrollHeight', {
            configurable: true,
            value: 600
        });
        Object.defineProperty(logEl, 'clientHeight', {
            configurable: true,
            value: 200
        });
        logEl.scrollTop = 50;
        fireEvent.scroll(logEl);

        // Another message arrives -> does not force scrollTop, shows jump button
        await act(async () => {
            await vi.advanceTimersByTimeAsync(CHAT_POLL_INTERVAL_MS);
        });

        expect(
            screen.getByText('Third message while scrolled up')
        ).toBeInTheDocument();
        expect(logEl.scrollTop).toBe(50);

        const jumpButton = screen.getByRole('button', {
            name: /new messages below/i
        });
        fireEvent.click(jumpButton);
        expect(logEl.scrollTop).toBe(600);
    });

    it('renders Team Chat in ActiveSession only for TEAM mode and hides it in SOLO mode', async () => {
        vi.spyOn(inventoryApi, 'getPlayerInventory').mockResolvedValue([]);
        vi.spyOn(sessionApi, 'getSessionState').mockResolvedValue({
            sessionId: 's-1',
            stateVersion: 1,
            status: 'ACTIVE',
            hasChanges: false
        });
        vi.spyOn(chatApi, 'getChatMessages').mockResolvedValue([]);

        const { rerender } = renderWithAuth(
            <ActiveSession
                session={{
                    id: 's-solo',
                    status: 'ACTIVE',
                    mode: 'SOLO',
                    missionTitle: 'Solo Mission'
                }}
            />
        );

        await act(async () => {
            await Promise.resolve();
        });

        expect(
            screen.queryByRole('button', { name: /team chat/i })
        ).not.toBeInTheDocument();

        rerender(
            <ActiveSession
                session={{
                    id: 's-team',
                    status: 'ACTIVE',
                    mode: 'TEAM',
                    missionTitle: 'Team Mission'
                }}
            />
        );

        await act(async () => {
            await Promise.resolve();
        });

        expect(
            screen.getByRole('button', { name: /team chat/i })
        ).toBeInTheDocument();
    });
});