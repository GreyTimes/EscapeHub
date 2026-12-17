import RoomPuzzles from '../puzzle/RoomPuzzles';
import AvailableEvidence from '../evidence/AvailableEvidence';
import AvailableRoomItems from '../inventory/AvailableRoomItems';
import RoomObjectives from './RoomObjectives';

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
                         puzzleState,
                         syncVersion = 0,
                         playersHere = [],
                         inventoryFull = false,
                         onInventoryChanged,
                         roomObjectives = null,
                         onFocusSection,
                         onEnterRoom,
                         hideHeader = false
                     }) {
    if (!room) {
        return (
            <div className="room-details room-details--empty">
                <div className="game-empty-state">
                    Select a room on the map to view its details.
                </div>
            </div>
        );
    }

    const isUnlocked = room.unlocked !== false;

    const progressStatus = room.progressStatus ?? 'NOT_VISITED';

    return (
        <section className="room-details">
            <div className="room-details__scroll">
                {!hideHeader && (
                    <header className="room-details__header">
                        <span className="panel-heading__eyebrow">
                            {isCurrent ? 'CURRENT LOCATION' : 'ROOM DETAILS'}
                        </span>

                        <h2>{room.title}</h2>

                        <div className="room-details__statuses">
                            <span
                                className={`room-status room-status--${progressStatus.toLowerCase()}`}
                            >
                                {formatProgressStatus(progressStatus)}
                            </span>

                            <span
                                className={`room-status ${
                                    isUnlocked
                                        ? 'room-status--unlocked'
                                        : 'room-status--locked'
                                }`}
                            >
                                {isUnlocked ? 'Unlocked' : 'Locked'}
                            </span>
                        </div>
                    </header>
                )}

                {isCurrent && onEnterRoom && (
                    <button
                        className="button button--primary room-details__enter"
                        type="button"
                        onClick={onEnterRoom}
                    >
                        Enter {room.title}
                    </button>
                )}

                <p className="room-details__description">
                    {room.description ||
                        'No description available for this room.'}
                </p>

                {playersHere.length > 0 && (
                    <div className="room-details__players">
                        <strong>Players here</strong>

                        <div>
                            {playersHere.map((player) => (
                                <span
                                    key={player.userId}
                                    className="room-player"
                                >
                                    {player.currentPlayer
                                        ? 'You'
                                        : player.displayName}
                                </span>
                            ))}
                        </div>
                    </div>
                )}

                {!isCurrent && (
                    <div className="room-details__move">
                        {!isUnlocked ? (
                            <p className="room-details__locked-message">
                                <strong>This room is locked.</strong>
                                <span>
                                    Complete the required unlock conditions
                                    before entering.
                                </span>
                            </p>
                        ) : isConnected ? (
                            <button
                                className="button button--primary"
                                type="button"
                                onClick={() => onMove(room.id)}
                                disabled={moving}
                            >
                                {moving
                                    ? 'Moving...'
                                    : `Move to ${room.title}`}
                            </button>
                        ) : (
                            <p className="room-details__hint">
                                This room is not directly connected to your
                                current location.
                            </p>
                        )}
                    </div>
                )}

                {isCurrent && (
                    <>
                        {roomObjectives && (
                            <div className="room-details__section">
                                <RoomObjectives
                                    objectives={roomObjectives.objectives}
                                    summary={roomObjectives.summary}
                                    ready={roomObjectives.ready}
                                    onFocusSection={onFocusSection}
                                />
                            </div>
                        )}

                        <div
                            className="room-details__section"
                            id="room-section-evidence"
                        >
                            <AvailableEvidence
                                sessionId={sessionId}
                                roomId={room.id}
                                syncVersion={syncVersion}
                                onProgressChanged={onProgressChanged}
                            />
                        </div>

                        <div
                            className="room-details__section"
                            id="room-section-puzzles"
                        >
                            <RoomPuzzles
                                sessionId={sessionId}
                                puzzleState={puzzleState}
                                syncVersion={syncVersion}
                                onProgressChanged={onProgressChanged}
                            />
                        </div>

                        <div
                            className="room-details__section"
                            id="room-section-items"
                        >
                            <AvailableRoomItems
                                sessionId={sessionId}
                                roomId={room.id}
                                inventoryFull={inventoryFull}
                                syncVersion={syncVersion}
                                onInventoryChanged={onInventoryChanged}
                            />
                        </div>
                    </>
                )}

                {availableMoves.length > 0 && isCurrent && (
                    <div className="room-details__section">
                        <h3>Connected Rooms</h3>

                        <div className="room-details__moves">
                            {availableMoves.map((targetRoom) => {
                                const targetUnlocked =
                                    targetRoom.unlocked !== false;

                                return (
                                    <div
                                        className="room-move"
                                        key={targetRoom.id}
                                    >
                                        <span>{targetRoom.title}</span>

                                        {targetUnlocked ? (
                                            <button
                                                className="button button--secondary"
                                                type="button"
                                                onClick={() =>
                                                    onMove(targetRoom.id)
                                                }
                                                disabled={moving}
                                            >
                                                {moving ? 'Moving...' : 'Enter'}
                                            </button>
                                        ) : (
                                            <span className="room-status room-status--locked">
                                                Locked
                                            </span>
                                        )}
                                    </div>
                                );
                            })}
                        </div>
                    </div>
                )}
            </div>
        </section>
    );
}

export default RoomDetails;