package com.escapehub.escapehub.puzzle.service;

import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleHandler;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
public class ExternalPuzzleEvaluationDelegate {

    private final ExternalDataPuzzleHandler externalDataPuzzleHandler;

    public ExternalPuzzleEvaluationDelegate(
            ExternalDataPuzzleHandler externalDataPuzzleHandler
    ) {
        this.externalDataPuzzleHandler = externalDataPuzzleHandler;
    }

    public boolean evaluateExternalPuzzle(
            PuzzleType type,
            UUID missionVersionId,
            UUID puzzleId,
            ExternalDataPuzzleConfiguration config,
            String answer
    ) {
        if (type != PuzzleType.EXTERNAL_DATA) {
            throw new IllegalArgumentException(
                    "Expected EXTERNAL_DATA puzzle type, got: " + type
            );
        }

        try {
            return externalDataPuzzleHandler.evaluateAnswer(
                    missionVersionId,
                    puzzleId,
                    config,
                    answer
            );
        } catch (ExternalDataPuzzleHandler.ExternalDataUnavailableException ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "External puzzle data is currently unavailable",
                    ex
            );
        }
    }
}
