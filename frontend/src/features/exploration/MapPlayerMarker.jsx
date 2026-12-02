function initialsOf(name) {
    const parts = (name ?? '?').trim().split(/\s+/).filter(Boolean);
    const letters = parts.slice(0, 2).map((part) => part[0]).join('');
    return (letters || '?').toUpperCase();
}

function MapPlayerMarker({ player }) {
    const isMe = player.currentPlayer;
    const label = isMe ? `${player.displayName} (you)` : player.displayName;

    return (
        <span
            title={label}
            style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '4px',
                padding: '2px 6px 2px 2px',
                borderRadius: '999px',
                backgroundColor: isMe ? '#1d4ed8' : '#f59e0b',
                color: isMe ? '#ffffff' : '#111827',
                fontSize: '11px',
                fontWeight: isMe ? 700 : 500,
                whiteSpace: 'nowrap',
                border: isMe ? '2px solid #1e3a8a' : '1px solid #b45309'
            }}
        >
            <span
                aria-hidden="true"
                style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    width: '18px',
                    height: '18px',
                    borderRadius: '50%',
                    backgroundColor: isMe ? '#ffffff' : '#111827',
                    color: isMe ? '#1d4ed8' : '#ffffff',
                    fontSize: '9px',
                    fontWeight: 700
                }}
            >
                {initialsOf(player.displayName)}
            </span>
            {isMe ? 'You' : player.displayName}
        </span>
    );
}

export default MapPlayerMarker;
