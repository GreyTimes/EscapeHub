import ObjectiveIcon from '../../components/ObjectiveIcon';
import { ROOM_SECTIONS } from './useRoomObjectives';

const MARKERS = [
    { section: ROOM_SECTIONS.EVIDENCE, kind: 'evidence', noun: 'clue', plural: 'clues' },
    { section: ROOM_SECTIONS.PUZZLES, kind: 'puzzle', noun: 'puzzle', plural: 'puzzles' },
    { section: ROOM_SECTIONS.EXTERNAL, kind: 'external', noun: 'research puzzle', plural: 'research puzzles' },
    { section: ROOM_SECTIONS.ITEMS, kind: 'item', noun: 'item', plural: 'items' }
];

function RoomObjectMarkers({
    roomTitle,
    openBySection = {},
    complete = false,
    left,
    top,
    onOpen
}) {
    const visible = MARKERS.filter(
        (marker) => (openBySection[marker.section] ?? 0) > 0
    );

    if (visible.length === 0 && !complete) {
        return null;
    }

    return (
        <div
            className="room-object-markers"
            style={{ left, top }}
            role="group"
            aria-label={`Things to investigate in ${roomTitle}`}
        >
            {visible.length === 0 ? (
                <span className="room-object-marker room-object-marker--clear">
                    <ObjectiveIcon kind="done" size={12} />
                    Room clear
                </span>
            ) : (
                visible.map((marker) => {
                    const count = openBySection[marker.section];
                    const noun = count === 1 ? marker.noun : marker.plural;

                    return (
                        <button
                            key={marker.section}
                            type="button"
                            className={`room-object-marker room-object-marker--${marker.kind}`}
                            onClick={() => onOpen?.(marker.section)}
                            title={`${count} ${noun} in ${roomTitle}`}
                            aria-label={`Open ${count} ${noun} in ${roomTitle}`}
                        >
                            <ObjectiveIcon kind={marker.kind} size={12} />
                            {count > 1 && <span>{count}</span>}
                        </button>
                    );
                })
            )}
        </div>
    );
}

export default RoomObjectMarkers;
