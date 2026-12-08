import {
    beforeEach,
    describe,
    expect,
    it,
    vi
} from 'vitest';

import {
    act,
    fireEvent,
    render,
    screen,
    waitFor
} from '@testing-library/react';

import EvidenceJournal from './EvidenceJournal';
import { fetchEvidenceJournal } from './evidenceApi';

vi.mock('./evidenceApi', () => ({
    fetchEvidenceJournal: vi.fn()
}));

vi.mock('./EvidenceEntry', () => ({
    default: ({ entry }) => (
        <div data-testid="evidence-entry">
            {entry.title}
        </div>
    )
}));

describe('EvidenceJournal', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    it('shows a loading state while evidence is being retrieved', () => {
        fetchEvidenceJournal.mockImplementation(
            () => new Promise(() => {})
        );

        render(
            <EvidenceJournal sessionId="session-1" />
        );

        expect(
            screen.getByText('Loading discovered evidence...')
        ).toBeInTheDocument();
    });

    it('shows an unavailable state without a session', async () => {
        render(
            <EvidenceJournal sessionId={null} />
        );

        expect(
            await screen.findByText('Evidence unavailable')
        ).toBeInTheDocument();

        expect(fetchEvidenceJournal).not.toHaveBeenCalled();
    });

    it('shows an empty state when no evidence has been discovered', async () => {
        fetchEvidenceJournal.mockResolvedValue([]);

        render(
            <EvidenceJournal sessionId="session-1" />
        );

        expect(
            await screen.findByText('No evidence discovered yet')
        ).toBeInTheDocument();
    });

    it('renders discovered evidence entries', async () => {
        fetchEvidenceJournal.mockResolvedValue([
            {
                discoveryId: 'discovery-1',
                evidenceId: 'evidence-1',
                discoveredAt: '2026-12-08T10:00:00',
                title: 'Old Letter'
            },
            {
                discoveryId: 'discovery-2',
                evidenceId: 'evidence-2',
                discoveredAt: '2026-12-08T11:00:00',
                title: 'Broken Photograph'
            }
        ]);

        render(
            <EvidenceJournal sessionId="session-1" />
        );

        expect(
            await screen.findAllByTestId('evidence-entry')
        ).toHaveLength(2);

        expect(
            screen.getByText('Old Letter')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Broken Photograph')
        ).toBeInTheDocument();
    });

    it('shows an error instead of an empty state when loading fails', async () => {
        fetchEvidenceJournal.mockRejectedValue(
            new Error('Failed to retrieve evidence.')
        );

        render(
            <EvidenceJournal sessionId="session-1" />
        );

        expect(
            await screen.findByText('Failed to retrieve evidence.')
        ).toBeInTheDocument();

        expect(
            screen.queryByText('No evidence discovered yet')
        ).not.toBeInTheDocument();
    });

    it('allows retrying after a failed request', async () => {
        fetchEvidenceJournal
            .mockRejectedValueOnce(
                new Error('Server unavailable.')
            )
            .mockResolvedValueOnce([
                {
                    discoveryId: 'discovery-1',
                    evidenceId: 'evidence-1',
                    title: 'Old Letter'
                }
            ]);

        render(
            <EvidenceJournal sessionId="session-1" />
        );

        expect(
            await screen.findByText('Server unavailable.')
        ).toBeInTheDocument();

        fireEvent.click(
            screen.getByRole('button', { name: 'Retry' })
        );

        expect(
            await screen.findByText('Old Letter')
        ).toBeInTheDocument();

        expect(fetchEvidenceJournal).toHaveBeenCalledTimes(2);
    });

    it('refreshes the evidence journal', async () => {
        fetchEvidenceJournal.mockResolvedValue([]);

        render(
            <EvidenceJournal sessionId="session-1" />
        );

        await screen.findByText('No evidence discovered yet');

        fireEvent.click(
            screen.getByRole('button', { name: 'Refresh' })
        );

        await waitFor(() => {
            expect(fetchEvidenceJournal).toHaveBeenCalledTimes(2);
        });
    });

    it('does not display stale evidence after changing sessions', async () => {
        let resolveFirstRequest;
        let resolveSecondRequest;

        fetchEvidenceJournal
            .mockImplementationOnce(
                () => new Promise((resolve) => {
                    resolveFirstRequest = resolve;
                })
            )
            .mockImplementationOnce(
                () => new Promise((resolve) => {
                    resolveSecondRequest = resolve;
                })
            );

        const { rerender } = render(
            <EvidenceJournal sessionId="session-1" />
        );

        await waitFor(() => {
            expect(resolveFirstRequest).toBeDefined();
        });

        rerender(
            <EvidenceJournal sessionId="session-2" />
        );

        await waitFor(() => {
            expect(resolveSecondRequest).toBeDefined();
        });

        await act(async () => {
            resolveSecondRequest([
                {
                    discoveryId: 'new-discovery',
                    evidenceId: 'new-evidence',
                    title: 'Session Two Evidence'
                }
            ]);
        });

        expect(
            await screen.findByText('Session Two Evidence')
        ).toBeInTheDocument();

        await act(async () => {
            resolveFirstRequest([
                {
                    discoveryId: 'old-discovery',
                    evidenceId: 'old-evidence',
                    title: 'Session One Evidence'
                }
            ]);
        });

        expect(
            screen.queryByText('Session One Evidence')
        ).not.toBeInTheDocument();

        expect(
            screen.getByText('Session Two Evidence')
        ).toBeInTheDocument();
    });
});
