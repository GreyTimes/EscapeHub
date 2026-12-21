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

function RoomScene({ room, children }) {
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

                <div className="room-scene__exit" aria-hidden="true">
                    <div
                        className="room-scene__door"
                        data-testid="room-scene-door"
                    >
                        <span className="room-scene__door-panel" />
                        <span className="room-scene__door-panel room-scene__door-panel--low" />
                        <span className="room-scene__door-knob" />
                    </div>
                </div>
            </div>

            <div className="room-scene__panel">
                {children}
            </div>
        </section>
    );
}

export default RoomScene;
