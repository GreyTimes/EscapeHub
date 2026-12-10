export default function EvidenceEntry({ entry, discoveredByName }) {
    const formattedTime = entry.discoveredAt
        ? new Date(entry.discoveredAt).toLocaleTimeString([], {
            hour: "2-digit",
            minute: "2-digit",
        })
        : "";

    const finder = discoveredByName || "a teammate";

    return (
        <article className="evidence-entry">
            <div className="evidence-entry__header">
                <strong>{entry.title}</strong>
                {formattedTime && <span>{formattedTime}</span>}
            </div>
            {entry.description && <p>{entry.description}</p>}
            <small className="evidence-entry__finder">Found by {finder}</small>
        </article>
    );
}
