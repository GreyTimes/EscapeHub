import { beforeEach, describe, expect, it, vi } from 'vitest';

import { getSessionState } from '../services/sessionApi';
import { apiRequest } from '../services/api';

vi.mock('../services/api', () => ({
    apiRequest: vi.fn()
}));

describe('session state polling request', () => {
    beforeEach(() => {
        apiRequest.mockReset();
        apiRequest.mockResolvedValue({ stateVersion: 1 });
    });

    it('polls silently so that failed checks do not flood the global error banner', async () => {
        await getSessionState('session-1', 4);

        expect(apiRequest).toHaveBeenCalledWith(
            '/sessions/session-1/state?sinceVersion=4',
            { silentError: true }
        );
    });

    it('asks for the full state when no version is known yet', async () => {
        await getSessionState('session-1');

        expect(apiRequest).toHaveBeenCalledWith(
            '/sessions/session-1/state',
            { silentError: true }
        );
    });
});
