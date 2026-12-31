
/** @vitest-environment jsdom */

import { afterEach, describe, expect, it } from 'vitest';
import { cleanup, render } from '@testing-library/react';

import RoomBackdrop from './RoomBackdrop';
import { resolveRoomTheme } from './roomTheme';

import {
    ROOM_ENVIRONMENT_CATALOG,
    ROOM_ENVIRONMENT_VIEWBOX,
    ROOM_THEMES,
    getRoomEnvironment,
    getInteractionAnchor,
    isValidInteractionAnchor
} from './roomEnvironmentCatalog';

afterEach(cleanup);

const EXPECTED_ENVIRONMENT_IDS = [
    'archive',
    'library',
    'office',
    'vault',
    'neutral'
];

describe('Room Environment Catalog', () => {

    it('contains exactly the supported environment IDs', () => {
        expect(ROOM_THEMES).toEqual(EXPECTED_ENVIRONMENT_IDS);

        expect(Object.keys(ROOM_ENVIRONMENT_CATALOG))
            .toEqual(EXPECTED_ENVIRONMENT_IDS);
    });

    it('contains globally unique anchor IDs', () => {
        const anchorIds = Object.values(ROOM_ENVIRONMENT_CATALOG)
            .flatMap(environment =>
                environment.anchors.map(anchor => anchor.id)
            );

        expect(new Set(anchorIds).size).toBe(anchorIds.length);
    });

    it('has at least one anchor per environment', () => {
        for (const environment of Object.values(ROOM_ENVIRONMENT_CATALOG)) {
            expect(environment.anchors.length).toBeGreaterThan(0);
        }
    });

    it('keeps anchor IDs associated with their environment', () => {
        for (const [environmentId, environment] of
            Object.entries(ROOM_ENVIRONMENT_CATALOG)) {

            for (const anchor of environment.anchors) {
                expect(anchor.id.startsWith(`${environmentId}.`))
                    .toBe(true);
            }
        }
    });

    it('keeps every anchor inside the SVG viewBox', () => {
        for (const environment of Object.values(ROOM_ENVIRONMENT_CATALOG)) {
            for (const anchor of environment.anchors) {

                expect(Number.isInteger(anchor.x)).toBe(true);
                expect(Number.isInteger(anchor.y)).toBe(true);

                expect(anchor.x).toBeGreaterThanOrEqual(0);
                expect(anchor.x).toBeLessThanOrEqual(
                    ROOM_ENVIRONMENT_VIEWBOX.width
                );

                expect(anchor.y).toBeGreaterThanOrEqual(0);
                expect(anchor.y).toBeLessThanOrEqual(
                    ROOM_ENVIRONMENT_VIEWBOX.height
                );
            }
        }
    });

    it('finds registered environments', () => {
        expect(getRoomEnvironment('archive'))
            .not.toBeNull();

        expect(getRoomEnvironment('vault'))
            .not.toBeNull();

        expect(getRoomEnvironment('laboratory'))
            .toBeNull();
    });

    it('finds anchors belonging to their environment', () => {
        expect(
            getInteractionAnchor(
                'archive',
                'archive.accession-plaque'
            )
        ).not.toBeNull();

        expect(
            isValidInteractionAnchor(
                'archive',
                'archive.accession-plaque'
            )
        ).toBe(true);
    });

    it('rejects anchors belonging to another environment', () => {
        expect(
            getInteractionAnchor(
                'library',
                'archive.accession-plaque'
            )
        ).toBeNull();

        expect(
            isValidInteractionAnchor(
                'library',
                'archive.accession-plaque'
            )
        ).toBe(false);
    });

    it('continues resolving room themes to supported environment IDs', () => {
        expect(resolveRoomTheme({ nodeKey: 'vault' })).toBe('vault');
        expect(resolveRoomTheme({ nodeKey: 'library' })).toBe('library');
        expect(resolveRoomTheme({ nodeKey: 'office' })).toBe('office');
        expect(resolveRoomTheme({ nodeKey: 'archive' })).toBe('archive');
        expect(resolveRoomTheme(null)).toBe('neutral');
    });
});

describe('RoomBackdrop anchor mappings', () => {

    for (const [environmentId, environment] of
        Object.entries(ROOM_ENVIRONMENT_CATALOG)) {

        it(`maps all ${environmentId} anchors to existing SVG objects`, () => {

            const { container } = render(
                <RoomBackdrop theme={environmentId} />
            );

            const svg = container.querySelector('svg');

            expect(svg).not.toBeNull();

            expect(svg.getAttribute('data-environment-id'))
                .toBe(environmentId);

            const mappedAnchorIds = Array.from(
                svg.querySelectorAll('[data-anchor-id]')
            ).map(element =>
                element.getAttribute('data-anchor-id')
            );

            expect([...mappedAnchorIds].sort()).toEqual(
                environment.anchors
                    .map(anchor => anchor.id)
                    .sort()
            );
        });
    }
});
