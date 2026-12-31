import { ROOM_ENVIRONMENT_VIEWBOX } from './roomEnvironmentCatalog';

const { width: VIEWBOX_WIDTH, height: VIEWBOX_HEIGHT } = ROOM_ENVIRONMENT_VIEWBOX;

export function getAnchorPercentPosition(anchor) {
    return {
        left: (anchor.x / VIEWBOX_WIDTH) * 100,
        top: (anchor.y / VIEWBOX_HEIGHT) * 100
    };
}

export function getEnvironmentContentBox(stageWidth, stageHeight) {
    if (!(stageWidth > 0) || !(stageHeight > 0)) {
        return null;
    }

    const scale = Math.min(stageWidth / VIEWBOX_WIDTH, stageHeight / VIEWBOX_HEIGHT);
    const width = VIEWBOX_WIDTH * scale;
    const height = VIEWBOX_HEIGHT * scale;

    return {
        scale,
        width,
        height,
        left: (stageWidth - width) / 2,
        top: stageHeight - height
    };
}

export function getAnchorPixelPosition(anchor, stageWidth, stageHeight) {
    const box = getEnvironmentContentBox(stageWidth, stageHeight);

    if (!box || !anchor) {
        return null;
    }

    return {
        x: box.left + anchor.x * box.scale,
        y: box.top + anchor.y * box.scale
    };
}
