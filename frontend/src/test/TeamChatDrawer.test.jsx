import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { AuthContext } from '../auth/AuthContext.jsx';
import TeamChat from '../features/chat/TeamChat';
import { CHAT_POLL_INTERVAL_MS } from '../features/chat/useTeamChat';
import * as chatApi from '../features/chat/chatApi';

function renderTeamChat(props = {}) {
    return render(
        <AuthContext.Provider value={{ user: { id: 'user-self-1234' } }}>
            <TeamChat sessionId="session-1" enabled {...props} />
        </AuthContext.Provider>
    );
}

async function flush() {
    await act(async () => {
        await Promise.resolve();
    });
}

describe('TeamChat drawer', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        cleanup();
        vi.restoreAllMocks();
        vi.useRealTimers();
    });

    it('opens and closes the drawer from the toggle and the close button', async () => {
        vi.spyOn(chatApi, 'getChatMessages').mockResolvedValue([]);

        const { container } = renderTeamChat();
        await flush();

        const toggle = screen.getByRole('button', { name: /team chat/i });

        expect(toggle).toHaveAttribute('aria-expanded', 'false');
        expect(container.querySelector('.team-chat__drawer')).toBeNull();

        fireEvent.click(toggle);

        expect(toggle).toHaveAttribute('aria-expanded', 'true');
        expect(container.querySelector('.team-chat__drawer')).not.toBeNull();

        fireEvent.click(screen.getByRole('button', { name: /close team chat/i }));

        expect(toggle).toHaveAttribute('aria-expanded', 'false');
        expect(container.querySelector('.team-chat__drawer')).toBeNull();
    });

    it('keeps the drawer usable when a background poll fails', async () => {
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
            .mockRejectedValueOnce(new Error('Network down'))
            .mockResolvedValue([]);

        renderTeamChat({ defaultOpen: true });
        await flush();

        expect(screen.getByText('First message')).toBeInTheDocument();

        await act(async () => {
            await vi.advanceTimersByTimeAsync(CHAT_POLL_INTERVAL_MS);
        });

        expect(getMessagesSpy).toHaveBeenNthCalledWith(
            2,
            'session-1',
            'msg-1',
            { silentError: true }
        );
        expect(screen.getByText('First message')).toBeInTheDocument();
        expect(screen.getByRole('textbox')).toBeInTheDocument();
    });
});
