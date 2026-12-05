import { useEffect, useState } from 'react';

import { subscribeToApiErrors } from '../services/apiErrorHandler';

export default function GlobalErrorBanner() {
    const [activeError, setActiveError] = useState(null);

    useEffect(() => {
        return subscribeToApiErrors((apiError) => {
            setActiveError(apiError);
        });
    }, []);

    if (!activeError) {
        return null;
    }

    return (
        <div
            className="global-error-banner"
            role="alert"
            aria-live="assertive"
            style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: '1rem',
                padding: '0.75rem 1rem',
                margin: '0.75rem auto',
                maxWidth: '960px',
                borderRadius: '6px',
                backgroundColor: '#fee2e2',
                color: '#991b1b',
                border: '1px solid #fca5a5'
            }}
        >
            <span>{activeError.message}</span>

            <button
                type="button"
                onClick={() => setActiveError(null)}
                aria-label="Dismiss error"
                style={{
                    background: 'transparent',
                    border: '1px solid currentColor',
                    borderRadius: '4px',
                    color: 'inherit',
                    cursor: 'pointer',
                    padding: '0.25rem 0.5rem'
                }}
            >
                Dismiss
            </button>
        </div>
    );
}