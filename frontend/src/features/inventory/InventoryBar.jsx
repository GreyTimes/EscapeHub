import { INVENTORY_SLOTS } from './inventoryApi';

function InventoryBar({ items, loading, error, onRefresh }) {
    const collected = items ?? [];
    const slots = Array.from({ length: INVENTORY_SLOTS }, (_, index) => collected[index] ?? null);

    return (
        <section
            aria-label="Personal inventory"
            style={{
                position: 'sticky',
                bottom: 0,
                marginTop: '24px',
                padding: '10px 12px',
                borderTop: '2px solid #374151',
                backgroundColor: '#f9fafb',
                zIndex: 10
            }}
        >
            <div style={{ display: 'flex', alignItems: 'center', gap: '12px', marginBottom: '8px' }}>
                <strong>Inventory ({collected.length}/{INVENTORY_SLOTS})</strong>
                <button type="button" onClick={onRefresh} disabled={loading}>
                    {loading ? 'Loading...' : 'Refresh'}
                </button>
                {error && (
                    <span role="alert" style={{ color: '#b91c1c' }}>
                        {error}
                    </span>
                )}
            </div>

            <div style={{ display: 'flex', gap: '8px' }}>
                {slots.map((item, index) => (
                    <div
                        key={item ? item.id : `empty-${index}`}
                        title={item ? item.description || item.title : 'Empty slot'}
                        style={{
                            width: '110px',
                            height: '64px',
                            padding: '6px',
                            boxSizing: 'border-box',
                            borderRadius: '6px',
                            border: item ? '2px solid #1d4ed8' : '2px dashed #9ca3af',
                            backgroundColor: item ? '#dbeafe' : '#ffffff',
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'center',
                            textAlign: 'center',
                            fontSize: '13px',
                            overflow: 'hidden'
                        }}
                    >
                        {item ? <strong>{item.title}</strong> : <small style={{ color: '#9ca3af' }}>Empty</small>}
                    </div>
                ))}
            </div>
        </section>
    );
}

export default InventoryBar;
