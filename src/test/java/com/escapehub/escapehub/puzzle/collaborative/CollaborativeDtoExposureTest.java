package com.escapehub.escapehub.puzzle.collaborative;

import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleResponse;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CollaborativeDtoExposureTest {

    private static final List<String> FORBIDDEN_NAME_PARTS =
            List.of("answer", "expected", "accepted", "solution");

    private static void assertNoAnswerComponents(Class<?> dto) {
        for (String name : DtoValues.componentNames(dto)) {
            String lower = name.toLowerCase(Locale.ROOT);

            for (String forbidden : FORBIDDEN_NAME_PARTS) {
                assertFalse(
                        lower.contains(forbidden),
                        dto.getSimpleName() + " exposes component " + name
                );
            }
        }
    }

    @Test
    void contributionResponseHasNoAnswerFields() {
        assertNoAnswerComponents(CollaborativeContributionResponse.class);
    }

    @Test
    void contributionAnswerResponseHasNoAnswerFields() {
        assertNoAnswerComponents(CollaborativeContributionAnswerResponse.class);
    }

    @Test
    void puzzleResponseHasNoAnswerFields() {
        assertNoAnswerComponents(PuzzleResponse.class);
    }

    @Test
    void contributionDetailsOnlyCarryIdKeyAndQuestion() {
        assertEquals(
                List.of("id", "key", "question"),
                DtoValues.componentNames(CollaborativeContributionResponse.Contribution.class)
        );
    }

    @Test
    void puzzleListingOfACollaborativePuzzleRevealsNoHiddenValues() {
        Puzzle puzzle = new Puzzle(
                UUID.randomUUID(),
                "team-investigation",
                "Work together to investigate the archive.",
                "hidden-answer",
                false
        );
        puzzle.setId(UUID.randomUUID());
        puzzle.setType(PuzzleType.COLLABORATIVE);
        puzzle.setRequiredPlayers(2);
        puzzle.setExternalSource("WIKIDATA");
        puzzle.setExternalQuery("hidden-query");
        puzzle.setExternalExpectedAnswer("hidden-expected");
        puzzle.setExternalAcceptedAnswers(Set.of("hidden-accepted"));

        PuzzleResponse response = PuzzleResponse.from(puzzle, null);

        assertEquals(PuzzleType.COLLABORATIVE, response.type());
        assertNull(response.externalSource());
        assertNull(response.externalQuery());
        assertFalse(response.solved());
        assertEquals(0, response.attemptsUsed());
        assertTrue(DtoValues.strings(response).stream().noneMatch(value -> value.startsWith("hidden-")));
    }

    @Test
    void answerResponsesCarryOnlyStatusAndMessage() {
        CollaborativeContributionAnswerResponse response = new CollaborativeContributionAnswerResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                false,
                false,
                1,
                2,
                0,
                false,
                false,
                "Wrong answer. Try again."
        );

        assertEquals(List.of("Wrong answer. Try again."), DtoValues.strings(response));
    }
}
