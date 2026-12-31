import { afterEach, describe, expect, it, vi } from 'vitest';

vi.mock('../services/api', () => ({
    apiRequest: vi.fn(() => Promise.resolve([]))
}));

import { apiRequest } from '../services/api';
import { getChatMessages, sendChatMessage } from '../features/chat/chatApi';

describe('chatApi', () => {
    afterEach(() => {
        vi.clearAllMocks();
    });

    it('requests the full history without options by default', async () => {
        await getChatMessages('session-1');

        expect(apiRequest).toHaveBeenCalledWith('/sessions/session-1/chat', {});
    });

    it('passes the cursor and request options through to apiRequest', async () => {
        await getChatMessages('session-1', 'msg-7', { silentError: true });

        expect(apiRequest).toHaveBeenCalledWith(
            '/sessions/session-1/chat?afterMessageId=msg-7',
            { silentError: true }
        );
    });

    it('sends messages with a POST body', async () => {
        await sendChatMessage('session-1', 'Hello team');

        expect(apiRequest).toHaveBeenCalledWith('/sessions/session-1/chat', {
            method: 'POST',
            body: { content: 'Hello team' }
        });
    });
});
