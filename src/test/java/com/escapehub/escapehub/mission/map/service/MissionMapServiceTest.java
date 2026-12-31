package com.escapehub.escapehub.mission.map.service;

import com.escapehub.escapehub.mission.map.dto.MapResponse;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.entity.NodeConnection;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.map.repository.NodeConnectionRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.entity.UserRole;
import com.escapehub.escapehub.user.repository.UserRepository;
import com.escapehub.escapehub.mission.map.dto.MapPlayerResponse;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.service.RoomProgressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MissionMapServiceTest {

    @Mock
    private MissionSessionRepository sessionRepository;
    @Mock
    private SessionMemberRepository memberRepository;
    @Mock
    private MissionNodeRepository missionNodeRepository;
    @Mock
    private NodeConnectionRepository nodeConnectionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RoomProgressService roomProgressService;

    private MissionMapService mapService;

    private final UUID sessionId = UUID.randomUUID();
    private final UUID missionVersionId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mapService = new MissionMapService(
                sessionRepository,
                memberRepository,
                missionNodeRepository,
                nodeConnectionRepository,
                userRepository,
                roomProgressService
        );
    }

    private MissionNode createNode(UUID id, String key, String title, int x, int y, boolean starting) {
        MissionNode node = new MissionNode();
        node.setId(id);
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey(key);
        node.setTitle(title);
        node.setDescription("Description for " + title);
        node.setMapX(x);
        node.setMapY(y);
        node.setStartingNode(starting);
        return node;
    }

    private NodeConnection createConnection(UUID sourceId, UUID targetId) {
        NodeConnection connection = new NodeConnection();
        connection.setId(UUID.randomUUID());
        connection.setSourceNodeId(sourceId);
        connection.setTargetNodeId(targetId);
        return connection;
    }

    @Test
    void getMapReturnsNodesConnectionsAndCurrentLocation() {
        UUID startNodeId = UUID.randomUUID();
        UUID libraryNodeId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        SessionMember member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(startNodeId);

        MissionNode startNode = createNode(startNodeId, "entry", "Entry Hall", 100, 100, true);
        MissionNode libraryNode = createNode(libraryNodeId, "library", "Library", 300, 150, false);
        NodeConnection connection = createConnection(startNodeId, libraryNodeId);

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId)).thenReturn(Optional.of(member));
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(startNode, libraryNode));
        when(nodeConnectionRepository.findBySourceNodeIdIn(List.of(startNodeId, libraryNodeId)))
                .thenReturn(List.of(connection));

        MapResponse response = mapService.getMap(sessionId, userId);

        assertEquals(sessionId, response.sessionId());
        assertEquals(missionVersionId, response.missionVersionId());
        assertEquals(startNodeId, response.currentNodeId());
        assertEquals(2, response.nodes().size());
        assertEquals(1, response.connections().size());
        assertTrue(response.nodes().getFirst().connectedNodeIds().contains(libraryNodeId));
        assertTrue(response.nodes().getLast().connectedNodeIds().contains(startNodeId));
    }

    @Test
    void getMapReturnsLocationsOfAllActivePlayers() {
        UUID startNodeId = UUID.randomUUID();
        UUID libraryNodeId = UUID.randomUUID();

        UUID teammateId = UUID.randomUUID();
        UUID departedPlayerId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.TEAM, UUID.randomUUID(), userId);
        session.setId(sessionId);

        SessionMember currentMember = new SessionMember(sessionId, userId);
        currentMember.setCurrentNodeId(startNodeId);

        SessionMember teammate = new SessionMember(sessionId, teammateId);
        teammate.setCurrentNodeId(libraryNodeId);

        SessionMember departedPlayer = new SessionMember(sessionId, departedPlayerId);
        departedPlayer.setCurrentNodeId(startNodeId);
        departedPlayer.setParticipationStatus(ParticipationStatus.LEFT);

        User currentUser = new User("Current Player", UserRole.PLAYER);
        currentUser.setId(userId);

        User teammateUser = new User("Teammate", UserRole.PLAYER);
        teammateUser.setId(teammateId);

        MissionNode startNode = createNode(startNodeId, "entry", "Archive", 50, 12, true);
        MissionNode libraryNode = createNode(libraryNodeId, "library", "Library", 20, 52, false);

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(currentMember));

        when(memberRepository.findBySessionId(sessionId))
                .thenReturn(List.of(currentMember, teammate, departedPlayer));

        when(userRepository.findAllById(List.of(userId, teammateId)))
                .thenReturn(List.of(currentUser, teammateUser));

        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(startNode, libraryNode));

        when(nodeConnectionRepository.findBySourceNodeIdIn(List.of(startNodeId, libraryNodeId)))
                .thenReturn(List.of(createConnection(startNodeId, libraryNodeId)));

        MapResponse response = mapService.getMap(sessionId, userId);

        assertEquals(2, response.players().size());

        MapPlayerResponse currentPlayer = response.players().stream()
                .filter(MapPlayerResponse::currentPlayer)
                .findFirst()
                .orElseThrow();

        assertEquals(userId, currentPlayer.userId());
        assertEquals("Current Player", currentPlayer.displayName());
        assertEquals(startNodeId, currentPlayer.currentNodeId());

        MapPlayerResponse otherPlayer = response.players().stream()
                .filter(player -> player.userId().equals(teammateId))
                .findFirst()
                .orElseThrow();

        assertEquals("Teammate", otherPlayer.displayName());
        assertEquals(libraryNodeId, otherPlayer.currentNodeId());
        assertFalse(otherPlayer.currentPlayer());

        assertTrue(response.players().stream()
                .noneMatch(player -> player.userId().equals(departedPlayerId)));
    }

    @Test
    void getMapRejectsNonSessionMember() {
        UUID outsiderId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, outsiderId)).thenReturn(Optional.empty());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> mapService.getMap(sessionId, outsiderId)
        );

        assertEquals(SessionException.Reason.NOT_A_SESSION_MEMBER, exception.getReason());
    }

    @Test
    void movePlayerToConnectedNodeUpdatesCurrentNodeId() {
        UUID startNodeId = UUID.randomUUID();
        UUID targetNodeId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        SessionMember member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(startNodeId);

        MissionNode startNode = createNode(startNodeId, "entry", "Entry Hall", 100, 100, true);
        MissionNode targetNode = createNode(targetNodeId, "library", "Library", 300, 150, false);
        NodeConnection connection = createConnection(startNodeId, targetNodeId);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId)).thenReturn(Optional.of(member));
        when(missionNodeRepository.findById(targetNodeId)).thenReturn(Optional.of(targetNode));
        when(nodeConnectionRepository.existsBySourceNodeIdAndTargetNodeId(startNodeId, targetNodeId))
                .thenReturn(true);
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(startNode, targetNode));
        when(nodeConnectionRepository.findBySourceNodeIdIn(List.of(startNodeId, targetNodeId)))
                .thenReturn(List.of(connection));
        when(roomProgressService.isNodeUnlocked(sessionId, missionVersionId, targetNodeId))
                .thenReturn(true);

        MapResponse response = mapService.movePlayer(sessionId, targetNodeId, userId);

        assertEquals(targetNodeId, member.getCurrentNodeId());
        assertEquals(targetNodeId, response.currentNodeId());
        verify(memberRepository).save(member);
        verify(roomProgressService).recordNodeVisit(sessionId, targetNodeId);
    }

    @Test
    void movePlayerReturnsUpdatedPositionsForTeam() {
        UUID startNodeId = UUID.randomUUID();
        UUID targetNodeId = UUID.randomUUID();
        UUID teammateId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.TEAM, UUID.randomUUID(), userId);
        session.setId(sessionId);

        SessionMember member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(startNodeId);

        SessionMember teammate = new SessionMember(sessionId, teammateId);
        teammate.setCurrentNodeId(startNodeId);

        User currentUser = new User("Current Player", UserRole.PLAYER);
        currentUser.setId(userId);
        User teammateUser = new User("Teammate", UserRole.PLAYER);
        teammateUser.setId(teammateId);

        MissionNode startNode = createNode(startNodeId, "entry", "Entry Hall", 100, 100, true);
        MissionNode targetNode = createNode(targetNodeId, "library", "Library", 300, 150, false);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId)).thenReturn(Optional.of(member));
        when(missionNodeRepository.findById(targetNodeId)).thenReturn(Optional.of(targetNode));
        when(nodeConnectionRepository.existsBySourceNodeIdAndTargetNodeId(startNodeId, targetNodeId))
                .thenReturn(true);
        when(roomProgressService.isNodeUnlocked(sessionId, missionVersionId, targetNodeId))
                .thenReturn(true);
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(startNode, targetNode));
        when(nodeConnectionRepository.findBySourceNodeIdIn(List.of(startNodeId, targetNodeId)))
                .thenReturn(List.of(createConnection(startNodeId, targetNodeId)));
        when(memberRepository.findBySessionId(sessionId)).thenReturn(List.of(member, teammate));
        when(userRepository.findAllById(List.of(userId, teammateId)))
                .thenReturn(List.of(currentUser, teammateUser));

        MapResponse response = mapService.movePlayer(sessionId, targetNodeId, userId);

        MapPlayerResponse movedPlayer = response.players().stream()
                .filter(MapPlayerResponse::currentPlayer)
                .findFirst()
                .orElseThrow();
        MapPlayerResponse otherPlayer = response.players().stream()
                .filter(player -> player.userId().equals(teammateId))
                .findFirst()
                .orElseThrow();

        assertEquals(targetNodeId, movedPlayer.currentNodeId());
        assertEquals(startNodeId, otherPlayer.currentNodeId());
        assertFalse(otherPlayer.currentPlayer());
    }

    @Test
    void movePlayerToReverseConnectedNodeUpdatesCurrentNodeId() {
        UUID startNodeId = UUID.randomUUID();
        UUID libraryNodeId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        SessionMember member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(libraryNodeId);

        MissionNode startNode = createNode(startNodeId, "entry", "Entry Hall", 100, 100, true);
        MissionNode libraryNode = createNode(libraryNodeId, "library", "Library", 300, 150, false);
        NodeConnection connection = createConnection(startNodeId, libraryNodeId);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId)).thenReturn(Optional.of(member));
        when(missionNodeRepository.findById(startNodeId)).thenReturn(Optional.of(startNode));
        when(nodeConnectionRepository.existsBySourceNodeIdAndTargetNodeId(libraryNodeId, startNodeId))
                .thenReturn(false);
        when(nodeConnectionRepository.existsBySourceNodeIdAndTargetNodeId(startNodeId, libraryNodeId))
                .thenReturn(true);
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(startNode, libraryNode));
        when(nodeConnectionRepository.findBySourceNodeIdIn(List.of(startNodeId, libraryNodeId)))
                .thenReturn(List.of(connection));
        when(roomProgressService.isNodeUnlocked(sessionId, missionVersionId, startNodeId))
                .thenReturn(true);

        MapResponse response = mapService.movePlayer(sessionId, startNodeId, userId);

        assertEquals(startNodeId, member.getCurrentNodeId());
        assertEquals(startNodeId, response.currentNodeId());
        verify(memberRepository).save(member);
        verify(roomProgressService).recordNodeVisit(sessionId, startNodeId);
    }

    @Test
    void movePlayerToDisconnectedNodeIsRejected() {
        UUID startNodeId = UUID.randomUUID();
        UUID farNodeId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        SessionMember member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(startNodeId);

        MissionNode farNode = createNode(farNodeId, "vault", "Secret Vault", 500, 400, false);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId)).thenReturn(Optional.of(member));
        when(missionNodeRepository.findById(farNodeId)).thenReturn(Optional.of(farNode));
        when(nodeConnectionRepository.existsBySourceNodeIdAndTargetNodeId(startNodeId, farNodeId))
                .thenReturn(false);
        when(nodeConnectionRepository.existsBySourceNodeIdAndTargetNodeId(farNodeId, startNodeId))
                .thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> mapService.movePlayer(sessionId, farNodeId, userId)
        );

        assertEquals(SessionException.Reason.NODE_NOT_CONNECTED, exception.getReason());
        assertEquals(startNodeId, member.getCurrentNodeId());
        verify(memberRepository, never()).save(any());
    }

    @Test
    void movePlayerToNodeOfDifferentMissionVersionIsRejected() {
        UUID startNodeId = UUID.randomUUID();
        UUID otherMissionNodeId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        SessionMember member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(startNodeId);

        MissionNode otherMissionNode = new MissionNode();
        otherMissionNode.setId(otherMissionNodeId);
        otherMissionNode.setMissionVersionId(UUID.randomUUID());

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId)).thenReturn(Optional.of(member));
        when(missionNodeRepository.findById(otherMissionNodeId)).thenReturn(Optional.of(otherMissionNode));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> mapService.movePlayer(sessionId, otherMissionNodeId, userId)
        );

        assertEquals(SessionException.Reason.NODE_NOT_FOUND, exception.getReason());
        verify(memberRepository, never()).save(any());
    }

    @Test
    void movePlayerInInactiveSessionIsRejected() {
        UUID targetNodeId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);
        session.setStatus(MissionSessionStatus.ABANDONED);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> mapService.movePlayer(sessionId, targetNodeId, userId)
        );

        assertEquals(SessionException.Reason.SESSION_NOT_ACTIVE, exception.getReason());
        verify(memberRepository, never()).save(any());
    }
    @Test
    void movePlayerToLockedConnectedNodeIsRejected() {
        UUID startNodeId = UUID.randomUUID();
        UUID lockedNodeId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        SessionMember member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(startNodeId);

        MissionNode lockedNode = createNode(lockedNodeId, "library", "Old Library", 20, 52, false);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId)).thenReturn(Optional.of(member));
        when(missionNodeRepository.findById(lockedNodeId)).thenReturn(Optional.of(lockedNode));
        when(nodeConnectionRepository.existsBySourceNodeIdAndTargetNodeId(startNodeId, lockedNodeId))
                .thenReturn(true);
        when(roomProgressService.isNodeUnlocked(sessionId, missionVersionId, lockedNodeId))
                .thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> mapService.movePlayer(sessionId, lockedNodeId, userId)
        );

        assertEquals(SessionException.Reason.NODE_LOCKED, exception.getReason());
        assertEquals(startNodeId, member.getCurrentNodeId());
        verify(memberRepository, never()).save(any());
        verify(roomProgressService, never()).recordNodeVisit(any(), any());
    }

    @Test
    void getMapReturnsSharedProgressAndUnlockStatusesWhileKeepingPlayerPositionsIndependent() {
        UUID startNodeId = UUID.randomUUID();
        UUID libraryNodeId = UUID.randomUUID();
        UUID teammateId = UUID.randomUUID();

        MissionSession session = new MissionSession(missionVersionId, SessionMode.TEAM, UUID.randomUUID(), userId);
        session.setId(sessionId);

        SessionMember playerOne = new SessionMember(sessionId, userId);
        playerOne.setCurrentNodeId(startNodeId);

        SessionMember playerTwo = new SessionMember(sessionId, teammateId);
        playerTwo.setCurrentNodeId(libraryNodeId);

        MissionNode startNode = createNode(startNodeId, "entry", "Central Archive", 50, 12, true);
        MissionNode libraryNode = createNode(libraryNodeId, "library", "Old Library", 20, 52, false);
        List<MissionNode> nodes = List.of(startNode, libraryNode);

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userId)).thenReturn(Optional.of(playerOne));
        when(memberRepository.findBySessionIdAndUserId(sessionId, teammateId)).thenReturn(Optional.of(playerTwo));
        when(missionNodeRepository.findByMissionVersionId(missionVersionId)).thenReturn(nodes);
        when(nodeConnectionRepository.findBySourceNodeIdIn(List.of(startNodeId, libraryNodeId)))
                .thenReturn(List.of(createConnection(startNodeId, libraryNodeId)));
        when(roomProgressService.getNodeStatuses(sessionId, List.of(startNodeId, libraryNodeId)))
                .thenReturn(Map.of(
                        startNodeId, NodeProgressStatus.COMPLETED,
                        libraryNodeId, NodeProgressStatus.IN_PROGRESS
                ));
        when(roomProgressService.getNodeUnlockStatuses(sessionId, missionVersionId, nodes))
                .thenReturn(Map.of(
                        startNodeId, true,
                        libraryNodeId, true
                ));

        MapResponse mapForPlayerOne = mapService.getMap(sessionId, userId);
        MapResponse mapForPlayerTwo = mapService.getMap(sessionId, teammateId);

        assertEquals(startNodeId, mapForPlayerOne.currentNodeId());
        assertEquals(libraryNodeId, mapForPlayerTwo.currentNodeId());

        assertEquals(NodeProgressStatus.COMPLETED, mapForPlayerOne.nodes().getFirst().progressStatus());
        assertEquals(NodeProgressStatus.COMPLETED, mapForPlayerTwo.nodes().getFirst().progressStatus());
        assertEquals(NodeProgressStatus.IN_PROGRESS, mapForPlayerOne.nodes().getLast().progressStatus());
        assertEquals(NodeProgressStatus.IN_PROGRESS, mapForPlayerTwo.nodes().getLast().progressStatus());
        assertTrue(mapForPlayerOne.nodes().getLast().unlocked());
        assertTrue(mapForPlayerTwo.nodes().getLast().unlocked());
    }
}