const MAP_WIDTH = 640;
const MAP_HEIGHT = 400;

function formatProgressStatus(status) {
    switch (status) {
        case 'COMPLETED':
            return 'Completed';
        case 'IN_PROGRESS':
            return 'In Progress';
        default:
            return 'Not Visited';
    }
}

function MapRoom({
                     node,
                     position,
                     isCurrent,
                     isConnected,
                     isSelected,
                     disabled,
                     onSelect
                 }) {
    const isUnlocked = node.unlocked !== false;
    const isCompleted = node.progressStatus === 'COMPLETED';

    let state = 'available';

    if (isCurrent) {
        state = 'current';
    } else if (!isUnlocked) {
        state = 'locked';
    } else if (isCompleted) {
        state = 'completed';
    } else if (isConnected) {
        state = 'reachable';
    }

    return (
        <button
            className={[
                'map-room',
                `map-room--${state}`,
                isSelected ? 'map-room--selected' : ''
            ].join(' ')}
            type="button"
            onClick={() => onSelect(node.id)}
            disabled={disabled}
            aria-pressed={isSelected}
            style={{
                left: `${(position.x / MAP_WIDTH) * 100}%`,
                top: `${(position.y / MAP_HEIGHT) * 100}%`
            }}
        >
            <strong>{node.title}</strong>

            <span className="map-room__status">
                {isCurrent
                    ? 'Current location'
                    : !isUnlocked
                        ? 'Locked'
                        : formatProgressStatus(node.progressStatus)}
            </span>
        </button>
    );
}

export default MapRoom;