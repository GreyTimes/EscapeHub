import { useCallback, useEffect, useRef, useState } from 'react';

import {
    collectInventoryItem,
    getRoomInventoryItems
} from './inventoryApi';

import GameState from '../../components/GameState';

function AvailableRoomItems({
                                sessionId,
                                roomId,
                                inventoryFull,
                                onInventoryChanged,
                                syncVersion = 0
                            }) {
    const [items, setItems] = useState([]);
    const [loading, setLoading] = useState(true);
    const [collectingId, setCollectingId] = useState(null);

    const [loadError, setLoadError] = useState(null);
    const [actionError, setActionError] = useState(null);
    const [message, setMessage] = useState(null);

    const [loadedKey, setLoadedKey] = useState(null);

    const requestVersionRef = useRef(0);

    const requestKey = sessionId && roomId
        ? JSON.stringify([sessionId, roomId])
        : null;

    const loadItems = useCallback(async () => {
        const requestVersion = ++requestVersionRef.current;

        if (!sessionId || !roomId) {
            setItems([]);
            setLoadedKey(null);
            setLoadError(null);
            setActionError(null);
            setMessage(null);
            setCollectingId(null);
            setLoading(false);
            return;
        }

        setLoading(true);
        setLoadError(null);
        setActionError(null);
        setMessage(null);
        setCollectingId(null);

        try {
            const result = await getRoomInventoryItems(
                sessionId,
                roomId
            );

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setItems(Array.isArray(result) ? result : []);
            setLoadedKey(requestKey);
        } catch (requestError) {
            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setItems([]);
            setLoadedKey(requestKey);
            setLoadError(
                requestError.message || 'Failed to load room items.'
            );
        } finally {
            if (requestVersion === requestVersionRef.current) {
                setLoading(false);
            }
        }
    }, [sessionId, roomId, requestKey]);

    useEffect(() => {
        loadItems();

        return () => {
            requestVersionRef.current++;
        };
    }, [loadItems]);

    const syncItemsSilently = useCallback(async () => {
        if (!sessionId || !roomId) {
            return;
        }

        const requestVersion = requestVersionRef.current;

        try {
            const result = await getRoomInventoryItems(
                sessionId,
                roomId
            );

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setItems(Array.isArray(result) ? result : []);
            setLoadedKey(requestKey);
            setLoadError(null);
        } catch {
            // Keep existing state on transient network failure; polling will retry.
        }
    }, [sessionId, roomId, requestKey]);

    useEffect(() => {
        if (!sessionId || !roomId || syncVersion === 0) {
            return undefined;
        }

        syncItemsSilently();

        return undefined;
    }, [sessionId, roomId, syncVersion, syncItemsSilently]);

    async function handleCollect(itemId) {
        const requestVersion = requestVersionRef.current;

        setCollectingId(itemId);
        setActionError(null);
        setMessage(null);

        try {
            const collected = await collectInventoryItem(sessionId, itemId);

            if (requestVersion !== requestVersionRef.current) {
                return;
            }

            setItems((previous) =>
                previous.map((item) =>
                    item.id === itemId
                        ? {
                            ...item,
                            collected: true,
                            collectedByCurrentPlayer: true
                        }
                        : item
                )
            );

            setMessage(`Added to your inventory: ${collected.title}`);
            onInventoryChanged?.();
        } catch (requestError) {
            if (requestVersion === requestVersionRef.current) {
                setActionError(
                    requestError.status === 500
                        ? 'Could not collect this item. Your inventory may be full or the item is no longer available.'
                        : requestError.message || 'Failed to collect this item.'
                );

                // Refresh room items so an item collected by a teammate is immediately marked unavailable.
                if (requestError.status === 409) {
                    syncItemsSilently();
                }
            }
        } finally {
            if (requestVersion === requestVersionRef.current) {
                setCollectingId(null);
            }
        }
    }

    const hasCurrentData = requestKey !== null &&
        loadedKey === requestKey;

    const isInitialLoading = !hasCurrentData;

    return (
        <section className="room-section available-room-items">
            <h4>Items in this Room</h4>

            <button
                type="button"
                onClick={loadItems}
                disabled={!requestKey || loading || collectingId !== null}
            >
                {loading ? 'Loading...' : 'Refresh Items'}
            </button>

            {!requestKey ? (
                <GameState
                    variant="unavailable"
                    title="Room items unavailable"
                    message="A valid mission session and room are required."
                />
            ) : isInitialLoading ? (
                <GameState
                    variant="loading"
                    message="Loading room items..."
                />
            ) : loadError ? (
                <GameState
                    variant="error"
                    title="Unable to load room items"
                    message={loadError}
                    actionLabel="Retry"
                    onAction={loadItems}
                />
            ) : (
                <>
                    {loading && (
                        <GameState
                            variant="loading"
                            message="Refreshing room items..."
                            compact
                        />
                    )}

                    {actionError && (
                        <GameState
                            variant="error"
                            message={actionError}
                            compact
                        />
                    )}

                    {message && (
                        <p role="status">{message}</p>
                    )}

                    {items.length === 0 ? (
                        <GameState
                            variant="empty"
                            title="No items in this room"
                            message="There are currently no inventory items available to collect here."
                        />
                    ) : (
                        <ul>
                            {items.map((item) => (
                                <li key={item.id}>
                                    <strong>{item.title}</strong>

                                    {item.description && (
                                        <> &ndash; {item.description}</>
                                    )}

                                    {' '}

                                    {item.collected ? (
                                        item.collectedByCurrentPlayer === false ? (
                                            <em>
                                                (collected by {item.collectedByDisplayName || 'a teammate'})
                                            </em>
                                        ) : (
                                            <em>(in your inventory)</em>
                                        )
                                    ) : (
                                        <button
                                            type="button"
                                            onClick={() => handleCollect(item.id)}
                                            disabled={
                                                collectingId !== null ||
                                                inventoryFull
                                            }
                                            title={
                                                inventoryFull
                                                    ? 'Your inventory is full (5 items).'
                                                    : undefined
                                            }
                                        >
                                            {collectingId === item.id
                                                ? 'Collecting...'
                                                : 'Collect'}
                                        </button>
                                    )}
                                </li>
                            ))}
                        </ul>
                    )}

                    {inventoryFull && items.some((item) => !item.collected) && (
                        <p>
                            <small>Your inventory is full (5 items).</small>
                        </p>
                    )}
                </>
            )}
        </section>
    );
}

export default AvailableRoomItems;