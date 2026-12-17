
package com.escapehub.escapehub.chat.service;

import com.escapehub.escapehub.chat.dto.ChatMessageResponse;
import com.escapehub.escapehub.chat.dto.SendChatMessageRequest;
import com.escapehub.escapehub.chat.entity.ChatMessage;
import com.escapehub.escapehub.chat.repository.ChatMessageRepository;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.service.SessionException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final SessionMemberRepository sessionMemberRepository;
    private final MissionSessionRepository missionSessionRepository;

    public ChatService(
            ChatMessageRepository chatMessageRepository,
            SessionMemberRepository sessionMemberRepository,
            MissionSessionRepository missionSessionRepository
    ) {
        this.chatMessageRepository = chatMessageRepository;
        this.sessionMemberRepository = sessionMemberRepository;
        this.missionSessionRepository = missionSessionRepository;
    }

    @Transactional
    public ChatMessageResponse sendMessage(
            UUID sessionId,
            UUID userId,
            SendChatMessageRequest request
    ) {
        validateParticipation(sessionId, userId);

        if (request == null || request.content() == null
                || request.content().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Message cannot be blank"
            );
        }

        String content = request.content().trim();

        if (content.length() > 2000) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Message cannot exceed 2000 characters"
            );
        }

        ChatMessage message = new ChatMessage(sessionId, userId, content);

        ChatMessage saved = chatMessageRepository.save(message);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getMessages(
            UUID sessionId,
            UUID userId,
            UUID afterMessageId
    ) {
        validateParticipation(sessionId, userId);

        List<ChatMessage> messages;

        if (afterMessageId == null) {
            messages = chatMessageRepository
                    .findBySessionIdOrderBySentAtAscIdAsc(sessionId);
        } else {
            ChatMessage lastMessage = chatMessageRepository
                    .findByIdAndSessionId(afterMessageId, sessionId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Message cursor not found in this session"
                    ));

            messages = chatMessageRepository.findMessagesAfter(
                    sessionId,
                    lastMessage.getSentAt(),
                    lastMessage.getId()
            );
        }

        return messages.stream()
                .map(this::toResponse)
                .toList();
    }

    private void validateParticipation(UUID sessionId, UUID userId) {

        if (userId == null) {
            throw new SessionException(
                    SessionException.Reason.MISSING_CURRENT_USER,
                    "Authentication required"
            );
        }

        MissionSessionStatus status = missionSessionRepository
                .findStatusById(sessionId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.SESSION_NOT_FOUND,
                        "Session not found"
                ));

        if (status != MissionSessionStatus.ACTIVE) {
            throw new SessionException(
                    SessionException.Reason.SESSION_NOT_ACTIVE,
                    "Session is not active"
            );
        }

        missionSessionRepository.findModeById(sessionId)
                .filter(mode -> mode != SessionMode.TEAM)
                .ifPresent(mode -> {
                    throw new SessionException(
                            SessionException.Reason.FORBIDDEN_ACTION,
                            "Team chat is only available in Team Mode"
                    );
                });

        boolean isActiveMember =
                sessionMemberRepository.existsBySessionIdAndUserIdAndParticipationStatus(
                        sessionId,
                        userId,
                        ParticipationStatus.ACTIVE
                );

        if (!isActiveMember) {
            throw new SessionException(
                    SessionException.Reason.NOT_A_SESSION_MEMBER,
                    "User is not an active member of this session"
            );
        }
    }

    private ChatMessageResponse toResponse(ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getSenderUserId(),
                message.getContent(),
                message.getSentAt()
        );
    }
}
