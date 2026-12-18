package com.escapehub.escapehub.mission.definition;

import com.escapehub.escapehub.mission.definition.dto.MissionSummaryResponse;
import com.escapehub.escapehub.mission.definition.entity.Mission;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.repository.MissionRepository;
import com.escapehub.escapehub.mission.definition.repository.MissionVersionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MissionServiceTest {

    @Mock
    private MissionRepository missionRepository;

    @Mock
    private MissionVersionRepository missionVersionRepository;

    @InjectMocks
    private MissionService missionService;

    @Test
    void getAvailableMissions_returnsMissionsWithLatestVersion() {
        UUID missionId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();

        Mission mission = new Mission();
        mission.setId(missionId);
        mission.setTitle("The Locked Lab");
        mission.setDescription("Escape the abandoned lab.");

        MissionVersion version = new MissionVersion();
        version.setId(versionId);
        version.setMission(mission);
        version.setVersionNumber(2);

        when(missionRepository.findAll()).thenReturn(List.of(mission));
        when(missionVersionRepository.findTopByMissionIdOrderByVersionNumberDesc(missionId))
                .thenReturn(Optional.of(version));

        List<MissionSummaryResponse> result = missionService.getAvailableMissions();

        assertEquals(1, result.size());
        assertEquals(missionId, result.get(0).missionId());
        assertEquals(versionId, result.get(0).missionVersionId());
        assertEquals("The Locked Lab", result.get(0).title());
        assertEquals("Escape the abandoned lab.", result.get(0).description());
    }

    @Test
    void getAvailableMissions_skipsMissionsWithoutVersion() {
        UUID missionId = UUID.randomUUID();

        Mission mission = new Mission();
        mission.setId(missionId);
        mission.setTitle("Draft Mission");
        mission.setDescription("No versions yet.");

        when(missionRepository.findAll()).thenReturn(List.of(mission));
        when(missionVersionRepository.findTopByMissionIdOrderByVersionNumberDesc(missionId))
                .thenReturn(Optional.empty());

        List<MissionSummaryResponse> result = missionService.getAvailableMissions();

        assertTrue(result.isEmpty());
    }


    @Test
    void getAvailableMissions_returnsAllMissionsWithTheirLatestVersions() {

        Mission blackwood = new Mission();
        blackwood.setId(UUID.randomUUID());
        blackwood.setTitle("Blackwood Case");
        blackwood.setDescription("Investigate the Blackwood estate.");

        Mission museum = new Mission();
        museum.setId(UUID.randomUUID());
        museum.setTitle("Museum Mystery");
        museum.setDescription("Investigate the missing artefact.");

        MissionVersion blackwoodLatest = new MissionVersion();
        blackwoodLatest.setId(UUID.randomUUID());
        blackwoodLatest.setMission(blackwood);
        blackwoodLatest.setVersionNumber(6);

        MissionVersion museumLatest = new MissionVersion();
        museumLatest.setId(UUID.randomUUID());
        museumLatest.setMission(museum);
        museumLatest.setVersionNumber(3);

        when(missionRepository.findAll())
                .thenReturn(List.of(blackwood, museum));

        when(missionVersionRepository
                .findTopByMissionIdOrderByVersionNumberDesc(blackwood.getId()))
                .thenReturn(Optional.of(blackwoodLatest));

        when(missionVersionRepository
                .findTopByMissionIdOrderByVersionNumberDesc(museum.getId()))
                .thenReturn(Optional.of(museumLatest));

        List<MissionSummaryResponse> result =
                missionService.getAvailableMissions();

        assertEquals(2, result.size());

        assertTrue(result.stream().anyMatch(summary ->
                summary.missionId().equals(blackwood.getId())
                        && summary.missionVersionId().equals(blackwoodLatest.getId())
                        && summary.title().equals("Blackwood Case")
        ));

        assertTrue(result.stream().anyMatch(summary ->
                summary.missionId().equals(museum.getId())
                        && summary.missionVersionId().equals(museumLatest.getId())
                        && summary.title().equals("Museum Mystery")
        ));

        verify(missionVersionRepository, times(1))
                .findTopByMissionIdOrderByVersionNumberDesc(blackwood.getId());

        verify(missionVersionRepository, times(1))
                .findTopByMissionIdOrderByVersionNumberDesc(museum.getId());
    }

}