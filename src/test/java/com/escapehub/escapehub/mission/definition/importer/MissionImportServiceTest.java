package com.escapehub.escapehub.mission.definition.importer;

import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.integration.snapshot.MissionVersionSnapshotPreparationRequestedEvent;
import com.escapehub.escapehub.inventory.repository.InventoryItemRepository;
import com.escapehub.escapehub.mission.definition.entity.Mission;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockCondition;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockRule;
import com.escapehub.escapehub.mission.definition.entity.UnlockConditionType;
import com.escapehub.escapehub.mission.definition.entity.UnlockOperator;
import com.escapehub.escapehub.mission.definition.repository.MissionRepository;
import com.escapehub.escapehub.mission.definition.repository.MissionVersionRepository;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockConditionRepository;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockRuleRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.map.repository.NodeConnectionRepository;
import com.escapehub.escapehub.puzzle.collaborative.repository.PuzzleContributionRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MissionImportServiceTest {

    @Mock
    private MissionRepository missionRepository;

    @Mock
    private MissionVersionRepository missionVersionRepository;

    @Mock
    private MissionNodeRepository missionNodeRepository;

    @Mock
    private NodeConnectionRepository nodeConnectionRepository;

    @Mock
    private PuzzleRepository puzzleRepository;

    @Mock
    private EvidenceRepository evidenceRepository;

    @Mock
    private InventoryItemRepository inventoryItemRepository;

    @Mock
    private NodeUnlockRuleRepository nodeUnlockRuleRepository;

    @Mock
    private NodeUnlockConditionRepository nodeUnlockConditionRepository;

    @Mock
    private MissionDefinitionValidator validator;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PuzzleContributionRepository contributionRepository;


    private MissionImportService importService;

    private final UUID missionId = UUID.randomUUID();
    private final UUID versionId = UUID.randomUUID();

    private Mission mission;

    @BeforeEach
    void setUp() {
        importService = new MissionImportService(
                missionRepository,
                missionVersionRepository,
                missionNodeRepository,
                nodeConnectionRepository,
                puzzleRepository,
                evidenceRepository,
                inventoryItemRepository,
                nodeUnlockRuleRepository,
                nodeUnlockConditionRepository,
                validator,
                eventPublisher,
                contributionRepository
        );

        mission = new Mission();
        mission.setId(missionId);
        mission.setMissionKey("sample");
        mission.setTitle("Sample");
    }

    @Test
    void importMission_persistsExplicitRoomEnvironmentsForSchemaVersion2() {

        String sourceJson = """
                {
                  "schemaVersion": 2,
                  "mission": { "key": "sample", "versionNumber": 3 },
                  "nodes": [
                    { "key": "room-a", "environment": "OFFICE" },
                    { "key": "room-b", "environment": "LIBRARY" },
                    { "key": "room-c", "environment": "VAULT" }
                  ]
                }
                """;

        MissionDefinitionDocument definition = new MissionDefinitionDocument(
                2,
                new MissionDefinitionDocument.MissionData(
                        "sample",
                        "Sample",
                        "A schema v2 test mission.",
                        3
                ),
                List.of(
                        new MissionDefinitionDocument.NodeData(
                                "room-a",
                                "Mysterious Chamber",
                                "First room.",
                                new MissionDefinitionDocument.Position(20, 30),
                                true,
                                " OFFICE "
                        ),
                        new MissionDefinitionDocument.NodeData(
                                "room-b",
                                "Quiet Hall",
                                "Second room.",
                                new MissionDefinitionDocument.Position(50, 50),
                                false,
                                "LIBRARY"
                        ),
                        new MissionDefinitionDocument.NodeData(
                                "room-c",
                                "Hidden Space",
                                "Third room.",
                                new MissionDefinitionDocument.Position(80, 70),
                                false,
                                "VAULT"
                        )
                ),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()
        );

        when(missionRepository.findByMissionKey("sample"))
                .thenReturn(Optional.of(mission));

        when(missionVersionRepository.findByMissionIdAndVersionNumber(missionId, 3))
                .thenReturn(Optional.empty());

        when(missionVersionRepository.saveAndFlush(any(MissionVersion.class)))
                .thenAnswer(invocation -> {
                    MissionVersion version = invocation.getArgument(0);
                    version.setId(versionId);
                    return version;
                });

        when(missionNodeRepository.save(any(MissionNode.class)))
                .thenAnswer(invocation -> {
                    MissionNode node = invocation.getArgument(0);
                    node.setId(UUID.randomUUID());
                    return node;
                });

        MissionVersion importedVersion = importService.importMission(definition, sourceJson);

        assertEquals(2, importedVersion.getSchemaVersion());
        assertEquals(sourceJson, importedVersion.getContentJson());

        ArgumentCaptor<MissionNode> nodeCaptor = ArgumentCaptor.forClass(MissionNode.class);
        verify(missionNodeRepository, times(3)).save(nodeCaptor.capture());

        List<MissionNode> savedNodes = nodeCaptor.getAllValues();
        assertEquals("room-a", savedNodes.get(0).getNodeKey());
        assertEquals("OFFICE", savedNodes.get(0).getEnvironment());
        assertEquals("room-b", savedNodes.get(1).getNodeKey());
        assertEquals("LIBRARY", savedNodes.get(1).getEnvironment());
        assertEquals("room-c", savedNodes.get(2).getNodeKey());
        assertEquals("VAULT", savedNodes.get(2).getEnvironment());
    }

    @Test
    void importMission_keepsInteractionsInTheVersionedJson() {

        String sourceJson = """
                {
                  "schemaVersion": 2,
                  "mission": { "key": "sample", "versionNumber": 4 },
                  "nodes": [ { "key": "room-a", "environment": "OFFICE" } ],
                  "interactions": [
                    {
                      "key": "room-a-desk",
                      "node": "room-a",
                      "anchor": "office.central-desk",
                      "targetType": "PUZZLE",
                      "targetKey": "desk-puzzle",
                      "description": "A cluttered desk."
                    }
                  ]
                }
                """;

        MissionDefinitionDocument definition = new MissionDefinitionDocument(
                2,
                new MissionDefinitionDocument.MissionData(
                        "sample",
                        "Sample",
                        "A schema v2 mission with interactions.",
                        4
                ),
                List.of(
                        new MissionDefinitionDocument.NodeData(
                                "room-a",
                                "Office",
                                "A room.",
                                new MissionDefinitionDocument.Position(50, 50),
                                true,
                                "OFFICE"
                        )
                ),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(
                        new MissionDefinitionDocument.InteractionData(
                                "room-a-desk",
                                "room-a",
                                "office.central-desk",
                                MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                                "desk-puzzle",
                                "A cluttered desk."
                        )
                )
        );

        when(missionRepository.findByMissionKey("sample"))
                .thenReturn(Optional.of(mission));

        when(missionVersionRepository.findByMissionIdAndVersionNumber(missionId, 4))
                .thenReturn(Optional.empty());

        when(missionVersionRepository.saveAndFlush(any(MissionVersion.class)))
                .thenAnswer(invocation -> {
                    MissionVersion version = invocation.getArgument(0);
                    version.setId(versionId);
                    return version;
                });

        when(missionNodeRepository.save(any(MissionNode.class)))
                .thenAnswer(invocation -> {
                    MissionNode node = invocation.getArgument(0);
                    node.setId(UUID.randomUUID());
                    return node;
                });

        MissionVersion importedVersion = importService.importMission(definition, sourceJson);

        assertEquals(sourceJson, importedVersion.getContentJson());
        assertTrue(importedVersion.getContentJson().contains("\"interactions\""));
        assertTrue(importedVersion.getContentJson().contains("office.central-desk"));

        verify(missionNodeRepository, times(1)).save(any(MissionNode.class));
    }

    @Test
    void importMission_keepsNullEnvironmentForSchemaVersion1Compatibility() {

        String sourceJson = "{\"schemaVersion\":1,\"mission\":{\"key\":\"sample\",\"versionNumber\":2}}";

        MissionDefinitionDocument definition = validDefinition();

        when(missionRepository.findByMissionKey("sample"))
                .thenReturn(Optional.of(mission));

        when(missionVersionRepository.findByMissionIdAndVersionNumber(missionId, 2))
                .thenReturn(Optional.empty());

        when(missionVersionRepository.saveAndFlush(any(MissionVersion.class)))
                .thenAnswer(invocation -> {
                    MissionVersion version = invocation.getArgument(0);
                    version.setId(versionId);
                    return version;
                });

        when(missionNodeRepository.save(any(MissionNode.class)))
                .thenAnswer(invocation -> {
                    MissionNode node = invocation.getArgument(0);
                    node.setId(UUID.randomUUID());
                    return node;
                });

        when(nodeUnlockRuleRepository.saveAndFlush(any(NodeUnlockRule.class)))
                .thenAnswer(invocation -> {
                    NodeUnlockRule rule = invocation.getArgument(0);
                    rule.setId(UUID.randomUUID());
                    return rule;
                });

        MissionVersion importedVersion = importService.importMission(definition, sourceJson);

        assertEquals(1, importedVersion.getSchemaVersion());

        ArgumentCaptor<MissionNode> nodeCaptor = ArgumentCaptor.forClass(MissionNode.class);
        verify(missionNodeRepository, times(2)).save(nodeCaptor.capture());

        assertTrue(nodeCaptor.getAllValues().stream().allMatch(node -> node.getEnvironment() == null));
    }

    @Test
    void importMission_persistsUnlockRulesAndConditionsForTheMissionVersion() {

        String sourceJson = "{\"mission\":\"sample\",\"version\":2}";

        MissionDefinitionDocument definition = validDefinition();

        when(missionRepository.findByMissionKey("sample"))
                .thenReturn(Optional.of(mission));

        when(missionVersionRepository.findByMissionIdAndVersionNumber(missionId, 2))
                .thenReturn(Optional.empty());

        when(missionVersionRepository.saveAndFlush(any(MissionVersion.class)))
                .thenAnswer(invocation -> {
                    MissionVersion version = invocation.getArgument(0);
                    version.setId(versionId);
                    return version;
                });

        when(missionNodeRepository.save(any(MissionNode.class)))
                .thenAnswer(invocation -> {
                    MissionNode node = invocation.getArgument(0);
                    node.setId(UUID.randomUUID());
                    return node;
                });

        when(nodeUnlockRuleRepository.saveAndFlush(any(NodeUnlockRule.class)))
                .thenAnswer(invocation -> {
                    NodeUnlockRule rule = invocation.getArgument(0);
                    rule.setId(UUID.randomUUID());
                    return rule;
                });

        List<NodeUnlockCondition> savedConditions = new ArrayList<>();

        doAnswer(invocation -> {
            Iterable<NodeUnlockCondition> conditions = invocation.getArgument(0);
            conditions.forEach(savedConditions::add);
            return savedConditions;
        }).when(nodeUnlockConditionRepository).saveAll(any());

        MissionVersion importedVersion = importService.importMission(
                definition,
                sourceJson
        );

        assertEquals(versionId, importedVersion.getId());

        ArgumentCaptor<NodeUnlockRule> ruleCaptor =
                ArgumentCaptor.forClass(NodeUnlockRule.class);

        verify(nodeUnlockRuleRepository, times(2))
                .saveAndFlush(ruleCaptor.capture());

        List<NodeUnlockRule> savedRules = ruleCaptor.getAllValues();

        assertEquals(2, savedRules.size());

        assertEquals(
                versionId,
                savedRules.get(0).getMissionVersionId()
        );

        assertEquals(
                UnlockOperator.AND,
                savedRules.get(0).getOperator()
        );

        assertEquals(
                UnlockOperator.OR,
                savedRules.get(1).getOperator()
        );

        assertEquals(
                savedRules.get(0).getTargetNodeId(),
                savedRules.get(1).getTargetNodeId()
        );

        assertEquals(3, savedConditions.size());

        assertEquals(
                UnlockConditionType.EVIDENCE_DISCOVERED,
                savedConditions.get(0).getConditionType()
        );

        assertEquals(
                "catalogue-card",
                savedConditions.get(0).getReferenceKey()
        );

        assertEquals(
                UnlockConditionType.EVIDENCE_DISCOVERED,
                savedConditions.get(1).getConditionType()
        );

        assertEquals(
                "signed-note",
                savedConditions.get(1).getReferenceKey()
        );

        assertEquals(
                UnlockConditionType.PUZZLE_SOLVED,
                savedConditions.get(2).getConditionType()
        );

        assertEquals(
                "archive-code",
                savedConditions.get(2).getReferenceKey()
        );

        assertEquals(
                savedRules.get(0).getId(),
                savedConditions.get(0).getNodeUnlockRuleId()
        );

        assertEquals(
                savedRules.get(0).getId(),
                savedConditions.get(1).getNodeUnlockRuleId()
        );

        assertEquals(
                savedRules.get(1).getId(),
                savedConditions.get(2).getNodeUnlockRuleId()
        );

        verify(eventPublisher).publishEvent(
                new MissionVersionSnapshotPreparationRequestedEvent(versionId)
        );
    }

    @Test
    void importMission_persistsExternalDataPuzzleConfiguration() {

        String sourceJson = "{\"mission\":\"sample\",\"version\":2}";

        ExternalDataPuzzleConfiguration externalConfig =
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                        "Napoleon Bonaparte",
                        "Napoleon Bonaparte",
                        List.of("Napoleon", "Napoleon I"),
                        true
                );

        MissionDefinitionDocument definition = new MissionDefinitionDocument(
                1,
                new MissionDefinitionDocument.MissionData(
                        "sample",
                        "Sample",
                        "A test mission.",
                        2
                ),
                List.of(
                        new MissionDefinitionDocument.NodeData(
                                "entry",
                                "Entry",
                                "Start",
                                new MissionDefinitionDocument.Position(50, 10),
                                true
                        ),
                        new MissionDefinitionDocument.NodeData(
                                "vault",
                                "Vault",
                                "Locked room",
                                new MissionDefinitionDocument.Position(50, 90),
                                false
                        )
                ),
                List.of(),
                List.of(
                        new MissionDefinitionDocument.PuzzleData(
                                "napoleon",
                                "entry",
                                "Identify the historical figure.",
                                null,
                                false,
                                List.of(),
                                PuzzleType.EXTERNAL_DATA,
                                externalConfig
                        )
                ),
                List.of(),
                List.of(),
                List.of()
        );

        when(missionRepository.findByMissionKey("sample"))
                .thenReturn(Optional.of(mission));

        when(missionVersionRepository.findByMissionIdAndVersionNumber(missionId, 2))
                .thenReturn(Optional.empty());

        when(missionVersionRepository.saveAndFlush(any(MissionVersion.class)))
                .thenAnswer(invocation -> {
                    MissionVersion version = invocation.getArgument(0);
                    version.setId(versionId);
                    return version;
                });

        when(missionNodeRepository.save(any(MissionNode.class)))
                .thenAnswer(invocation -> {
                    MissionNode node = invocation.getArgument(0);
                    node.setId(UUID.randomUUID());
                    return node;
                });

        importService.importMission(definition, sourceJson);

        ArgumentCaptor<Puzzle> puzzleCaptor =
                ArgumentCaptor.forClass(Puzzle.class);

        verify(puzzleRepository).save(puzzleCaptor.capture());

        Puzzle savedPuzzle = puzzleCaptor.getValue();

        assertEquals(PuzzleType.EXTERNAL_DATA, savedPuzzle.getType());
        assertEquals("WIKIDATA", savedPuzzle.getExternalSource());
        assertEquals("Napoleon Bonaparte", savedPuzzle.getExternalQuery());
        assertEquals("Napoleon Bonaparte", savedPuzzle.getExternalExpectedAnswer());
        assertEquals(
                Set.of("Napoleon", "Napoleon I"),
                savedPuzzle.getExternalAcceptedAnswers()
        );
        assertTrue(savedPuzzle.isExternalCaseInsensitive());

        verify(eventPublisher).publishEvent(
                new MissionVersionSnapshotPreparationRequestedEvent(versionId)
        );
    }

    @Test
    void importMission_allowsMultipleVersionsOfTheSameMission() {

        when(missionRepository.findByMissionKey("sample"))
                .thenReturn(Optional.of(mission));

        when(missionVersionRepository.findByMissionIdAndVersionNumber(
                missionId, 1
        )).thenReturn(Optional.empty());

        when(missionVersionRepository.findByMissionIdAndVersionNumber(
                missionId, 2
        )).thenReturn(Optional.empty());

        when(missionVersionRepository.saveAndFlush(any(MissionVersion.class)))
                .thenAnswer(invocation -> {
                    MissionVersion version = invocation.getArgument(0);
                    version.setId(UUID.randomUUID());
                    return version;
                });

        MissionVersion firstVersion = importService.importMission(
                emptyDefinition(1),
                "{\"mission\":\"sample\",\"version\":1}"
        );

        MissionVersion secondVersion = importService.importMission(
                emptyDefinition(2),
                "{\"mission\":\"sample\",\"version\":2}"
        );

        assertNotNull(firstVersion.getId());
        assertNotNull(secondVersion.getId());
        assertNotEquals(firstVersion.getId(), secondVersion.getId());

        ArgumentCaptor<MissionVersion> captor =
                ArgumentCaptor.forClass(MissionVersion.class);

        verify(missionVersionRepository, times(2))
                .saveAndFlush(captor.capture());

        assertEquals(
                Set.of(1, 2),
                captor.getAllValues()
                        .stream()
                        .map(MissionVersion::getVersionNumber)
                        .collect(java.util.stream.Collectors.toSet())
        );

        assertTrue(
                captor.getAllValues()
                        .stream()
                        .allMatch(version -> version.getMission() == mission)
        );

        verify(missionRepository, times(2))
                .findByMissionKey("sample");
    }

    @Test
    void importMission_rejectsDifferentContentForAnExistingVersion() {

        String originalJson = "{\"mission\":\"sample\",\"version\":2}";
        String changedJson = """
            {
              "mission": "sample",
              "version": 2,
              "description": "Changed content"
            }
            """;

        MissionVersion existingVersion = new MissionVersion();
        existingVersion.setId(versionId);
        existingVersion.setContentJson(originalJson);

        when(missionRepository.findByMissionKey("sample"))
                .thenReturn(Optional.of(mission));

        when(missionVersionRepository.findByMissionIdAndVersionNumber(
                missionId, 2
        )).thenReturn(Optional.of(existingVersion));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> importService.importMission(
                        validDefinition(),
                        changedJson
                )
        );

        assertTrue(exception.getMessage().contains("already exists"));
        assertTrue(exception.getMessage().contains("Create a new version"));

        verify(missionVersionRepository, never())
                .saveAndFlush(any(MissionVersion.class));

        verify(missionNodeRepository, never())
                .save(any(MissionNode.class));

        verify(eventPublisher, never()).publishEvent(any());
    }

    private MissionDefinitionDocument emptyDefinition(int versionNumber) {
        return new MissionDefinitionDocument(
                1,
                new MissionDefinitionDocument.MissionData(
                        "sample",
                        "Sample",
                        "A test mission.",
                        versionNumber
                ),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()
        );
    }

    @Test
    void importMission_sameVersionAndSameJsonRequestsSnapshotPreparationAgain() {

        String sourceJson = "{\"mission\":\"sample\",\"version\":2}";

        MissionVersion existingVersion = new MissionVersion();
        existingVersion.setId(versionId);
        existingVersion.setContentJson(sourceJson);

        when(missionRepository.findByMissionKey("sample"))
                .thenReturn(Optional.of(mission));

        when(missionVersionRepository.findByMissionIdAndVersionNumber(missionId, 2))
                .thenReturn(Optional.of(existingVersion));

        MissionVersion returnedVersion = importService.importMission(
                validDefinition(),
                sourceJson
        );

        assertSame(existingVersion, returnedVersion);

        verify(nodeUnlockRuleRepository, never())
                .saveAndFlush(any(NodeUnlockRule.class));

        verify(nodeUnlockConditionRepository, never())
                .saveAll(any());

        verify(missionNodeRepository, never())
                .save(any(MissionNode.class));

        // Re-importing identical content must retry snapshot preparation.
        verify(eventPublisher).publishEvent(
                new MissionVersionSnapshotPreparationRequestedEvent(versionId)
        );
    }

    private MissionDefinitionDocument validDefinition() {
        return new MissionDefinitionDocument(
                1,
                new MissionDefinitionDocument.MissionData(
                        "sample",
                        "Sample",
                        "A test mission.",
                        2
                ),
                List.of(
                        new MissionDefinitionDocument.NodeData(
                                "entry",
                                "Entry",
                                "Start",
                                new MissionDefinitionDocument.Position(50, 10),
                                true
                        ),
                        new MissionDefinitionDocument.NodeData(
                                "vault",
                                "Vault",
                                "Locked room",
                                new MissionDefinitionDocument.Position(50, 90),
                                false
                        )
                ),
                List.of(),
                List.of(
                        new MissionDefinitionDocument.PuzzleData(
                                "archive-code",
                                "entry",
                                "Enter the code",
                                "B-1894",
                                false
                        )
                ),
                List.of(
                        new MissionDefinitionDocument.EvidenceData(
                                "catalogue-card",
                                "entry",
                                "Catalogue Card",
                                "Card"
                        ),
                        new MissionDefinitionDocument.EvidenceData(
                                "signed-note",
                                "entry",
                                "Signed Note",
                                "Note"
                        )
                ),
                List.of(),
                List.of(
                        new MissionDefinitionDocument.UnlockRuleData(
                                "vault",
                                "AND",
                                List.of(
                                        new MissionDefinitionDocument.UnlockConditionData(
                                                "EVIDENCE_DISCOVERED",
                                                "catalogue-card"
                                        ),
                                        new MissionDefinitionDocument.UnlockConditionData(
                                                "EVIDENCE_DISCOVERED",
                                                "signed-note"
                                        )
                                )
                        ),
                        new MissionDefinitionDocument.UnlockRuleData(
                                "vault",
                                "OR",
                                List.of(
                                        new MissionDefinitionDocument.UnlockConditionData(
                                                "PUZZLE_SOLVED",
                                                "archive-code"
                                        )
                                )
                        )
                )
        );
    }
}