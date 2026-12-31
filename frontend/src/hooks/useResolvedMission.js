import { useEffect, useState } from 'react';

export function useResolvedMission(sessionId, devUserId) {
    const [missionConfig, setMissionConfig] = useState(null);
    const [loading, setLoading] = useState(Boolean(sessionId));
    const [error, setError] = useState(null);

    useEffect(() => {
        if (!sessionId) {
            setMissionConfig(null);
            setLoading(false);
            setError(null);
            return;
        }

        const controller = new AbortController();
        setLoading(true);
        setError(null);

        async function loadResolvedMission() {
            try {
                const response = await fetch(`/api/sessions/${sessionId}/resolved-mission`, {
                    method: 'GET',
                    headers: {
                        'Content-Type': 'application/json',
                        ...(devUserId ? { 'X-Dev-User-Id': devUserId } : {}),
                    },
                    signal: controller.signal,
                });

                const payload = await response.json().catch(() => null);

                if (!response.ok) {
                    const message =
                        payload?.message ||
                        payload?.error ||
                        `Αποτυχία φόρτωσης διαμόρφωσης αποστολής (HTTP ${response.status})`;
                    throw new Error(message);
                }

                if (!payload || typeof payload !== 'object') {
                    throw new Error('Μη έγκυρη διαμόρφωση αποστολής από το backend.');
                }

                setMissionConfig(payload);
            } catch (err) {
                if (err.name === 'AbortError') return;
                setMissionConfig(null);
                setError(err.message || 'Άγνωστο σφάλμα διαμόρφωσης αποστολής.');
            } finally {
                if (!controller.signal.aborted) {
                    setLoading(false);
                }
            }
        }

        loadResolvedMission();
        return () => controller.abort();
    }, [sessionId, devUserId]);

    return { missionConfig, loading, error };
}