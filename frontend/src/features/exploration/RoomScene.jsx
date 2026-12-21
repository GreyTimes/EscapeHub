import RoomBackdrop from './RoomBackdrop';
import { getRoomEnvironment } from './roomEnvironmentCatalog';
import { getAnchorPercentPosition } from './roomEnvironmentLayout';
import { resolveRoomEnvironment } from './roomTheme';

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

function RoomAnchorLayer({ environmentId, renderAnchor }) {
    const anchors = getRoomEnvironment(environmentId)?.anchors ?? [];

    return (
        <div className="room-scene__anchors" data-environment-id={environmentId}>
            {anchors.map((anchor) => {
                const position = getAnchorPercentPosition(anchor);
                const content = renderAnchor(anchor);

                if (content === null || content === undefined || content === false) {
                    return null;
                }

                return (
                    <div
                        key={anchor.id}
                        className="room-scene__anchor"
                        data-anchor-id={anchor.id}
                        style={{ left: `${position.left}%`, top: `${position.top}%` }}
                    >
                        {content}
                    </div>
                );
            })}
        </div>
    );
}

function RoomScene({
                       room,
                       presentation = null,
                       onExit,
                       exitDisabled = false,
                       renderAnchor,
                       children
                   }) {
    const environmentId = resolveRoomEnvironment(room, presentation);
    const progressStatus = room?.progressStatus ?? 'NOT_VISITED';

    return (
        <section
            className={`room-scene room-scene--${environmentId}`}
            data-testid="room-scene"
            aria-labelledby="room-scene-title"
        >
            <div className="room-scene__stage">
                <RoomBackdrop environmentId={environmentId} />

                {renderAnchor && (
                    <RoomAnchorLayer
                        environmentId={environmentId}
                        renderAnchor={renderAnchor}
                    />
                )}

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
