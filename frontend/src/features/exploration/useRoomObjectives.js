import { useEffect, useMemo, useRef, useState } from 'react';

import { apiRequest } from '../../services/api';

export const ROOM_SECTIONS = {
    EVIDENCE: 'evidence',
    PUZZLES: 'puzzles',
    EXTERNAL: 'external',
    ITEMS: 'items'
};

const EMPTY_ROOM_DATA = {
    roomId: null,
    availableEvidence: [],
    journal: [],
    items: []
};

function asList(result, fallback) {
    if (result.status === 'fulfilled' && Array.isArray(result.value)) {
        return result.value;
    }

    return fallback;
}

export function buildRoomObjectives({
    roomId,
    puzzles = [],
    availableEvidence = [],
    journal = [],
    items = []
}) {
    const objectives = [];

    for (const puzzle of puzzles) {
        const external = puzzle.type === 'EXTERNAL_DATA';

        objectives.push({
            id: `puzzle-${puzzle.id}`,
            kind: external ? 'external' : 'puzzle',
            section: external ? ROOM_SECTIONS.EXTERNAL : ROOM_SECTIONS.PUZZLES,
            label: puzzle.finalPuzzle
                ? 'Solve the final puzzle'
                : external
                    ? 'Research and solve'
                    : 'Solve the puzzle',
            detail: puzzle.question ?? '',
            done: Boolean(puzzle.solved),
            required: true
        });
    }

    const discoveredHere = journal.filter(
        (entry) => entry.nodeId === roomId
    );

    for (const entry of discoveredHere) {
        objectives.push({
            id: `evidence-${entry.evidenceId}`,
            kind: 'evidence',
            section: ROOM_SECTIONS.EVIDENCE,
            label: 'Examine',
            detail: entry.title ?? '',
            done: true,
            required: true
        });
    }

    for (const evidence of availableEvidence) {
        objectives.push({
            id: `evidence-${evidence.id}`,
            kind: 'evidence',
            section: ROOM_SECTIONS.EVIDENCE,
            label: 'Examine',
            detail: evidence.title ?? '',
            done: false,
            required: true
        });
    }

    for (const item of items) {
        objectives.push({
            id: `item-${item.id}`,
            kind: 'item',
            section: ROOM_SECTIONS.ITEMS,
            label: 'Collect',
            detail: item.title ?? '',
            done: Boolean(item.collected),
            required: false
        });
    }

    return objectives;
}

export function summarizeObjectives(objectives) {
    const required = objectives.filter((objective) => objective.required);
    const optional = objectives.filter((objective) => !objective.required);

    const done = required.filter((objective) => objective.done).length;

    return {
        total: required.length,
        done,
        remaining: required.length - done,
        complete: required.length > 0 && done === required.length,
        optionalTotal: optional.length,
        optionalDone: optional.filter((objective) => objective.done).length
    };
}

export function countOpenObjectivesBySection(objectives) {
    const counts = {};

    for (const objective of objectives) {
        if (objective.done) {
            continue;
        }

        counts[objective.section] = (counts[objective.section] ?? 0) + 1;
    }

    return counts;
}

function useRoomObjectives({
    sessionId,
    roomId,
    puzzles = [],
    puzzlesReady = false,
    refreshKey = 0,
    enabled = true
}) {
    const [roomData, setRoomData] = useState(EMPTY_ROOM_DATA);
    const [loading, setLoading] = useState(false);

    const requestVersionRef = useRef(0);

    useEffect(() => {
        const requestVersion = ++requestVersionRef.current;

        if (!enabled || !sessionId || !roomId) {
            setRoomData(EMPTY_ROOM_DATA);
            setLoading(false);
            return undefined;
        }

        let cancelled = false;

        setLoading(true);

        const options = { silentError: true };

        Promise.allSettled([
            apiRequest(`/sessions/${sessionId}/nodes/${roomId}/evidence`, options),
            apiRequest(`/sessions/${sessionId}/evidence`, options),
            apiRequest(`/sessions/${sessionId}/nodes/${roomId}/inventory-items`, options)
        ]).then(([evidenceResult, journalResult, itemsResult]) => {
            if (cancelled || requestVersion !== requestVersionRef.current) {
                return;
            }

            setRoomData((previous) => {
                const sameRoom = previous.roomId === roomId;

                return {
                    roomId,
                    availableEvidence: asList(
                        evidenceResult,
                        sameRoom ? previous.availableEvidence : []
                    ),
                    journal: asList(
                        journalResult,
                        sameRoom ? previous.journal : []
                    ),
                    items: asList(
                        itemsResult,
                        sameRoom ? previous.items : []
                    )
                };
            });

            setLoading(false);
        });

        return () => {
            cancelled = true;
        };
    }, [sessionId, roomId, refreshKey, enabled]);

    const ready = Boolean(roomId) && roomData.roomId === roomId && puzzlesReady;

    const objectives = useMemo(() => {
        if (!ready) {
            return [];
        }

        return buildRoomObjectives({
            roomId,
            puzzles,
            availableEvidence: roomData.availableEvidence,
            journal: roomData.journal,
            items: roomData.items
        });
    }, [ready, roomId, puzzles, roomData]);

    const summary = useMemo(
        () => summarizeObjectives(objectives),
        [objectives]
    );

    return {
        objectives,
        summary,
        openBySection: countOpenObjectivesBySection(objectives),
        ready,
        loading
    };
}

export default useRoomObjectives;
