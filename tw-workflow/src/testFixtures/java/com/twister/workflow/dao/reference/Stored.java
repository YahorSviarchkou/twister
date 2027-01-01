package com.twister.workflow.dao.reference;

import com.twister.domain.reference.Reference;
import java.lang.reflect.Modifier;

/** Copies of the mutable reference classes, so that a fake keeps a row and not the caller's object. */
public final class Stored {

    private Stored() {}

    @SuppressWarnings("unchecked")
    public static <T extends Reference> T copy(T reference) {
        try {
            var constructor = reference.getClass().getDeclaredConstructor();
            constructor.setAccessible(true);
            var copy = (T) constructor.newInstance();
            for (Class<?> type = reference.getClass(); type != Object.class; type = type.getSuperclass()) {
                for (var field : type.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers())) {
                        field.setAccessible(true);
                        Object value = field.get(reference);
                        field.set(copy, value instanceof Reference nested ? copy(nested) : value);
                    }
                }
            }
            return copy;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** As the unique index on the name does. */
    static void requireUnique(boolean taken, String name) {
        if (taken) {
            throw new IllegalStateException("UNIQUE constraint failed: " + name);
        }
    }
}
