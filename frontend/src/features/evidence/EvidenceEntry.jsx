export default function EvidenceEntry({ entry, discoveredByName }) {
    const formattedTime = entry.discoveredAt
        ? new Date(entry.discoveredAt).toLocaleTimeString([], {
            hour: "2-digit",
            minute: "2-digit",
        })
        : "";

    const finder = discoveredByName || "a teammate";

    return (
        <article className="evidence-entry" title={entry.description || undefined}>
            <div className="evidence-entry__header">
                <strong>{entry.title}</strong>
                <span className="evidence-entry__meta">
                    <small className="evidence-entry__finder">Found by {finder}</small>
                    {formattedTime && <span>{formattedTime}</span>}
                </span>
            </div>
            {entry.description && <p>{entry.description}</p>}
        </article>
    );
}
