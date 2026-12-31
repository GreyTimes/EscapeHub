package com.escapehub.escapehub.inventory.service;

import com.escapehub.escapehub.inventory.dto.AvailableInventoryItemResponse;
import com.escapehub.escapehub.inventory.dto.InventoryItemResponse;
import com.escapehub.escapehub.inventory.entity.InventoryItem;
import com.escapehub.escapehub.inventory.entity.PlayerInventoryItem;
import com.escapehub.escapehub.inventory.repository.InventoryItemRepository;
import com.escapehub.escapehub.inventory.repository.PlayerInventoryItemRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private static final int MAX_INVENTORY_ITEMS = 5;

    private final InventoryItemRepository inventoryItemRepository;
    private final PlayerInventoryItemRepository playerInventoryItemRepository;
    private final SessionMemberRepository sessionMemberRepository;
    private final MissionSessionRepository missionSessionRepository;
    private final MissionNodeRepository missionNodeRepository;
    private final UserRepository userRepository;

    public InventoryService(
            InventoryItemRepository inventoryItemRepository,
            PlayerInventoryItemRepository playerInventoryItemRepository,
            SessionMemberRepository sessionMemberRepository,
            MissionSessionRepository missionSessionRepository,
            MissionNodeRepository missionNodeRepository,
            UserRepository userRepository
    ) {
        this.inventoryItemRepository = inventoryItemRepository;
        this.playerInventoryItemRepository = playerInventoryItemRepository;
        this.sessionMemberRepository = sessionMemberRepository;
        this.missionSessionRepository = missionSessionRepository;
        this.missionNodeRepository = missionNodeRepository;
        this.userRepository = userRepository;
    }

    private void requireUser(UUID userId) {
        if (userId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "A current session user is required."
            );
        }
    }

    private SessionMember getActiveSessionMember(UUID sessionId, UUID userId) {
        SessionMember member = sessionMemberRepository
                .findBySessionIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "You are not a member of this mission session."
                ));

        if (member.getParticipationStatus() != ParticipationStatus.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not an active member of this mission session."
            );
        }

        return member;
    }

    private MissionSession getActiveSession(UUID sessionId) {
        MissionSession session = missionSessionRepository
                .findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Mission session not found."
                ));

        if (!session.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The mission session is not active."
            );
        }

        return session;
    }

    private MissionSession getActiveSessionForUpdate(UUID sessionId) {
        MissionSession session = missionSessionRepository
                .findByIdForUpdate(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Mission session not found."
                ));

        if (!session.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The mission session is not active."
            );
        }

        return session;
    }

    private InventoryItem getItemFromSessionMission(
            UUID itemId,
            UUID missionVersionId
    ) {
        InventoryItem item = inventoryItemRepository
                .findById(itemId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Inventory item not found."
                ));

        MissionNode node = missionNodeRepository
                .findById(item.getNodeId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Mission node not found."
                ));

        if (!node.getMissionVersionId().equals(missionVersionId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Item does not belong to this mission."
            );
        }

        return item;
    }

    private void validatePlayerIsInItemRoom(
            SessionMember member,
            InventoryItem item
    ) {
        if (member.getCurrentNodeId() == null
                || !member.getCurrentNodeId().equals(item.getNodeId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You must be in this room to collect its items."
            );
        }
    }

    private void validateInventoryCapacity(UUID sessionMemberId) {
        long currentItemCount = playerInventoryItemRepository
                .countBySessionMemberId(sessionMemberId);

        if (currentItemCount >= MAX_INVENTORY_ITEMS) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Your inventory is full (maximum " + MAX_INVENTORY_ITEMS + " items)."
            );
        }
    }

    private void validateItemNotAlreadyCollectedInSession(
            UUID sessionId,
            UUID inventoryItemId
    ) {
        boolean alreadyCollected = playerInventoryItemRepository
                .existsBySessionIdAndInventoryItemId(
                        sessionId,
                        inventoryItemId
                );

        if (alreadyCollected) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This item has already been collected in this session."
            );
        }
    }

    @Transactional(readOnly = true)
    public List<InventoryItemResponse> getPlayerInventory(
            UUID sessionId,
            UUID userId
    ) {
        if (sessionId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Session ID is required."
            );
        }
        requireUser(userId);

        getActiveSession(sessionId);

        SessionMember member = getActiveSessionMember(sessionId, userId);

        List<PlayerInventoryItem> collectedItems =
                playerInventoryItemRepository.findBySessionMemberId(member.getId());

        if (collectedItems.isEmpty()) {
            return List.of();
        }

        List<UUID> itemIds = collectedItems.stream()
                .map(PlayerInventoryItem::getInventoryItemId)
                .distinct()
                .toList();

        Map<UUID, InventoryItem> itemsById = inventoryItemRepository
                .findAllById(itemIds)
                .stream()
                .collect(Collectors.toMap(
                        InventoryItem::getId,
                        Function.identity()
                ));

        return collectedItems.stream()
                .map(playerInventoryItem -> {
                    InventoryItem item = itemsById.get(
                            playerInventoryItem.getInventoryItemId()
                    );
                    if (item == null) {
                        throw new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Inventory item not found."
                        );
                    }

                    return new InventoryItemResponse(
                            item.getId(),
                            item.getItemKey(),
                            item.getTitle(),
                            item.getDescription(),
                            playerInventoryItem.getCollectedAt()
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AvailableInventoryItemResponse> getAvailableItemsInCurrentRoom(
            UUID sessionId,
            UUID userId,
            UUID nodeId
    ) {
        if (sessionId == null || nodeId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Session ID and room ID are required."
            );
        }
        requireUser(userId);

        MissionSession session = getActiveSession(sessionId);

        SessionMember member = getActiveSessionMember(sessionId, userId);

        if (member.getCurrentNodeId() == null
                || !member.getCurrentNodeId().equals(nodeId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You must be in this room to view its items."
            );
        }

        MissionNode node = missionNodeRepository
                .findById(nodeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Mission node not found."
                ));

        if (!node.getMissionVersionId().equals(session.getMissionVersionId())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Room does not belong to this mission."
            );
        }

        List<InventoryItem> items = inventoryItemRepository.findByNodeId(nodeId);
        if (items.isEmpty()) {
            return List.of();
        }

        List<UUID> itemIds = items.stream()
                .map(InventoryItem::getId)
                .toList();

        Map<UUID, PlayerInventoryItem> collectedByItemId =
                playerInventoryItemRepository
                        .findBySessionIdAndInventoryItemIdIn(sessionId, itemIds)
                        .stream()
                        .collect(Collectors.toMap(
                                PlayerInventoryItem::getInventoryItemId,
                                Function.identity(),
                                (first, second) -> first
                        ));

        Map<UUID, String> displayNameByMemberId = resolveCollectorDisplayNames(
                sessionId,
                collectedByItemId.values().stream()
                        .map(PlayerInventoryItem::getSessionMemberId)
                        .collect(Collectors.toSet())
        );

        return items.stream()
                .map(item -> {
                    PlayerInventoryItem collectedRecord =
                            collectedByItemId.get(item.getId());

                    boolean collected = collectedRecord != null;
                    boolean collectedByCurrentPlayer = collected
                            && member.getId().equals(
                            collectedRecord.getSessionMemberId()
                    );
                    String collectorName = collected
                            ? displayNameByMemberId.get(
                            collectedRecord.getSessionMemberId()
                    )
                            : null;

                    return new AvailableInventoryItemResponse(
                            item.getId(),
                            item.getItemKey(),
                            item.getTitle(),
                            item.getDescription(),
                            collected,
                            collectedByCurrentPlayer,
                            collectorName
                    );
                })
                .toList();
    }

    @Transactional
    public InventoryItemResponse collectItem(
            UUID sessionId,
            UUID userId,
            UUID itemId
    ) {
        if (sessionId == null || itemId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Session ID and item ID are required."
            );
        }
        requireUser(userId);

        MissionSession session = getActiveSessionForUpdate(sessionId);

        SessionMember member = getActiveSessionMember(sessionId, userId);

        InventoryItem item = getItemFromSessionMission(
                itemId,
                session.getMissionVersionId()
        );

        validatePlayerIsInItemRoom(member, item);

        validateItemNotAlreadyCollectedInSession(sessionId, item.getId());

        validateInventoryCapacity(member.getId());

        PlayerInventoryItem playerInventoryItem =
                new PlayerInventoryItem(sessionId, member.getId(), item.getId());

        try {
            playerInventoryItem =
                    playerInventoryItemRepository.saveAndFlush(playerInventoryItem);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This item has already been collected in this session."
            );
        }

        // Broadcast shared collection change to all session participants.
        session.incrementStateVersion();
        missionSessionRepository.save(session);

        return new InventoryItemResponse(
                item.getId(),
                item.getItemKey(),
                item.getTitle(),
                item.getDescription(),
                playerInventoryItem.getCollectedAt()
        );
    }

    private Map<UUID, String> resolveCollectorDisplayNames(
            UUID sessionId,
            Set<UUID> collectorMemberIds
    ) {
        if (collectorMemberIds.isEmpty()) {
            return Map.of();
        }

        List<SessionMember> members =
                sessionMemberRepository.findBySessionId(sessionId);

        Map<UUID, UUID> userIdByMemberId = members.stream()
                .filter(member -> collectorMemberIds.contains(member.getId()))
                .collect(Collectors.toMap(
                        SessionMember::getId,
                        SessionMember::getUserId,
                        (first, second) -> first
                ));

        if (userIdByMemberId.isEmpty()) {
            return Map.of();
        }

        Map<UUID, String> displayNameByUserId = userRepository
                .findAllById(userIdByMemberId.values())
                .stream()
                .collect(Collectors.toMap(
                        User::getId,
                        User::getDisplayName,
                        (first, second) -> first
                ));

        return userIdByMemberId.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> displayNameByUserId.getOrDefault(
                                entry.getValue(),
                                "a teammate"
                        )
                ));
    }
}