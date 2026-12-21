import { describe, expect, it } from 'vitest';

import { ROOM_ENVIRONMENT_CATALOG } from './roomEnvironmentCatalog';
import {
    getAnchorPercentPosition,
    getAnchorPixelPosition,
    getEnvironmentContentBox
} from './roomEnvironmentLayout';

const plaque = { id: 'archive.accession-plaque', x: 620, y: 112 };

describe('room environment layout', () => {
    it('gives anchor positions as percentages of the background', () => {
        const position = getAnchorPercentPosition(plaque);

        expect(position.left).toBeCloseTo(48.4375, 4);
        expect(position.top).toBeCloseTo(14.7368, 4);
    });

    it('keeps the anchor on its object at the original size', () => {
        expect(getAnchorPixelPosition(plaque, 1280, 760)).toEqual({ x: 620, y: 112 });
    });

    it('centres a wide background and keeps it on the floor', () => {
        const box = getEnvironmentContentBox(1600, 380);

        expect(box.scale).toBeCloseTo(0.5, 6);
        expect(box.left).toBeCloseTo(480, 6);
        expect(box.top).toBeCloseTo(0, 6);

        const position = getAnchorPixelPosition(plaque, 1600, 380);

        expect(position.x).toBeCloseTo(480 + 310, 6);
        expect(position.y).toBeCloseTo(56, 6);
    });

    it('pins a narrow background to the bottom of a tall stage', () => {
        const box = getEnvironmentContentBox(640, 760);

        expect(box.scale).toBeCloseTo(0.5, 6);
        expect(box.left).toBeCloseTo(0, 6);
        expect(box.top).toBeCloseTo(380, 6);

        const position = getAnchorPixelPosition(plaque, 640, 760);

        expect(position.x).toBeCloseTo(310, 6);
        expect(position.y).toBeCloseTo(380 + 56, 6);
    });

    it('keeps every anchor inside the drawn background at common screen sizes', () => {
        const stages = [[1920, 700], [1366, 480], [1024, 540], [390, 300], [800, 900]];

        for (const environment of Object.values(ROOM_ENVIRONMENT_CATALOG)) {
            for (const anchor of environment.anchors) {
                const percent = getAnchorPercentPosition(anchor);

                for (const [width, height] of stages) {
                    const box = getEnvironmentContentBox(width, height);
                    const position = getAnchorPixelPosition(anchor, width, height);

                    expect(position.x).toBeGreaterThanOrEqual(box.left);
                    expect(position.x).toBeLessThanOrEqual(box.left + box.width);
                    expect(position.y).toBeGreaterThanOrEqual(box.top);
                    expect(position.y).toBeLessThanOrEqual(box.top + box.height);
                    expect((position.x - box.left) / box.width * 100).toBeCloseTo(percent.left, 6);
                    expect((position.y - box.top) / box.height * 100).toBeCloseTo(percent.top, 6);
                }
            }
        }
    });

    it('returns nothing for a stage without a size', () => {
        expect(getEnvironmentContentBox(0, 400)).toBeNull();
        expect(getAnchorPixelPosition(plaque, 400, 0)).toBeNull();
    });
});
