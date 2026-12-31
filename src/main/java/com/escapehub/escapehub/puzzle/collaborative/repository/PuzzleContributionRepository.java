package com.escapehub.escapehub.puzzle.collaborative.repository;

import com.escapehub.escapehub.puzzle.collaborative.entity.PuzzleContribution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PuzzleContributionRepository
        extends JpaRepository<PuzzleContribution, UUID> {

    List<PuzzleContribution> findByPuzzleIdOrderByDisplayOrderAsc(
            UUID puzzleId
    );
}
