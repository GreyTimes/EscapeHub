
const VALID_VARIANTS = new Set([
    'loading',
    'empty',
    'error',
    'unavailable'
]);

function GameState({
                       variant = 'empty',
                       title,
                       message,
                       actionLabel,
                       onAction,
                       className = '',
                       compact = false
                   }) {
    const state = VALID_VARIANTS.has(variant)
        ? variant
        : 'empty';

    const classes = [
        'game-state',
        `game-state--${state}`,
        compact ? 'game-state--compact' : '',
        className
    ].filter(Boolean).join(' ');

    return (
        <div
            className={classes}
            role={state === 'error' ? 'alert' : 'status'}
        >
            {state === 'loading' && (
                <span
                    className="game-state__spinner"
                    aria-hidden="true"
                />
            )}

            {title && (
                <h3 className="game-state__title">
                    {title}
                </h3>
            )}

            {message && (
                <p className="game-state__message">
                    {message}
                </p>
            )}

            {actionLabel && onAction && (
                <button
                    className="button button--primary"
                    type="button"
                    onClick={onAction}
                >
                    {actionLabel}
                </button>
            )}
        </div>
    );
}

export default GameState;
