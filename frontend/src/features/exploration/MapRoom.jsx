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

    let backgroundColor = '#f3f4f6';
    let borderColor = '#6b7280';

    if (isCurrent) {
        backgroundColor = '#dbeafe';
        borderColor = '#1d4ed8';
    } else if (!isUnlocked) {
        backgroundColor = '#fee2e2';
        borderColor = '#b91c1c';
    } else if (isConnected) {
        backgroundColor = '#dcfce7';
        borderColor = '#15803d';
    }

    return (
        <button
            type="button"
            onClick={() => onSelect(node.id)}
            disabled={disabled}
            style={{
                position: 'absolute',
                left: `${position.x}px`,
                top: `${position.y}px`,
                transform: 'translate(-50%, -50%)',
                minWidth: '130px',
                padding: '8px 10px',
                borderRadius: '8px',
                border: `${isSelected ? 3 : 2}px solid ${borderColor}`,
                backgroundColor,
                cursor: disabled ? 'not-allowed' : 'pointer',
                textAlign: 'center',
                boxShadow: isSelected ? '0 0 0 2px #111827' : 'none'
            }}
        >
            <div><strong>{node.title}</strong></div>
            {isCurrent && <div><small>Current location</small></div>}
            {!isCurrent && !isUnlocked && <div><small>Locked</small></div>}
            {!isCurrent && isUnlocked && isConnected && <div><small>Reachable</small></div>}
            <div><small>{formatProgressStatus(node.progressStatus)}</small></div>
        </button>
    );
}

export default MapRoom;