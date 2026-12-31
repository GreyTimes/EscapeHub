
import { INVENTORY_SLOTS } from './inventoryApi';
import GameState from '../../components/GameState';

function InventoryBar({ items, loading, error, onRefresh }) {
    const hasInventoryData = Array.isArray(items);
    const collected = hasInventoryData ? items : [];

    const slots = Array.from(
        { length: INVENTORY_SLOTS },
        (_, index) => collected[index] ?? null
    );

    const unavailable = !loading && !error && !hasInventoryData;

    return (
        <section
            className="inventory-bar"
            aria-label="Personal inventory"
        >
            <div className="inventory-bar__header">
                <div>
                    <span className="panel-heading__eyebrow">
                        PERSONAL ITEMS
                    </span>

                    <h3>
                        Inventory
                        <span>
                            {loading || unavailable
                                ? '—'
                                : error
                                    ? '—'
                                    : `${collected.length}/${INVENTORY_SLOTS}`}
                        </span>
                    </h3>
                </div>

                <div className="inventory-bar__actions">
                    <button
                        className="button button--secondary"
                        type="button"
                        onClick={onRefresh}
                        disabled={loading || !onRefresh}
                    >
                        {loading ? 'Loading...' : 'Refresh'}
                    </button>
                </div>
            </div>

            <div
                className="inventory-bar__slots"
                aria-busy={loading}
            >
                {loading ? (
                    <GameState
                        variant="loading"
                        message="Loading your inventory..."
                        compact
                    />
                ) : error ? (
                    <GameState
                        variant="error"
                        title="Unable to load inventory"
                        message={error}
                        actionLabel="Retry"
                        onAction={onRefresh}
                        compact
                    />
                ) : unavailable ? (
                    <GameState
                        variant="unavailable"
                        title="Inventory unavailable"
                        message="Your inventory data could not be retrieved."
                        compact
                    />
                ) : collected.length === 0 ? (
                    <GameState
                        variant="empty"
                        title="Your inventory is empty"
                        message="Explore rooms and collect useful items to fill your inventory."
                        compact
                    />
                ) : (
                    slots.map((item, index) => (
                        <div
                            key={item ? item.id : `empty-${index}`}
                            className={`inventory-slot ${
                                item
                                    ? 'inventory-slot--filled'
                                    : 'inventory-slot--empty'
                            }`}
                            title={
                                item
                                    ? item.description || item.title
                                    : 'Empty inventory slot'
                            }
                        >
                            <span className="inventory-slot__number">
                                {index + 1}
                            </span>

                            {item ? (
                                <strong>{item.title}</strong>
                            ) : (
                                <span>Empty</span>
                            )}
                        </div>
                    ))
                )}
            </div>
        </section>
    );
}

export default InventoryBar;
