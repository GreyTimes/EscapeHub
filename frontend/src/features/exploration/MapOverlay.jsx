import { useEffect, useRef } from 'react';

function MapOverlay({ open, onClose, children }) {
    const overlayRef = useRef(null);
    const closeButtonRef = useRef(null);
    const previousFocusRef = useRef(null);

    useEffect(() => {
        if (!open) {
            return undefined;
        }

        previousFocusRef.current = document.activeElement;

        closeButtonRef.current?.focus();

        const previousOverflow = document.body.style.overflow;
        document.body.style.overflow = 'hidden';

        function handleKeyDown(event) {
            if (event.key === 'Escape') {
                event.preventDefault();
                onClose();
                return;
            }

            if (event.key !== 'Tab') {
                return;
            }

            const focusable = overlayRef.current?.querySelectorAll(
                'button:not(:disabled), a[href], input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex="-1"])'
            );

            if (!focusable?.length) {
                event.preventDefault();
                return;
            }

            const first = focusable[0];
            const last = focusable[focusable.length - 1];

            if (
                event.shiftKey &&
                (
                    document.activeElement === first ||
                    !overlayRef.current.contains(document.activeElement)
                )
            ) {
                event.preventDefault();
                last.focus();
            } else if (
                !event.shiftKey &&
                (
                    document.activeElement === last ||
                    !overlayRef.current.contains(document.activeElement)
                )
            ) {
                event.preventDefault();
                first.focus();
            }
        }

        document.addEventListener('keydown', handleKeyDown);

        return () => {
            document.removeEventListener('keydown', handleKeyDown);

            document.body.style.overflow = previousOverflow;

            previousFocusRef.current?.focus();
        };
    }, [open, onClose]);

    if (!open) {
        return null;
    }

    return (
        <div
            className="map-overlay"
            ref={overlayRef}
        >
            <div
                className="map-overlay__backdrop"
                onClick={onClose}
                aria-hidden="true"
            />

            <section
                className="map-overlay__content"
                role="dialog"
                aria-modal="true"
                aria-label="Investigation Map"
                id="investigation-map-overlay"
            >
                <button
                    ref={closeButtonRef}
                    className="map-overlay__close"
                    type="button"
                    onClick={onClose}
                    aria-label="Close map"
                >
                    ×
                </button>

                {children}
            </section>
        </div>
    );
}

export default MapOverlay;