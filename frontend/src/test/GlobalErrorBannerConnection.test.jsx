import { afterEach, describe, expect, it } from 'vitest';
import { act, render, screen } from '@testing-library/react';

import GlobalErrorBanner from '../components/GlobalErrorBanner';
import {
    ApiError,
    createHttpApiError,
    handleGlobalApiError,
    resetGlobalApiErrorHandlers
} from '../services/apiErrorHandler';
import {
    reportConnectionFailure,
    reportConnectionSuccess,
    resetConnectionState
} from '../services/connectionMonitor';

function networkError() {
    return new ApiError(null, null, null, { category: 'NETWORK' });
}

describe('GlobalErrorBanner with connection state', () => {
    afterEach(() => {
        resetGlobalApiErrorHandlers();
        resetConnectionState();
    });

    it('hides network errors while the connection banner already explains the problem', () => {
        render(<GlobalErrorBanner />);

        act(() => {
            reportConnectionFailure();
            handleGlobalApiError(networkError());
        });

        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('clears a network error once the connection is restored', () => {
        render(<GlobalErrorBanner />);

        act(() => {
            handleGlobalApiError(networkError());
        });

        expect(screen.getByRole('alert')).toHaveTextContent('Unable to reach the server.');

        act(() => {
            reportConnectionFailure();
        });
        act(() => {
            reportConnectionSuccess();
        });

        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('keeps showing other errors during a connection problem', () => {
        render(<GlobalErrorBanner />);

        act(() => {
            reportConnectionFailure();
            handleGlobalApiError(createHttpApiError(403, { message: 'Not allowed here.' }));
        });

        expect(screen.getByRole('alert')).toHaveTextContent('Not allowed here.');

        act(() => {
            reportConnectionSuccess();
        });

        expect(screen.getByRole('alert')).toHaveTextContent('Not allowed here.');
    });
});
