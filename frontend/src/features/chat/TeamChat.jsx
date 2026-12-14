import {
    useCallback,
    useContext,
    useEffect,
    useMemo,
    useRef,
    useState
} from 'react';

import { AuthContext } from '../../auth/AuthContext.jsx';
import { MAX_CHAT_MESSAGE_LENGTH } from './chatApi';
import { useTeamChat } from './useTeamChat';

const SCROLL_BOTTOM_THRESHOLD_PX = 48;

function formatSenderLabel(senderUserId, currentUserId, playerNames = {}) {
    if (!senderUserId) {
        return 'Teammate';
    }

    if (currentUserId && String(senderUserId) === String(currentUserId)) {
        return 'You';
    }

    if (playerNames && playerNames[senderUserId]) {
        return playerNames[senderUserId];
    }

    return `Agent #${String(senderUserId).slice(0, 8)}`;
}

function formatMessageTime(sentAt) {
    if (!sentAt) {
        return '';
    }

    const parsed = new Date(sentAt);
    if (Number.isNaN(parsed.getTime())) {
        return '';
    }

    return parsed.toLocaleTimeString([], {
        hour: '2-digit',
        minute: '2-digit'
    });
}

function TeamChat({
                      sessionId,
                      enabled = true,
                      syncTrigger = 0,
                      currentUserId = null,
                      playerNames = {},
                      defaultOpen = false
                  }) {
    const auth = useContext(AuthContext);
    const resolvedUserId = currentUserId ?? auth?.user?.id ?? null;

    const [isOpen, setIsOpen] = useState(defaultOpen);
    const [draft, setDraft] = useState('');
    const [unreadCount, setUnreadCount] = useState(0);
    const [hasNewBelow, setHasNewBelow] = useState(false);

    const messagesListRef = useRef(null);
    const isNearBottomRef = useRef(true);
    const seenMessageIdsRef = useRef(new Set());

    const {
        messages,
        loading,
        loadError,
        sending,
        sendError,
        sendMessage,
        retryLoad,
        clearSendError
    } = useTeamChat({
        sessionId,
        enabled,
        syncTrigger
    });

    // Reset drawer-local UI state when session changes
    useEffect(() => {
        seenMessageIdsRef.current = new Set();
        isNearBottomRef.current = true;
        setUnreadCount(0);
        setHasNewBelow(false);
        setDraft('');
    }, [sessionId]);

    const scrollToBottom = useCallback(() => {
        const container = messagesListRef.current;
        if (!container) {
            return;
        }

        container.scrollTop = container.scrollHeight;
        isNearBottomRef.current = true;
        setHasNewBelow(false);
    }, []);

    // Track unread messages when drawer is closed and smart-scroll when open
    useEffect(() => {
        if (!enabled) {
            return;
        }

        const newlyArrived = messages.filter(
            (msg) => msg?.id && !seenMessageIdsRef.current.has(msg.id)
        );

        for (const msg of newlyArrived) {
            seenMessageIdsRef.current.add(msg.id);
        }

        if (newlyArrived.length === 0) {
            return;
        }

        if (!isOpen) {
            const fromTeammates = newlyArrived.filter(
                (msg) =>
                    !resolvedUserId ||
                    String(msg.senderUserId) !== String(resolvedUserId)
            );

            if (fromTeammates.length > 0) {
                setUnreadCount((prev) => prev + fromTeammates.length);
            }
            return;
        }

        const lastMessage = newlyArrived[newlyArrived.length - 1];
        const sentByCurrentUser =
            resolvedUserId &&
            String(lastMessage?.senderUserId) === String(resolvedUserId);

        if (isNearBottomRef.current || sentByCurrentUser) {
            scrollToBottom();
        } else {
            setHasNewBelow(true);
        }
    }, [messages, isOpen, enabled, resolvedUserId, scrollToBottom]);

    // Clear unread badge & scroll to latest when opening drawer
    useEffect(() => {
        if (isOpen) {
            setUnreadCount(0);
            scrollToBottom();
        }
    }, [isOpen, scrollToBottom]);

    // Allow closing the drawer with Escape key
    useEffect(() => {
        if (!isOpen) {
            return undefined;
        }

        function handleEscape(event) {
            if (event.key === 'Escape') {
                setIsOpen(false);
            }
        }

        window.addEventListener('keydown', handleEscape);
        return () => window.removeEventListener('keydown', handleEscape);
    }, [isOpen]);

    const handleMessagesScroll = useCallback(() => {
        const container = messagesListRef.current;
        if (!container) {
            return;
        }

        const distanceFromBottom =
            container.scrollHeight -
            container.scrollTop -
            container.clientHeight;

        const nearBottom = distanceFromBottom <= SCROLL_BOTTOM_THRESHOLD_PX;
        isNearBottomRef.current = nearBottom;

        if (nearBottom) {
            setHasNewBelow(false);
        }
    }, []);

    const submitDraft = useCallback(async () => {
        const trimmed = draft.trim();
        if (!trimmed || sending) {
            return;
        }

        const sent = await sendMessage(trimmed);
        if (sent) {
            setDraft('');
            isNearBottomRef.current = true;
        }
    }, [draft, sending, sendMessage]);

    function handleFormSubmit(event) {
        event.preventDefault();
        submitDraft();
    }

    function handleInputKeyDown(event) {
        if (event.key === 'Enter' && !event.shiftKey) {
            event.preventDefault();
            submitDraft();
        }
    }

    function handleInputChange(event) {
        if (sendError) {
            clearSendError();
        }
        setDraft(event.target.value);
    }

    const remainingChars = useMemo(
        () => MAX_CHAT_MESSAGE_LENGTH - draft.length,
        [draft.length]
    );

    if (!enabled) {
        return null;
    }

    return (
        <div className="team-chat">
            <button
                type="button"
                className={`button button--secondary team-chat__toggle ${
                    isOpen ? 'team-chat__toggle--active' : ''
                }`}
                onClick={() => setIsOpen((prev) => !prev)}
                aria-expanded={isOpen}
                aria-controls="team-chat-drawer"
            >
                <span>Team Chat</span>
                {!isOpen && unreadCount > 0 && (
                    <span
                        className="team-chat__badge"
                        aria-label={`${unreadCount} unread messages`}
                    >
                        {unreadCount > 99 ? '99+' : unreadCount}
                    </span>
                )}
            </button>

            {isOpen && (
                <aside
                    id="team-chat-drawer"
                    className="team-chat__drawer"
                    aria-label="Team Chat"
                >
                    <header className="team-chat__header">
                        <div>
                            <span className="panel-heading__eyebrow">
                                TEAM COMMS
                            </span>
                            <h2>Team Chat</h2>
                        </div>

                        <button
                            type="button"
                            className="button button--secondary team-chat__close"
                            onClick={() => setIsOpen(false)}
                            aria-label="Close Team Chat"
                        >
                            Close
                        </button>
                    </header>

                    <div
                        ref={messagesListRef}
                        className="team-chat__messages"
                        role="log"
                        aria-live="polite"
                        aria-label="Team messages"
                        onScroll={handleMessagesScroll}
                    >
                        {loading && (
                            <div
                                className="team-chat__state"
                                role="status"
                            >
                                <span
                                    className="game-state__spinner"
                                    aria-hidden="true"
                                />
                                <p>Loading team messages...</p>
                            </div>
                        )}

                        {!loading && loadError && (
                            <div
                                className="team-chat__state team-chat__state--error"
                                role="alert"
                            >
                                <p>{loadError}</p>
                                <button
                                    type="button"
                                    className="button button--secondary"
                                    onClick={retryLoad}
                                >
                                    Retry
                                </button>
                            </div>
                        )}

                        {!loading && !loadError && messages.length === 0 && (
                            <div className="team-chat__state">
                                <p>
                                    No messages yet. Coordinate with your team
                                    here.
                                </p>
                            </div>
                        )}

                        {!loading &&
                            !loadError &&
                            messages.map((msg) => {
                                const isSelf =
                                    Boolean(resolvedUserId) &&
                                    String(msg.senderUserId) ===
                                    String(resolvedUserId);

                                const senderLabel = formatSenderLabel(
                                    msg.senderUserId,
                                    resolvedUserId,
                                    playerNames
                                );

                                const timeLabel = formatMessageTime(msg.sentAt);

                                return (
                                    <article
                                        key={msg.id}
                                        className={`team-chat__message ${
                                            isSelf
                                                ? 'team-chat__message--self'
                                                : 'team-chat__message--other'
                                        }`}
                                    >
                                        <div className="team-chat__message-meta">
                                            <strong>{senderLabel}</strong>
                                            {timeLabel && (
                                                <time dateTime={msg.sentAt}>
                                                    {timeLabel}
                                                </time>
                                            )}
                                        </div>
                                        <p className="team-chat__message-body">
                                            {msg.content}
                                        </p>
                                    </article>
                                );
                            })}
                    </div>

                    {hasNewBelow && (
                        <button
                            type="button"
                            className="team-chat__jump-button"
                            onClick={scrollToBottom}
                        >
                            New messages below
                        </button>
                    )}

                    <footer className="team-chat__footer">
                        {sendError && (
                            <div
                                className="team-chat__send-error"
                                role="alert"
                            >
                                {sendError}
                            </div>
                        )}

                        <form
                            className="team-chat__form"
                            onSubmit={handleFormSubmit}
                        >
                            <input
                                type="text"
                                className="team-chat__input"
                                value={draft}
                                onChange={handleInputChange}
                                onKeyDown={handleInputKeyDown}
                                placeholder="Send a message to your team..."
                                aria-label="Team chat message"
                                maxLength={MAX_CHAT_MESSAGE_LENGTH}
                                disabled={sending}
                            />

                            <button
                                type="submit"
                                className="button button--primary"
                                disabled={sending || draft.trim().length === 0}
                            >
                                {sending ? 'Sending...' : 'Send'}
                            </button>
                        </form>

                        {remainingChars <= 250 && (
                            <div className="team-chat__char-count">
                                {remainingChars} characters remaining
                            </div>
                        )}
                    </footer>
                </aside>
            )}
        </div>
    );
}

export default TeamChat;