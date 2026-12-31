package com.escapehub.escapehub.evidence.repository;

import com.escapehub.escapehub.evidence.entity.Evidence;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;
import java.util.Collection;

public interface EvidenceRepository extends JpaRepository<Evidence, UUID> {
    List<Evidence> findByNodeId(UUID nodeId);
    List<Evidence> findByNodeIdIn(Collection<UUID> nodeIds);
    boolean existsByNodeIdAndEvidenceKey(UUID nodeId, String evidenceKey);
    List<Evidence> findByNodeIdInAndEvidenceKeyIn(Collection<UUID> nodeIds, Collection<String> evidenceKeys);
    List<Evidence> findByIdIn(Collection<UUID> ids);
}
