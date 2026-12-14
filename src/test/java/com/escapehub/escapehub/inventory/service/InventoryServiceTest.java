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
import com.escapehub.escapehub.user.entity.UserRole;
import com.escapehub.escapehub.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryItemRepository inventoryItemRepository;

    @Mock
    private PlayerInventoryItemRepository playerInventoryItemRepository;

    @Mock
    private SessionMemberRepository sessionMemberRepository;

    @Mock
    private MissionSessionRepository missionSessionRepository;

    @Mock
    private MissionNodeRepository missionNodeRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private InventoryService inventoryService;

    @Test
    void collectItemSuccessfully() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID sessionMemberId = UUID.randomUUID();
        UUID missionVersionId = UUID.randomUUID();
        UUID nodeId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);
        when(session.isActive()).thenReturn(true);
        when(session.getMissionVersionId()).thenReturn(missionVersionId);

        SessionMember member = mock(SessionMember.class);
        when(member.getId()).thenReturn(sessionMemberId);
        when(member.getParticipationStatus()).thenReturn(ParticipationStatus.ACTIVE);
        when(member.getCurrentNodeId()).thenReturn(nodeId);

        InventoryItem item = new InventoryItem();
        item.setId(itemId);
        item.setNodeId(nodeId);
        item.setItemKey("key");
        item.setTitle("Key");
        item.setDescription("A small key");

        MissionNode node = mock(MissionNode.class);
        when(node.getMissionVersionId()).thenReturn(missionVersionId);

        when(missionSessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));
        when(sessionMemberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));
        when(inventoryItemRepository.findById(itemId))
                .thenReturn(Optional.of(item));
        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));
        when(playerInventoryItemRepository.existsBySessionIdAndInventoryItemId(
                sessionId, itemId
        )).thenReturn(false);
        when(playerInventoryItemRepository.countBySessionMemberId(sessionMemberId))
                .thenReturn(0L);
        when(playerInventoryItemRepository.saveAndFlush(any(PlayerInventoryItem.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryItemResponse response =
                inventoryService.collectItem(sessionId, userId, itemId);

        assertNotNull(response);
        assertEquals(itemId, response.getId());
        assertEquals("Key", response.getTitle());

        verify(playerInventoryItemRepository).saveAndFlush(any(PlayerInventoryItem.class));
        verify(session).incrementStateVersion();
        verify(missionSessionRepository).save(session);
    }

    @Test
    void secondPlayerCannotCollectItemAlreadyCollectedInSession() {
        UUID sessionId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        UUID missionVersionId = UUID.randomUUID();
        UUID nodeId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);
        when(session.isActive()).thenReturn(true);
        when(session.getMissionVersionId()).thenReturn(missionVersionId);

        SessionMember secondMember = mock(SessionMember.class);
        when(secondMember.getParticipationStatus()).thenReturn(ParticipationStatus.ACTIVE);
        when(secondMember.getCurrentNodeId()).thenReturn(nodeId);

        InventoryItem item = new InventoryItem();
        item.setId(itemId);
        item.setNodeId(nodeId);
        item.setItemKey("brass-key");
        item.setTitle("Brass Key");

        MissionNode node = mock(MissionNode.class);
        when(node.getMissionVersionId()).thenReturn(missionVersionId);

        when(missionSessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));
        when(sessionMemberRepository.findBySessionIdAndUserId(sessionId, secondUserId))
                .thenReturn(Optional.of(secondMember));
        when(inventoryItemRepository.findById(itemId))
                .thenReturn(Optional.of(item));
        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));
        when(playerInventoryItemRepository.existsBySessionIdAndInventoryItemId(
                sessionId, itemId
        )).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> inventoryService.collectItem(sessionId, secondUserId, itemId)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(playerInventoryItemRepository, never()).saveAndFlush(any());
        verify(session, never()).incrementStateVersion();
    }

    @Test
    void outsiderCannotCollectItem() {
        UUID sessionId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);
        when(session.isActive()).thenReturn(true);

        when(missionSessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));
        when(sessionMemberRepository.findBySessionIdAndUserId(sessionId, outsiderId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> inventoryService.collectItem(sessionId, outsiderId, itemId)
        );

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verifyNoInteractions(inventoryItemRepository, playerInventoryItemRepository);
    }

    @Test
    void roomItemsShowTeammateCollectionState() {
        UUID sessionId = UUID.randomUUID();
        UUID firstUserId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        UUID firstMemberId = UUID.randomUUID();
        UUID secondMemberId = UUID.randomUUID();
        UUID missionVersionId = UUID.randomUUID();
        UUID nodeId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);
        when(session.isActive()).thenReturn(true);
        when(session.getMissionVersionId()).thenReturn(missionVersionId);

        SessionMember firstMember = new SessionMember(sessionId, firstUserId);
        firstMember.setId(firstMemberId);
        firstMember.setCurrentNodeId(nodeId);

        SessionMember secondMember = new SessionMember(sessionId, secondUserId);
        secondMember.setId(secondMemberId);
        secondMember.setCurrentNodeId(nodeId);

        MissionNode node = mock(MissionNode.class);
        when(node.getMissionVersionId()).thenReturn(missionVersionId);

        InventoryItem item = new InventoryItem();
        item.setId(itemId);
        item.setNodeId(nodeId);
        item.setItemKey("brass-key");
        item.setTitle("Brass Key");
        item.setDescription("A small brass key");

        PlayerInventoryItem collectedRecord =
                new PlayerInventoryItem(sessionId, firstMemberId, itemId);

        User firstUser = new User("Alice", UserRole.PLAYER);
        firstUser.setId(firstUserId);

        when(missionSessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));
        when(sessionMemberRepository.findBySessionIdAndUserId(sessionId, secondUserId))
                .thenReturn(Optional.of(secondMember));
        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));
        when(inventoryItemRepository.findByNodeId(nodeId))
                .thenReturn(List.of(item));
        when(playerInventoryItemRepository.findBySessionIdAndInventoryItemIdIn(
                sessionId, List.of(itemId)
        )).thenReturn(List.of(collectedRecord));
        when(sessionMemberRepository.findBySessionId(sessionId))
                .thenReturn(List.of(firstMember, secondMember));
        when(userRepository.findAllById(any()))
                .thenReturn(List.of(firstUser));

        List<AvailableInventoryItemResponse> responses =
                inventoryService.getAvailableItemsInCurrentRoom(sessionId, secondUserId, nodeId);

        assertEquals(1, responses.size());
        AvailableInventoryItemResponse response = responses.getFirst();
        assertTrue(response.isCollected());
        assertFalse(response.isCollectedByCurrentPlayer());
        assertEquals("Alice", response.getCollectedByDisplayName());
    }
}