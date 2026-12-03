import { INVENTORY_SLOTS } from './inventoryApi';

function InventoryBar({ items, loading, error, onRefresh }) {
    const collected = items ?? [];

    const slots = Array.from(
        { length: INVENTORY_SLOTS },
        (_, index) => collected[index] ?? null
    );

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
                            {collected.length}/{INVENTORY_SLOTS}
                        </span>
                    </h3>
                </div>

                <div className="inventory-bar__actions">
                    {error && (
                        <span className="game-error" role="alert">
                            {error}
                        </span>
                    )}

                    <button
                        className="button button--secondary"
                        type="button"
                        onClick={onRefresh}
                        disabled={loading}
                    >
                        {loading ? 'Loading...' : 'Refresh'}
                    </button>
                </div>
            </div>

            <div className="inventory-bar__slots">
                {slots.map((item, index) => (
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
                        {item ? (
                            <>
                                <span className="inventory-slot__number">
                                    {index + 1}
                                </span>

                                <strong>{item.title}</strong>
                            </>
                        ) : (
                            <>
                                <span className="inventory-slot__number">
                                    {index + 1}
                                </span>

                                <span>Empty</span>
                            </>
                        )}
                    </div>
                ))}
            </div>
        </section>
    );
}

export default InventoryBar;