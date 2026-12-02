import RoomPuzzles from '../puzzle/RoomPuzzles';
import AvailableEvidence from '../evidence/AvailableEvidence';
import AvailableRoomItems from '../inventory/AvailableRoomItems';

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

function RoomDetails({
    sessionId,
    room,
    isCurrent,
    isConnected,
    availableMoves,
    moving,
    onMove,
    onProgressChanged,
    playersHere = [],
    inventoryFull = false,
    onInventoryChanged
}) {
    if (!room) {
        return <p>Select a room on the map to view its details.</p>;
    }

    const isUnlocked = room.unlocked !== false;

    return (
        <div
            style={{
                marginTop: '16px',
                padding: '12px',
                border: '1px solid #d1d5db',
                borderRadius: '8px',
                maxWidth: '640px'
            }}
        >
            <h4>
                {room.title}
                {isCurrent ? ' (You are here)' : ''}
            </h4>

            <p>
                {room.description ||
                    'No description available for this room.'}
            </p>

            <p>
                <small>
                    Status: <strong>{formatProgressStatus(room.progressStatus)}</strong>
                    {' | '}
                    Access: <strong>{isUnlocked ? 'Unlocked' : 'Locked'}</strong>
                    {' | '}
                    Coordinates: ({room.mapX}, {room.mapY})
                </small>
            </p>

            <p>
                <small>
                    Players here:{' '}
                    {playersHere.length === 0
                        ? 'nobody'
                        : playersHere
                            .map((player) => (player.currentPlayer ? 'You' : player.displayName))
                            .join(', ')}
                </small>
            </p>

            {!isCurrent && (
                <div>
                    {!isUnlocked ? (
                        <p style={{ color: '#b91c1c' }}>
                            <strong>Locked:</strong> Complete the required unlock conditions before entering this room.
                        </p>
                    ) : isConnected ? (
                        <button
                            type="button"
                            onClick={() => onMove(room.id)}
                            disabled={moving}
                        >
                            {moving
                                ? 'Moving...'
                                : `Move to ${room.title}`}
                        </button>
                    ) : (
                        <p>
                            <em>
                                Not directly connected to your current room.
                            </em>
                        </p>
                    )}
                </div>
            )}

            <div style={{ marginTop: '12px' }}>
                <strong>
                    Available moves from your current room:
                </strong>

                {availableMoves.length === 0 ? (
                    <p>No connected rooms available.</p>
                ) : (
                    <ul>
                        {availableMoves.map((targetRoom) => {
                            const targetUnlocked = targetRoom.unlocked !== false;

                            return (
                                <li
                                    key={targetRoom.id}
                                    style={{ marginBottom: '4px' }}
                                >
                                    {targetRoom.title}{' '}
                                    {targetUnlocked ? (
                                        <button
                                            type="button"
                                            onClick={() => onMove(targetRoom.id)}
                                            disabled={moving}
                                        >
                                            {moving ? 'Moving...' : 'Move'}
                                        </button>
                                    ) : (
                                        <button type="button" disabled>
                                            Locked
                                        </button>
                                    )}
                                </li>
                            );
                        })}
                    </ul>
                )}
            </div>

            {isCurrent && (
                <>
                    <AvailableEvidence
                        sessionId={sessionId}
                        roomId={room.id}
                        onProgressChanged={onProgressChanged}
                    />

                    <RoomPuzzles
                        sessionId={sessionId}
                        roomId={room.id}
                        onProgressChanged={onProgressChanged}
                    />

                    <AvailableRoomItems
                        sessionId={sessionId}
                        roomId={room.id}
                        inventoryFull={inventoryFull}
                        onInventoryChanged={onInventoryChanged}
                    />
                </>
            )}
        </div>
    );
}

export default RoomDetails;