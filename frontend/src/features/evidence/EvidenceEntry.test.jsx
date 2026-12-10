import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';

import EvidenceEntry from './EvidenceEntry';

const entry = {
    discoveryId: 'd-1',
    evidenceId: 'e-1',
    title: 'Catalogue Card',
    description: 'A card records that the Blackwood collection was catalogued in 1894.',
    discoveredByUserId: '00000000-0000-4000-8000-000000000002',
    discoveredAt: '2026-12-09T19:42:10Z'
};

describe('EvidenceEntry', () => {
    it('shows who found the evidence by name', () => {
        render(<EvidenceEntry entry={entry} discoveredByName="Maria" />);

        expect(screen.getByText('Found by Maria')).toBeInTheDocument();
    });

    it('never shows the raw user id', () => {
        render(<EvidenceEntry entry={entry} />);

        expect(screen.queryByText(/00000000-0000/)).not.toBeInTheDocument();
        expect(screen.getByText('Found by a teammate')).toBeInTheDocument();
    });

    it('shows the title and description', () => {
        render(<EvidenceEntry entry={entry} discoveredByName="You" />);

        expect(screen.getByText('Catalogue Card')).toBeInTheDocument();
        expect(screen.getByText(/catalogued in 1894/)).toBeInTheDocument();
    });
});
