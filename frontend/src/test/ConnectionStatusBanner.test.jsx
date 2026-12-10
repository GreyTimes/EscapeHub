import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';

import ConnectionStatusBanner, {
    RECONNECTED_NOTICE_MS
} from '../components/ConnectionStatusBanner';
import {
    reportBrowserOffline,
    reportConnectionFailure,
    reportConnectionSuccess,
    resetConnectionState
} from '../services/connectionMonitor';

describe('ConnectionStatusBanner', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        vi.useRealTimers();
        resetConnectionState();
    });

    it('shows nothing while the connection is healthy', () => {
        const { container } = render(<ConnectionStatusBanner onRetry={vi.fn()} />);

        expect(container).toBeEmptyDOMElement();
    });

    it('tells the player when the connection drops and that progress is safe', () => {
        render(<ConnectionStatusBanner onRetry={vi.fn()} />);

        act(() => {
            reportConnectionFailure();
        });

        const status = screen.getByRole('status');

        expect(status).toHaveTextContent('Connection lost. Reconnecting...');
        expect(status).toHaveTextContent('Your progress is saved on the server.');
        expect(screen.queryByRole('button', { name: /retry now/i })).toBeNull();
    });

    it('shows the offline state with the attempt count and a retry button', async () => {
        const onRetry = vi.fn().mockResolvedValue(undefined);

        render(<ConnectionStatusBanner onRetry={onRetry} />);

        act(() => {
            reportConnectionFailure();
            reportConnectionFailure();
            reportConnectionFailure();
        });

        const alert = screen.getByRole('alert');

        expect(alert).toHaveTextContent('You are offline.');
        expect(alert).toHaveTextContent('attempt 3');
        expect(alert).toHaveTextContent('Answers are not sent until the connection returns.');

        await act(async () => {
            fireEvent.click(screen.getByRole('button', { name: /retry now/i }));
        });

        expect(onRetry).toHaveBeenCalledTimes(1);
    });

    it('shows the offline state when the browser goes offline', () => {
        render(<ConnectionStatusBanner onRetry={vi.fn()} />);

        act(() => {
            reportBrowserOffline();
        });

        expect(screen.getByRole('alert')).toHaveTextContent(
            'Waiting for the network to come back.'
        );
    });

    it('confirms the reconnection for a short time', () => {
        render(<ConnectionStatusBanner onRetry={vi.fn()} />);

        act(() => {
            reportConnectionFailure();
        });

        act(() => {
            reportConnectionSuccess();
        });

        const notice = screen.getByRole('status');

        expect(notice).toHaveTextContent('Reconnected.');
        expect(notice).toHaveTextContent('Your game has been restored from the server.');

        act(() => {
            vi.advanceTimersByTime(RECONNECTED_NOTICE_MS);
        });

        expect(screen.queryByRole('status')).toBeNull();
    });

    it('replaces the reconnected notice when the connection drops again', () => {
        render(<ConnectionStatusBanner onRetry={vi.fn()} />);

        act(() => {
            reportConnectionFailure();
        });
        act(() => {
            reportConnectionSuccess();
        });
        act(() => {
            reportConnectionFailure();
        });

        expect(screen.getByRole('status')).toHaveTextContent('Connection lost. Reconnecting...');
    });
});
