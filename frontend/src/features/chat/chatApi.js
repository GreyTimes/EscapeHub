import { apiRequest } from '../../services/api';

export const MAX_CHAT_MESSAGE_LENGTH = 2000;

// GET /api/v1/sessions/{sessionId}/chat?afterMessageId=...
export function getChatMessages(sessionId, afterMessageId = null, options = {}) {
    const query =
        afterMessageId !== null && afterMessageId !== undefined
            ? `?afterMessageId=${encodeURIComponent(afterMessageId)}`
            : '';

    return apiRequest(`/sessions/${sessionId}/chat${query}`, options);
}

// POST /api/v1/sessions/{sessionId}/chat
export function sendChatMessage(sessionId, content) {
    return apiRequest(`/sessions/${sessionId}/chat`, {
        method: 'POST',
        body: { content }
    });
}