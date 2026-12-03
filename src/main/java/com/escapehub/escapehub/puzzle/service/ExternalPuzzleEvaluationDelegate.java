package com.escapehub.escapehub.mission.puzzle.service;

import com.escapehub.escapehub.mission.puzzle.entity.Puzzle;
import com.escapehub.escapehub.mission.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.mission.puzzle.handler.ExternalDataPuzzleConfiguration;
import com.escapehub.escapehub.mission.puzzle.handler.ExternalDataPuzzleHandler;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExternalPuzzleEvaluationDelegate {

    private final ExternalDataPuzzleHandler externalDataPuzzleHandler;

    public ExternalPuzzleEvaluationDelegate(ExternalDataPuzzleHandler externalDataPuzzleHandler) {
        this.externalDataPuzzleHandler = externalDataPuzzleHandler;
    }

    public boolean evaluateExternalPuzzle(
            Puzzle puzzle,
            ExternalDataPuzzleConfiguration config,
            String answer
    ) {
        if (puzzle.getType() != PuzzleType.EXTERNAL_DATA) {
            throw new IllegalArgumentException("Expected EXTERNAL_DATA puzzle type, got: " + puzzle.getType());
        }

        try {
            return externalDataPuzzleHandler.evaluateAnswer(puzzle, config, answer);
        } catch (ExternalDataPuzzleHandler.ExternalDataUnavailableException ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "External puzzle data is currently unavailable",
                    ex
            );
        }
    }
}