function initialsOf(name) {
    const parts = (name ?? '?')
        .trim()
        .split(/\s+/)
        .filter(Boolean);

    const letters = parts
        .slice(0, 2)
        .map((part) => part[0])
        .join('');

    return (letters || '?').toUpperCase();
}

function MapPlayerMarker({ player }) {
    const isMe = player.currentPlayer;

    const label = isMe
        ? `${player.displayName} (you)`
        : player.displayName;

    return (
        <span
            className={`map-player-marker ${
                isMe
                    ? 'map-player-marker--self'
                    : 'map-player-marker--other'
            }`}
            title={label}
        >
            <span className="map-player-marker__initials">
                {initialsOf(player.displayName)}
            </span>

            {isMe ? 'You' : player.displayName}
        </span>
    );
}

export default MapPlayerMarker;