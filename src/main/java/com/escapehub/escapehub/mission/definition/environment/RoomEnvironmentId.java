
package com.escapehub.escapehub.mission.definition.environment;

/**
 * Stable room environment identifiers.
 *
 * The values must match the Frontend roomEnvironmentCatalog.js.
 */
public enum RoomEnvironmentId {

    ARCHIVE("archive"),
    LIBRARY("library"),
    OFFICE("office"),
    VAULT("vault"),
    NEUTRAL("neutral");

    private final String value;

    RoomEnvironmentId(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
