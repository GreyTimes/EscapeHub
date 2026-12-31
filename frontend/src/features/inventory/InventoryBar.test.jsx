
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import InventoryBar from './InventoryBar';
import { INVENTORY_SLOTS } from './inventoryApi';

describe('InventoryBar', () => {
    it('shows a loading state while inventory is being retrieved', () => {
        render(
            <InventoryBar
                items={[]}
                loading={true}
                error={null}
            />
        );

        expect(
            screen.getByText('Loading your inventory...')
        ).toBeInTheDocument();

        expect(
            screen.queryByText('Your inventory is empty')
        ).not.toBeInTheDocument();
    });

    it('shows an empty state when inventory contains no items', () => {
        render(
            <InventoryBar
                items={[]}
                loading={false}
                error={null}
            />
        );

        expect(
            screen.getByText('Your inventory is empty')
        ).toBeInTheDocument();

        expect(
            screen.getByText(
                'Explore rooms and collect useful items to fill your inventory.'
            )
        ).toBeInTheDocument();
    });

    it('shows an error instead of an empty state when loading fails', () => {
        render(
            <InventoryBar
                items={[]}
                loading={false}
                error="Failed to retrieve inventory."
            />
        );

        expect(
            screen.getByText('Failed to retrieve inventory.')
        ).toBeInTheDocument();

        expect(
            screen.queryByText('Your inventory is empty')
        ).not.toBeInTheDocument();
    });

    it('allows retrying after an inventory loading failure', () => {
        const onRefresh = vi.fn();

        render(
            <InventoryBar
                items={[]}
                loading={false}
                error="Failed to retrieve inventory."
                onRefresh={onRefresh}
            />
        );

        fireEvent.click(
            screen.getByRole('button', { name: 'Retry' })
        );

        expect(onRefresh).toHaveBeenCalledTimes(1);
    });

    it('shows an unavailable state when inventory data is missing', () => {
        render(
            <InventoryBar
                items={undefined}
                loading={false}
                error={null}
            />
        );

        expect(
            screen.getByText('Inventory unavailable')
        ).toBeInTheDocument();
    });

    it('renders collected items and remaining empty slots', () => {
        render(
            <InventoryBar
                items={[
                    {
                        id: 'item-1',
                        title: 'Old Key',
                        description: 'A rusty key.'
                    },
                    {
                        id: 'item-2',
                        title: 'Torn Photograph'
                    }
                ]}
                loading={false}
                error={null}
            />
        );

        expect(
            screen.getByText('Old Key')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Torn Photograph')
        ).toBeInTheDocument();

        expect(
            screen.getByText(`2/${INVENTORY_SLOTS}`)
        ).toBeInTheDocument();

        expect(
            screen.getAllByText('Empty')
        ).toHaveLength(INVENTORY_SLOTS - 2);
    });

    it('displays the correct inventory capacity', () => {
        render(
            <InventoryBar
                items={[
                    {
                        id: 'item-1',
                        title: 'Old Key'
                    }
                ]}
                loading={false}
                error={null}
            />
        );

        expect(
            screen.getByText(`1/${INVENTORY_SLOTS}`)
        ).toBeInTheDocument();
    });

    it('disables refresh while inventory is loading', () => {
        const onRefresh = vi.fn();

        render(
            <InventoryBar
                items={[]}
                loading={true}
                error={null}
                onRefresh={onRefresh}
            />
        );

        expect(
            screen.getByRole('button', { name: 'Loading...' })
        ).toBeDisabled();

        expect(onRefresh).not.toHaveBeenCalled();
    });

    it('calls the refresh callback when refresh is clicked', () => {
        const onRefresh = vi.fn();

        render(
            <InventoryBar
                items={[]}
                loading={false}
                error={null}
                onRefresh={onRefresh}
            />
        );

        fireEvent.click(
            screen.getByRole('button', { name: 'Refresh' })
        );

        expect(onRefresh).toHaveBeenCalledTimes(1);
    });

    it('disables the refresh button when no callback is available', () => {
        render(
            <InventoryBar
                items={[]}
                loading={false}
                error={null}
            />
        );

        expect(
            screen.getByRole('button', { name: 'Refresh' })
        ).toBeDisabled();
    });
});
