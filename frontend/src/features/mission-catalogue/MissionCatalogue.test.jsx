import {
    beforeEach,
    describe,
    expect,
    it,
    vi
} from 'vitest';

import {
    fireEvent,
    render,
    screen,
    waitFor
} from '@testing-library/react';

import MissionCatalogue from './MissionCatalogue';
import { getAvailableMissions } from '../../services/missionApi';

vi.mock('../../services/missionApi', () => ({
    getAvailableMissions: vi.fn()
}));

describe('MissionCatalogue', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    it('renders the loading state', () => {
        getAvailableMissions.mockImplementation(
            () => new Promise(() => {})
        );

        render(
            <MissionCatalogue onSelectMission={vi.fn()} />
        );

        expect(
            screen.getByText('Loading investigations')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Retrieving available missions...')
        ).toBeInTheDocument();
    });

    it('renders available missions after successful loading', async () => {
        getAvailableMissions.mockResolvedValue([
            {
                missionId: 'mission-1',
                title: 'Blackwood Case',
                description: 'Investigate the Blackwood mystery.'
            }
        ]);

        render(
            <MissionCatalogue onSelectMission={vi.fn()} />
        );

        expect(
            await screen.findByText('Blackwood Case')
        ).toBeInTheDocument();

        expect(
            screen.getByText('1 MISSION AVAILABLE')
        ).toBeInTheDocument();

        expect(
            screen.getByRole('button', {
                name: /select mission/i
            })
        ).toBeInTheDocument();
    });

    it('shows a message when no missions are available', async () => {
        getAvailableMissions.mockResolvedValue([]);

        render(
            <MissionCatalogue onSelectMission={vi.fn()} />
        );

        expect(
            await screen.findByText('No investigations available')
        ).toBeInTheDocument();

        expect(
            screen.getByText(
                'There are currently no missions available. Check again later.'
            )
        ).toBeInTheDocument();
    });

    it('shows an error when loading missions fails', async () => {
        getAvailableMissions.mockRejectedValue(
            new Error('Unable to retrieve missions.')
        );

        render(
            <MissionCatalogue onSelectMission={vi.fn()} />
        );

        expect(
            await screen.findByText('Unable to load missions')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Unable to retrieve missions.')
        ).toBeInTheDocument();
    });

    it('allows retrying after a failed request', async () => {
        getAvailableMissions
            .mockRejectedValueOnce(
                new Error('Server unavailable.')
            )
            .mockResolvedValueOnce([
                {
                    missionId: 'mission-1',
                    title: 'Blackwood Case',
                    description: 'Investigate the mystery.'
                }
            ]);

        render(
            <MissionCatalogue onSelectMission={vi.fn()} />
        );

        expect(
            await screen.findByText('Server unavailable.')
        ).toBeInTheDocument();

        fireEvent.click(
            screen.getByRole('button', { name: 'Try Again' })
        );

        expect(
            await screen.findByText('Blackwood Case')
        ).toBeInTheDocument();

        expect(getAvailableMissions).toHaveBeenCalledTimes(2);
    });

    it('passes the selected mission to the selection callback', async () => {
        const onSelectMission = vi.fn();

        const mission = {
            missionId: 'mission-1',
            title: 'Blackwood Case',
            description: 'Investigate the mystery.'
        };

        getAvailableMissions.mockResolvedValue([mission]);

        render(
            <MissionCatalogue onSelectMission={onSelectMission} />
        );

        fireEvent.click(
            await screen.findByRole('button', {
                name: /select mission/i
            })
        );

        expect(onSelectMission).toHaveBeenCalledWith(mission);
    });

    it('uses the fallback description when a mission has no description', async () => {
        getAvailableMissions.mockResolvedValue([
            {
                missionId: 'mission-1',
                title: 'Blackwood Case',
                description: null
            }
        ]);

        render(
            <MissionCatalogue onSelectMission={vi.fn()} />
        );

        expect(
            await screen.findByText(
                'No description available for this mission.'
            )
        ).toBeInTheDocument();
    });

    it('does not update state after the component unmounts', async () => {
        let rejectRequest;

        getAvailableMissions.mockImplementation(
            () => new Promise((resolve, reject) => {
                rejectRequest = reject;
            })
        );

        const { unmount } = render(
            <MissionCatalogue onSelectMission={vi.fn()} />
        );

        unmount();

        rejectRequest?.(new Error('Late request failure.'));
    });
});
