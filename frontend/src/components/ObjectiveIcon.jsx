const PATHS = {
    puzzle: (
        <>
            <path d="M9 4h3a2 2 0 1 1 4 0h3v5a2 2 0 1 1 0 4v6h-6a2 2 0 1 0-4 0H4v-6a2 2 0 1 0 0-4V4h5z" />
        </>
    ),
    external: (
        <>
            <path d="M5 4h9a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3V4z" />
            <path d="M8 20a3 3 0 0 1 0-6h9" />
        </>
    ),
    evidence: (
        <>
            <circle cx="10.5" cy="10.5" r="5.5" />
            <path d="M15 15l5 5" />
        </>
    ),
    item: (
        <>
            <circle cx="8" cy="12" r="4" />
            <path d="M12 12h9M18 12v3M21 12v2" />
        </>
    ),
    done: (
        <path d="M5 12.5l4.5 4.5L19 7.5" />
    ),
    lock: (
        <>
            <rect x="5" y="11" width="14" height="9" rx="2" />
            <path d="M8 11V8a4 4 0 0 1 8 0v3" />
        </>
    )
};

function ObjectiveIcon({ kind, size = 16, className = '' }) {
    const content = PATHS[kind] ?? PATHS.puzzle;

    return (
        <svg
            className={`objective-icon objective-icon--${kind} ${className}`.trim()}
            width={size}
            height={size}
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="2"
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
            focusable="false"
        >
            {content}
        </svg>
    );
}

export default ObjectiveIcon;
