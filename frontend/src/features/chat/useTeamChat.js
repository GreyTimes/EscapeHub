import { useCallback, useEffect, useRef, useState } from 'react';
import {
    getChatMessages,
    MAX_CHAT_MESSAGE_LENGTH,
    sendChatMessage
} from './chatApi';

export const CHAT_POLL_INTERVAL_MS = 3000;

function mergeMessages(existing, incoming) {
    if (!Array.isArray(incoming) || incoming.length === 0) {
        return existing;
    }

    const byId = new Map(existing.map((msg) => [msg.id, msg]));
    let added = false;

    for (const msg of incoming) {
        if (msg && msg.id && !byId.has(msg.id)) {
            byId.set(msg.id, msg);
            added = true;
        }
    }

    if (!added) {
        return existing;
    }

    return Array.from(byId.values());
}

export function useTeamChat({
                                sessionId,
                                enabled = true,
                                intervalMs = CHAT_POLL_INTERVAL_MS,
                                syncTrigger = 0
                            }) {
    const [messages, setMessages] = useState([]);
    const [loading, setLoading] = useState(Boolean(enabled));
    const [loadError, setLoadError] = useState(null);

    const [sending, setSending] = useState(false);
    const [sendError, setSendError] = useState(null);

    const lastMessageIdRef = useRef(null);
    const initialLoadedRef = useRef(false);
    const inFlightRef = useRef(false);
    const activeRef = useRef(false);

    // Reset state when switching sessions
    useEffect(() => {
        lastMessageIdRef.current = null;
        initialLoadedRef.current = false;
        setMessages([]);
        setLoading(Boolean(enabled));
        setLoadError(null);
        setSending(false);
        setSendError(null);
    }, [sessionId, enabled]);

    const fetchMessages = useCallback(async () => {
        if (!sessionId || !activeRef.current || inFlightRef.current) {
            return;
        }

        inFlightRef.current = true;
        const isInitial = !initialLoadedRef.current;

        if (isInitial) {
            setLoading(true);
            setLoadError(null);
        }

        try {
            const fetched = await getChatMessages(
                sessionId,
                lastMessageIdRef.current,
                isInitial ? {} : { silentError: true }
            );

            if (!activeRef.current) {
                return;
            }

            const list = Array.isArray(fetched) ? fetched : [];
            initialLoadedRef.current = true;
            setLoadError(null);

            if (list.length > 0) {
                setMessages((previous) => {
                    const merged = mergeMessages(previous, list);
                    const latest = merged[merged.length - 1];
                    if (latest?.id) {
                        lastMessageIdRef.current = latest.id;
                    }
                    return merged;
                });
            }
        } catch (error) {
            if (!activeRef.current) {
                return;
            }

            if (isInitial) {
                setLoadError(
                    error?.message || 'Failed to load team chat messages.'
                );
            }
        } finally {
            inFlightRef.current = false;
            if (activeRef.current && isInitial) {
                setLoading(false);
            }
        }
    }, [sessionId]);

    // Periodic polling (active only when enabled, i.e. Team Mode)
    useEffect(() => {
        if (!sessionId || !enabled) {
            activeRef.current = false;
            return undefined;
        }

        activeRef.current = true;
        fetchMessages();

        const intervalId = window.setInterval(() => {
            fetchMessages();
        }, intervalMs);

        return () => {
            activeRef.current = false;
            window.clearInterval(intervalId);
        };
    }, [sessionId, enabled, intervalMs, fetchMessages]);

    // Trigger immediate check when global session sync detects updates
    useEffect(() => {
        if (enabled && syncTrigger > 0) {
            fetchMessages();
        }
    }, [enabled, syncTrigger, fetchMessages]);

    const sendMessage = useCallback(
        async (rawContent) => {
            const trimmed = rawContent?.trim() ?? '';

            if (!sessionId || !enabled || !trimmed || sending) {
                return false;
            }

            if (trimmed.length > MAX_CHAT_MESSAGE_LENGTH) {
                setSendError(
                    `Message cannot exceed ${MAX_CHAT_MESSAGE_LENGTH} characters.`
                );
                return false;
            }

            setSending(true);
            setSendError(null);

            try {
                const created = await sendChatMessage(sessionId, trimmed);

                if (created?.id) {
                    setMessages((previous) => {
                        const merged = mergeMessages(previous, [created]);
                        const latest = merged[merged.length - 1];
                        if (latest?.id) {
                            lastMessageIdRef.current = latest.id;
                        }
                        return merged;
                    });
                }

                return true;
            } catch (error) {
                setSendError(
                    error?.message || 'Failed to send message. Please try again.'
                );
                return false;
            } finally {
                setSending(false);
            }
        },
        [sessionId, enabled, sending]
    );

    const clearSendError = useCallback(() => {
        setSendError(null);
    }, []);

    return {
        messages,
        loading,
        loadError,
        sending,
        sendError,
        sendMessage,
        retryLoad: fetchMessages,
        clearSendError
    };
}

export default useTeamChat;