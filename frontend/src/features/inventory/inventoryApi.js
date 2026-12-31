import { apiRequest } from '../../services/api';

export const INVENTORY_SLOTS = 5;

// GET /api/v1/sessions/{sessionId}/inventory
export function getPlayerInventory(sessionId) {
    return apiRequest(`/sessions/${sessionId}/inventory`);
}

// GET /api/v1/sessions/{sessionId}/nodes/{nodeId}/inventory-items
export function getRoomInventoryItems(sessionId, nodeId) {
    return apiRequest(`/sessions/${sessionId}/nodes/${nodeId}/inventory-items`);
}

// POST /api/v1/sessions/{sessionId}/inventory/{itemId}/collect
export function collectInventoryItem(sessionId, itemId) {
    return apiRequest(`/sessions/${sessionId}/inventory/${itemId}/collect`, {
        method: 'POST'
    });
}
