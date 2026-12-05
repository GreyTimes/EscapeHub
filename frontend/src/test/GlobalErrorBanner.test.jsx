import { afterEach, describe, expect, it } from 'vitest';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';

import GlobalErrorBanner from '../components/GlobalErrorBanner';
import {
    createHttpApiError,
    handleGlobalApiError,
    resetGlobalApiErrorHandlers
} from '../services/apiErrorHandler';

describe('GlobalErrorBanner', () => {
    afterEach(() => {
        cleanup();
        resetGlobalApiErrorHandlers();
    });

    it('renders the error message when a global API error occurs and dismisses it', () => {
        render(<GlobalErrorBanner />);

        expect(screen.queryByRole('alert')).toBeNull();

        act(() => {
            handleGlobalApiError(
                createHttpApiError(500, { message: 'Internal SQL stacktrace' })
            );
        });

        const alert = screen.getByRole('alert');
        expect(alert.textContent).toContain(
            'Something went wrong on our end. Please try again later.'
        );

        fireEvent.click(screen.getByRole('button', { name: /dismiss error/i }));

        expect(screen.queryByRole('alert')).toBeNull();
    });
});