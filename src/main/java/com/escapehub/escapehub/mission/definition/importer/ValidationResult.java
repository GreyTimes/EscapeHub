package com.escapehub.escapehub.mission.definition.importer;

import java.util.List;

public record ValidationResult(List<String> errors) {
    public boolean isValid() {
        return errors == null || errors.isEmpty();
    }
}