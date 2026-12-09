import { describe, expect, it } from 'vitest';

import {
    buildRoomObjectives,
    countOpenObjectivesBySection,
    summarizeObjectives
} from './useRoomObjectives';

const roomId = 'office';

function objectivesForOffice() {
    return buildRoomObjectives({
        roomId,
        puzzles: [
            { id: 'p1', question: 'Surname on the letter?', type: 'QUESTION', solved: true },
            { id: 'p2', question: 'Who wrote the novel?', type: 'EXTERNAL_DATA', solved: false },
            { id: 'p3', question: 'Final code?', type: 'QUESTION', finalPuzzle: true, solved: false }
        ],
        availableEvidence: [
            { id: 'e2', title: 'Signed Note', nodeId: roomId }
        ],
        journal: [
            { evidenceId: 'e1', title: 'Desk Diary', nodeId: roomId },
            { evidenceId: 'e9', title: 'Catalogue Card', nodeId: 'library' }
        ],
        items: [
            { id: 'i1', title: 'Brass Key', collected: false }
        ]
    });
}

describe('buildRoomObjectives', () => {
    it('lists puzzles, evidence of this room and items', () => {
        const objectives = objectivesForOffice();

        expect(objectives.map((objective) => objective.id)).toEqual([
            'puzzle-p1',
            'puzzle-p2',
            'puzzle-p3',
            'evidence-e1',
            'evidence-e2',
            'item-i1'
        ]);
    });

    it('ignores evidence that was discovered in another room', () => {
        const objectives = objectivesForOffice();

        expect(objectives.some((objective) => objective.detail === 'Catalogue Card')).toBe(false);
    });

    it('sends external puzzles to the external section and others to their own sections', () => {
        const sections = Object.fromEntries(
            objectivesForOffice().map((objective) => [objective.id, objective.section])
        );

        expect(sections['puzzle-p1']).toBe('puzzles');
        expect(sections['puzzle-p2']).toBe('external');
        expect(sections['evidence-e2']).toBe('evidence');
        expect(sections['item-i1']).toBe('items');
    });

    it('labels the final puzzle and marks items as optional', () => {
        const objectives = objectivesForOffice();

        expect(objectives.find((objective) => objective.id === 'puzzle-p3').label)
            .toBe('Solve the final puzzle');
        expect(objectives.find((objective) => objective.id === 'item-i1').required)
            .toBe(false);
    });

    it('never exposes answers, only the question text', () => {
        const objectives = buildRoomObjectives({
            roomId,
            puzzles: [{ id: 'p1', question: 'Year?', correctAnswer: '1894', type: 'QUESTION' }]
        });

        expect(JSON.stringify(objectives)).not.toContain('1894');
    });
});

describe('summarizeObjectives', () => {
    it('counts only required objectives towards completion', () => {
        const summary = summarizeObjectives(objectivesForOffice());

        expect(summary).toMatchObject({
            total: 5,
            done: 2,
            remaining: 3,
            complete: false,
            optionalTotal: 1,
            optionalDone: 0
        });
    });

    it('is complete when every required objective is done, even if optional ones are open', () => {
        const summary = summarizeObjectives([
            { id: 'a', required: true, done: true },
            { id: 'b', required: false, done: false }
        ]);

        expect(summary.complete).toBe(true);
    });

    it('is not complete for a room without objectives', () => {
        expect(summarizeObjectives([]).complete).toBe(false);
    });
});

describe('countOpenObjectivesBySection', () => {
    it('counts open objectives per section', () => {
        expect(countOpenObjectivesBySection(objectivesForOffice())).toEqual({
            external: 1,
            puzzles: 1,
            evidence: 1,
            items: 1
        });
    });
});
