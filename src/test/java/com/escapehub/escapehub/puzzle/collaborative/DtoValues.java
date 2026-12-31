package com.escapehub.escapehub.puzzle.collaborative;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;

final class DtoValues {

    private DtoValues() {
    }

    static List<String> strings(Object value) {
        List<String> collected = new ArrayList<>();
        collect(value, collected);
        return collected;
    }

    static List<String> componentNames(Class<?> recordType) {
        List<String> names = new ArrayList<>();
        collectNames(recordType, names);
        return names;
    }

    private static void collect(Object value, List<String> collected) {
        if (value == null) {
            return;
        }

        if (value instanceof String text) {
            collected.add(text);
            return;
        }

        if (value instanceof Iterable<?> items) {
            for (Object item : items) {
                collect(item, collected);
            }
            return;
        }

        if (!value.getClass().isRecord()) {
            return;
        }

        for (RecordComponent component : value.getClass().getRecordComponents()) {
            try {
                collect(component.getAccessor().invoke(value), collected);
            } catch (IllegalAccessException | InvocationTargetException exception) {
                throw new IllegalStateException(
                        "Could not read DTO component " + component.getName(),
                        exception
                );
            }
        }
    }

    private static void collectNames(Class<?> type, List<String> names) {
        if (!type.isRecord()) {
            return;
        }

        for (RecordComponent component : type.getRecordComponents()) {
            names.add(component.getName());
            collectNames(component.getType(), names);
        }
    }
}
