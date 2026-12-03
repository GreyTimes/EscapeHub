import { useEffect, useState } from 'react';

import { collectInventoryItem, getRoomInventoryItems } from './inventoryApi';

function AvailableRoomItems({ sessionId, roomId, inventoryFull, onInventoryChanged }) {
    const [items, setItems] = useState([]);
    const [loading, setLoading] = useState(true);
    const [collectingId, setCollectingId] = useState(null);
    const [error, setError] = useState(null);
    const [message, setMessage] = useState(null);

    async function loadItems() {
        setLoading(true);
        setError(null);

        try {
            const result = await getRoomInventoryItems(sessionId, roomId);
            setItems(result ?? []);
        } catch (requestError) {
            setError(requestError.message);
        } finally {
            setLoading(false);
        }
    }

    useEffect(() => {
        if (sessionId && roomId) {
            setMessage(null);
            loadItems();
        }
    }, [sessionId, roomId]);

    async function handleCollect(itemId) {
        setCollectingId(itemId);
        setError(null);
        setMessage(null);

        try {
            const collected = await collectInventoryItem(sessionId, itemId);

            setItems((previous) =>
                previous.map((item) =>
                    item.id === itemId ? { ...item, collected: true } : item
                )
            );

            setMessage(`Added to your inventory: ${collected.title}`);
            onInventoryChanged?.();
        } catch (requestError) {
            setError(
                requestError.status === 500
                    ? 'Could not collect this item. Your inventory may be full or the item is no longer available.'
                    : requestError.message
            );
        } finally {
            setCollectingId(null);
        }
    }

    return (
        <section className="room-section available-room-items">
            <h4>Items in this Room</h4>

            <button
                type="button"
                onClick={loadItems}
                disabled={loading || collectingId !== null}
            >
                {loading ? 'Loading...' : 'Refresh Items'}
            </button>

            {error && (
                <p role="alert" style={{ color: '#b91c1c' }}>
                    {error}
                </p>
            )}

            {message && (
                <p style={{ color: '#15803d' }}>
                    {message}
                </p>
            )}

            {!loading && items.length === 0 && (
                <p>There are no items in this room.</p>
            )}

            {items.length > 0 && (
                <ul>
                    {items.map((item) => (
                        <li key={item.id} style={{ marginBottom: '6px' }}>
                            <strong>{item.title}</strong>
                            {item.description && <> &ndash; {item.description}</>}
                            {' '}
                            {item.collected ? (
                                <em>(in your inventory)</em>
                            ) : (
                                <button
                                    type="button"
                                    onClick={() => handleCollect(item.id)}
                                    disabled={collectingId !== null || inventoryFull}
                                    title={inventoryFull ? 'Your inventory is full (5 items).' : undefined}
                                >
                                    {collectingId === item.id ? 'Collecting...' : 'Collect'}
                                </button>
                            )}
                        </li>
                    ))}
                </ul>
            )}

            {inventoryFull && items.some((item) => !item.collected) && (
                <p><small>Your inventory is full (5 items).</small></p>
            )}
        </section>
    );
}

export default AvailableRoomItems;
