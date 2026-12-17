import RoomBackdrop from './RoomBackdrop';
import { resolveRoomTheme } from './roomTheme';

import '../../styles/roomScene.css';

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

const PLAQUE_CODE = /\b[A-Z]{1,3}-\d{2,6}\b/;

export function findPlaqueText(room) {
    const match = room?.description?.match(PLAQUE_CODE);

    return match ? match[0] : null;
}

function RoomScene({ room, onExit, exitDisabled = false, children }) {
    const theme = resolveRoomTheme(room);
    const progressStatus = room?.progressStatus ?? 'NOT_VISITED';

    return (
        <section
            className={`room-scene room-scene--${theme}`}
            data-testid="room-scene"
            aria-labelledby="room-scene-title"
        >
            <div className="room-scene__stage">
                <RoomBackdrop theme={theme} plaqueText={findPlaqueText(room)} />

                <header className="room-scene__title">
                    <span className="room-scene__eyebrow">ROOM</span>

                    <div className="room-scene__title-row">
                        <h2 id="room-scene-title">{room?.title ?? 'Unknown room'}</h2>

                        <span
                            className={`room-status room-status--${progressStatus.toLowerCase()}`}
                        >
                            {formatProgressStatus(progressStatus)}
                        </span>
                    </div>
                </header>

                <div className="room-scene__exit">
                    <span className="room-scene__exit-sign" aria-hidden="true">
                        EXIT
                    </span>

                    <button
                        type="button"
                        className="room-scene__door"
                        onClick={onExit}
                        disabled={exitDisabled}
                        aria-label="Exit to map"
                    >
                        <span className="room-scene__door-panel" aria-hidden="true" />
                        <span className="room-scene__door-panel room-scene__door-panel--low" aria-hidden="true" />
                        <span className="room-scene__door-knob" aria-hidden="true" />
                    </button>

                    <span className="room-scene__exit-label" aria-hidden="true">
                        Back to map
                    </span>
                </div>

            </div>

            <div className="room-scene__panel">
                {children}
            </div>
        </section>
    );
}

export default RoomScene;
