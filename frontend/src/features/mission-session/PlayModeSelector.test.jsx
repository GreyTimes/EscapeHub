import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import PlayModeSelector from './PlayModeSelector';
import { startSession } from '../../services/sessionApi';

vi.mock('../../services/sessionApi', () => ({
    PLAY_MODES: { SOLO: 'SOLO', TEAM: 'TEAM' },
    startSession: vi.fn()
}));

describe('PlayModeSelector', () => {
    it('shows the mission and both play modes', () => {
        render(
            <PlayModeSelector
                missionId="m-1"
                missionVersionId="v-1"
                missionTitle="The Blackwood Case"
                missionDescription="Investigate the archive."
            />
        );

        expect(screen.getByRole('heading', { name: 'How do you want to play "The Blackwood Case"?' }))
            .toBeInTheDocument();
        expect(screen.getByText('Investigate the archive.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Solo' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Team' })).toBeInTheDocument();
    });

    it('starts a solo session', async () => {
        const session = { id: 's-1', status: 'ACTIVE' };
        const onSoloStarted = vi.fn();
        startSession.mockResolvedValue(session);

        render(
            <PlayModeSelector
                missionId="m-1"
                missionVersionId="v-1"
                onSoloStarted={onSoloStarted}
            />
        );

        fireEvent.click(screen.getByRole('button', { name: 'Solo' }));

        await vi.waitFor(() => expect(onSoloStarted).toHaveBeenCalledWith(session));
        expect(startSession).toHaveBeenCalledWith('m-1', 'v-1', 'SOLO');
    });

    it('shows an error when the solo session cannot start', async () => {
        startSession.mockRejectedValue(new Error('You already have an active mission.'));

        render(<PlayModeSelector missionId="m-1" missionVersionId="v-1" />);

        fireEvent.click(screen.getByRole('button', { name: 'Solo' }));

        expect(await screen.findByRole('alert'))
            .toHaveTextContent('You already have an active mission.');
    });

    it('reports the team choice', () => {
        const onTeamSelected = vi.fn();

        render(
            <PlayModeSelector
                missionId="m-1"
                missionVersionId="v-1"
                onTeamSelected={onTeamSelected}
            />
        );

        fireEvent.click(screen.getByRole('button', { name: 'Team' }));

        expect(onTeamSelected).toHaveBeenCalled();
    });
});
