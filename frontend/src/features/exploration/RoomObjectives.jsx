import ObjectiveIcon from '../../components/ObjectiveIcon';

function RoomObjectives({
    objectives = [],
    summary,
    ready = false,
    onFocusSection
}) {
    if (!ready) {
        return (
            <section
                className="room-objectives room-objectives--loading"
                aria-label="Room objectives"
            >
                <span className="panel-heading__eyebrow">ROOM OBJECTIVES</span>
                <p className="room-objectives__hint">Searching the room...</p>
            </section>
        );
    }

    if (objectives.length === 0) {
        return (
            <section className="room-objectives" aria-label="Room objectives">
                <span className="panel-heading__eyebrow">ROOM OBJECTIVES</span>
                <p className="room-objectives__hint">
                    There is nothing left to investigate in this room.
                </p>
            </section>
        );
    }

    const total = summary?.total ?? 0;
    const done = summary?.done ?? 0;
    const percent = total === 0 ? 100 : Math.round((done / total) * 100);

    return (
        <section
            className={`room-objectives ${summary?.complete ? 'room-objectives--complete' : ''}`.trim()}
            aria-label="Room objectives"
        >
            <header className="room-objectives__header">
                <span className="panel-heading__eyebrow">ROOM OBJECTIVES</span>

                <strong className="room-objectives__count">
                    {done} / {total} complete
                </strong>
            </header>

            <div
                className="room-objectives__bar"
                role="progressbar"
                aria-valuemin={0}
                aria-valuemax={total}
                aria-valuenow={done}
                aria-label="Room progress"
            >
                <span style={{ width: `${percent}%` }} />
            </div>

            {summary?.complete && (
                <p className="room-objectives__complete">
                    <ObjectiveIcon kind="done" size={14} />
                    Room cleared. Every clue here has been found.
                </p>
            )}

            <ul className="room-objectives__list">
                {objectives.map((objective) => (
                    <li key={objective.id}>
                        <button
                            type="button"
                            className={[
                                'room-objective',
                                `room-objective--${objective.kind}`,
                                objective.done ? 'room-objective--done' : ''
                            ].join(' ').trim()}
                            onClick={() => onFocusSection?.(objective.section)}
                        >
                            <span className="room-objective__icon">
                                <ObjectiveIcon
                                    kind={objective.done ? 'done' : objective.kind}
                                    size={15}
                                />
                            </span>

                            <span className="room-objective__text">
                                <span className="room-objective__label">
                                    {objective.label}
                                    {!objective.required && (
                                        <em className="room-objective__optional">
                                            optional
                                        </em>
                                    )}
                                </span>

                                <span className="room-objective__detail">
                                    {objective.detail}
                                </span>
                            </span>
                        </button>
                    </li>
                ))}
            </ul>
        </section>
    );
}

export default RoomObjectives;
