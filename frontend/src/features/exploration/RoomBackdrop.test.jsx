import { describe, expect, it } from 'vitest';
import { render } from '@testing-library/react';

import RoomBackdrop, {
    ROOM_ENVIRONMENT_TEMPLATES,
    resolveTemplateEnvironmentId
} from './RoomBackdrop';
import { ROOM_ENVIRONMENT_CATALOG } from './roomEnvironmentCatalog';

describe('RoomBackdrop templates', () => {
    it('has exactly one template for every environment in the catalog', () => {
        expect(Object.keys(ROOM_ENVIRONMENT_TEMPLATES).sort()).toEqual(
            Object.keys(ROOM_ENVIRONMENT_CATALOG).sort()
        );
    });

    it('selects the template that matches the environment ID', () => {
        for (const environmentId of Object.keys(ROOM_ENVIRONMENT_CATALOG)) {
            const { container, unmount } = render(<RoomBackdrop environmentId={environmentId} />);

            expect(container.querySelector('svg')).toHaveAttribute('data-environment-id', environmentId);

            unmount();
        }
    });

    it('falls back to the neutral template for unknown environments', () => {
        expect(resolveTemplateEnvironmentId('garden')).toBe('neutral');
        expect(resolveTemplateEnvironmentId(undefined)).toBe('neutral');

        const { container } = render(<RoomBackdrop environmentId="garden" />);

        expect(container.querySelector('svg')).toHaveAttribute('data-environment-id', 'neutral');
    });

    it('draws the same background for the same environment in every mission', () => {
        const first = render(<RoomBackdrop environmentId="archive" />).container.innerHTML;
        const second = render(<RoomBackdrop environmentId="archive" />).container.innerHTML;

        expect(first).toBe(second);
        expect(first).not.toMatch(/<text/);
    });
});
