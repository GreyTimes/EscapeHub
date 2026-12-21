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
