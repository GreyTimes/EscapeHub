import React from 'react';
import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import { RoomPuzzles } from '../RoomPuzzles';
import { InvestigationProgressionPanel } from '../InvestigationMap';
import { useResolvedMission } from '../../hooks/useResolvedMission';

function TestMissionHarness({ sessionId }) {
    const { missionConfig, loading, error } = useResolvedMission(sessionId, '00000000-0000-4000-8000-000000000001');

    if (loading) return <div>Φόρτωση...</div>;
    if (error) return <div role="alert">{error}</div>;

    return (
        <div>
            <RoomPuzzles missionConfig={missionConfig} currentNodeId="archive" />
            <InvestigationProgressionPanel missionConfig={missionConfig} />
        </div>
    );
}

describe('Game Mode-Aware Mission Resolution (Frontend)', () => {
    beforeEach(() => {
        vi.restoreAllMocks();
    });

    it('εμφανίζει κανονικά τα puzzles στο TEAM mode', () => {
        const config = {
            gameMode: 'TEAM',
            puzzles: [
                { id: 'p1', nodeId: 'archive', title: 'Κώδικας Αρχείου', available: true },
                { id: 'p2', nodeId: 'archive', title: 'Μη διαθέσιμος γρίφος', available: false },
            ],
        };

        render(<RoomPuzzles missionConfig={config} currentNodeId="archive" />);

        expect(screen.getByText('Κώδικας Αρχείου')).toBeTruthy();
        expect(screen.queryByText('Μη διαθέσιμος γρίφος')).toBeNull();
    });

    it('εμφανίζει solo alternatives και κρύβει μη διαθέσιμα προαιρετικά collaborative puzzles στο SOLO mode', () => {
        const config = {
            gameMode: 'SOLO',
            puzzles: [
                {
                    id: 'p1',
                    nodeId: 'archive',
                    title: 'Βασικός Γρίφος',
                    available: true,
                    soloAlternatives: [
                        { id: 'alt-1', title: 'Solo Εναλλακτική Κλειδαριά', available: true },
                    ],
                },
                {
                    id: 'collab-opt',
                    nodeId: 'archive',
                    title: 'Διπλός Μοχλός Ομάδας',
                    type: 'COLLABORATIVE',
                    optional: true,
                    available: false,
                },
            ],
        };

        render(<RoomPuzzles missionConfig={config} currentNodeId="archive" />);

        expect(screen.getByText('Βασικός Γρίφος')).toBeTruthy();
        expect(screen.getByText('Solo Εναλλακτική Κλειδαριά')).toBeTruthy();
        expect(screen.queryByText('Διπλός Μοχλός Ομάδας')).toBeNull();
    });

    it('δεν εμφανίζει μη προσβάσιμα objectives ως εκκρεμείς υποχρεωτικούς στόχους και δείχνει progression', () => {
        const config = {
            gameMode: 'SOLO',
            progression: { completedCount: 1, totalCount: 2, status: 'IN_PROGRESS' },
            objectives: [
                { id: 'obj-1', title: 'Εύρεση Κάρτας', required: true, completed: false, available: true },
                { id: 'obj-2', title: 'Κρυφός Στόχος', required: true, completed: false, available: false },
            ],
        };

        render(<InvestigationProgressionPanel missionConfig={config} />);

        expect(screen.getByText(/Πρόοδος: 1 \/ 2/)).toBeTruthy();
        expect(screen.getByText(/Εύρεση Κάρτας/)).toBeTruthy();
        expect(screen.queryByText(/Κρυφός Στόχος/)).toBeNull();
    });

    it('εμφανίζει σφάλμα όταν το backend επιστρέψει invalid mission configuration ή απόρριψη', async () => {
        vi.spyOn(global, 'fetch').mockResolvedValueOnce({
            ok: false,
            status: 422,
            json: async () => ({ message: 'Invalid resolved mission configuration' }),
        });

        render(<TestMissionHarness sessionId="session-123" />);

        await waitFor(() => {
            expect(screen.getByRole('alert').textContent).toContain(
                'Invalid resolved mission configuration'
            );
        });
    });
});