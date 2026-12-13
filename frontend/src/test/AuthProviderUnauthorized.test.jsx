import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';

import { AuthProvider } from '../auth/AuthProvider';
import ProtectedRoute from '../auth/ProtectedRoute';
import PublicOnlyRoute from '../auth/PublicOnlyRoute';
import {
    createHttpApiError,
    handleGlobalApiError,
    resetGlobalApiErrorHandlers
} from '../services/apiErrorHandler';
import { getCurrentUser } from '../features/auth/authApi';
import { initializeCsrfProtection } from '../services/api';

vi.mock('../features/auth/authApi', () => ({
    getCurrentUser: vi.fn(),
    loginUser: vi.fn(),
    logoutUser: vi.fn(),
    registerUser: vi.fn()
}));

vi.mock('../services/api', () => ({
    initializeCsrfProtection: vi.fn()
}));

const PLAYER_TWO = {
    id: '00000000-0000-4000-8000-000000000002',
    username: 'player2',
    email: 'player2@example.com',
    displayName: 'Player Two',
    role: 'PLAYER'
};

function renderApp() {
    return render(
        <MemoryRouter initialEntries={['/']}>
            <AuthProvider>
                <Routes>
                    <Route element={<PublicOnlyRoute />}>
                        <Route path="/login" element={<div>Login Page</div>} />
                    </Route>
                    <Route element={<ProtectedRoute />}>
                        <Route path="/" element={<div>Active Mission Screen</div>} />
                    </Route>
                </Routes>
            </AuthProvider>
        </MemoryRouter>
    );
}

describe('AuthProvider 401 handling and session preservation', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        resetGlobalApiErrorHandlers();
        initializeCsrfProtection.mockResolvedValue('csrf-token');
    });

    afterEach(() => {
        resetGlobalApiErrorHandlers();
    });

    it('keeps the player authenticated on a 401 response if /auth/me still returns 200', async () => {
        getCurrentUser
            .mockResolvedValueOnce(PLAYER_TWO)
            .mockResolvedValueOnce(PLAYER_TWO);

        renderApp();

        expect(await screen.findByText('Active Mission Screen')).toBeInTheDocument();

        await act(async () => {
            handleGlobalApiError(
                createHttpApiError(401, { message: 'Authentication is required.' })
            );
        });

        await waitFor(() => {
            expect(getCurrentUser).toHaveBeenCalledTimes(2);
        });

        expect(screen.getByText('Active Mission Screen')).toBeInTheDocument();
        expect(screen.queryByText('Login Page')).not.toBeInTheDocument();
    });

    it('redirects to login when /auth/me confirms the authentication session expired', async () => {
        getCurrentUser
            .mockResolvedValueOnce(PLAYER_TWO)
            .mockRejectedValueOnce(
                createHttpApiError(401, { message: 'Authentication is required.' })
            );

        renderApp();

        expect(await screen.findByText('Active Mission Screen')).toBeInTheDocument();

        await act(async () => {
            handleGlobalApiError(
                createHttpApiError(401, { message: 'Authentication is required.' })
            );
        });

        expect(await screen.findByText('Login Page')).toBeInTheDocument();
        expect(screen.queryByText('Active Mission Screen')).not.toBeInTheDocument();
    });

    it('does not log out the player when a search request fails with 503', async () => {
        getCurrentUser.mockResolvedValueOnce(PLAYER_TWO);

        renderApp();

        expect(await screen.findByText('Active Mission Screen')).toBeInTheDocument();

        await act(async () => {
            handleGlobalApiError(
                createHttpApiError(503, {
                    message: 'External data search is currently unavailable.'
                })
            );
        });

        expect(getCurrentUser).toHaveBeenCalledTimes(1);
        expect(screen.getByText('Active Mission Screen')).toBeInTheDocument();
        expect(screen.queryByText('Login Page')).not.toBeInTheDocument();
    });
});