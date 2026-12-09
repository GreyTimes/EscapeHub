import React from 'react';

export function InvestigationProgressionPanel({ missionConfig }) {
    if (!missionConfig) {
        return null;
    }

    const progression = missionConfig.progression || missionConfig.missionProgression || null;
    const objectives = Array.isArray(missionConfig.objectives) ? missionConfig.objectives : [];

    const accessibleObjectives = objectives.filter(
        (obj) => obj && obj.available !== false && obj.accessible !== false
    );

    return (
        <aside aria-label="Πρόοδος Αποστολής">
            <h3>Πρόοδος Αποστολής</h3>

            {progression && (
                <div>
                    {typeof progression.completedCount === 'number' &&
                        typeof progression.totalCount === 'number' && (
                            <p>
                                Πρόοδος: {progression.completedCount} / {progression.totalCount}
                            </p>
                        )}
                    {progression.status && <p>Κατάσταση: {progression.status}</p>}
                </div>
            )}

            {accessibleObjectives.length > 0 && (
                <div>
                    <h4>Στόχοι</h4>
                    <ul>
                        {accessibleObjectives.map((obj) => (
                            <li key={obj.id}>
                                <span>{obj.title || obj.label || obj.id}</span>
                                {obj.required !== false && !obj.completed && (
                                    <span> (Εκκρεμεί υποχρεωτικός στόχος)</span>
                                )}
                            </li>
                        ))}
                    </ul>
                </div>
            )}
        </aside>
    );
}

export default InvestigationProgressionPanel;