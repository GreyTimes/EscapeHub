import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';

import LobbyMembers from './LobbyMembers';

const ME = '00000000-0000-4000-8000-000000000001';
const MARIA = '00000000-0000-4000-8000-000000000002';
const UNKNOWN = '00000000-0000-4000-8000-000000000009';

describe('LobbyMembers', () => {
    it('shows member names instead of ids and marks the leader', () => {
        render(
            <LobbyMembers
                members={[
                    { id: 'm1', userId: ME },
                    { id: 'm2', userId: MARIA },
                    { id: 'm3', userId: UNKNOWN }
                ]}
                createdByUserId={ME}
                currentUserId={ME}
                memberNames={{ [MARIA]: 'Maria' }}
            />
        );

        expect(screen.getByText('You')).toBeInTheDocument();
        expect(screen.getByText('Maria')).toBeInTheDocument();
        expect(screen.getByText('Team member')).toBeInTheDocument();
        expect(screen.getByText('Leader')).toBeInTheDocument();
        expect(screen.getByText('Members (3/6)')).toBeInTheDocument();
        expect(screen.queryByText(/00000000-0000/)).not.toBeInTheDocument();
    });

    it('explains an empty lobby', () => {
        render(<LobbyMembers members={[]} />);

        expect(screen.getByText('No participants in this lobby yet.')).toBeInTheDocument();
    });
});
