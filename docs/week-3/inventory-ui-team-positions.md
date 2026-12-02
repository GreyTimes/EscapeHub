# Inventory UI & Team Map Positions (#50)

## Backend

No new endpoint. `GET /api/v1/sessions/{sessionId}/map` (and the move endpoint)
already return the field `players`:

    "players": [
      { "userId": "<UUID>", "displayName": "Player One", "currentNodeId": "<UUID>", "currentPlayer": true },
      { "userId": "<UUID>", "displayName": "Player Two", "currentNodeId": "<UUID>", "currentPlayer": false }
    ]

Only members with participation status ACTIVE are returned; members who LEFT are excluded.
Tests were added for the JSON response and for the updated positions after a move.

## Frontend

| File | Purpose |
|---|---|
| `features/inventory/inventoryApi.js` | Calls the inventory endpoints of #49 |
| `features/inventory/InventoryBar.jsx` | Bottom bar with exactly 5 slots; empty slots stay visible |
| `features/inventory/AvailableRoomItems.jsx` | Items of the current room with a Collect button |
| `features/exploration/MapPlayerMarker.jsx` | Marker with initials and name; the current player is shown as "You" in blue |

- `ActiveSession.jsx` loads the personal inventory and shows the `InventoryBar` at the bottom.
  After a successful collect the inventory is reloaded.
- `InvestigationMap.jsx` shows a marker under each room for every active player in it,
  a text list of players and rooms, and a "Refresh Map & Players" button.
- `RoomDetails.jsx` shows who is in the selected room and, only for the room the player
  is in, the available items.
- The Collect button is disabled when the inventory already has 5 items.

The inventory stays personal: collecting an item changes only the current player's
inventory. Map progress, unlocked rooms and the Evidence Journal stay shared.
Team positions update after a move or with the refresh button (no WebSockets).
