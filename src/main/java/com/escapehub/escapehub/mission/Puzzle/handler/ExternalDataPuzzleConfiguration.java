package com.escapehub.escapehub.mission.puzzle.handler;

import java.util.List;
import java.util.Locale;

public record ExternalDataPuzzleConfiguration(
        ExternalSource source,
        String query,
        String expectedAnswer,
        List<String> acceptedAnswers,
        boolean caseInsensitive
) {
    public enum ExternalSource {
        WIKIDATA,
        OPEN_LIBRARY;

        public static ExternalSource fromString(String value) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("External source must not be blank");
            }
            return ExternalSource.valueOf(value.trim().toUpperCase(Locale.ROOT));
        }
    }

    public boolean matches(String playerAnswer) {
        if (playerAnswer == null) {
            return false;
        }
        String normalizedPlayer = normalize(playerAnswer, caseInsensitive);
        if (normalizedPlayer.isBlank()) {
            return false;
        }

        if (expectedAnswer != null && normalize(expectedAnswer, caseInsensitive).equals(normalizedPlayer)) {
            return true;
        }

        if (acceptedAnswers != null) {
            for (String candidate : acceptedAnswers) {
                if (candidate != null && normalize(candidate, caseInsensitive).equals(normalizedPlayer)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String normalize(String input, boolean ignoreCase) {
        String trimmed = input.trim().replaceAll("\\s+", " ");
        return ignoreCase ? trimmed.toLowerCase(Locale.ROOT) : trimmed;
    }
}