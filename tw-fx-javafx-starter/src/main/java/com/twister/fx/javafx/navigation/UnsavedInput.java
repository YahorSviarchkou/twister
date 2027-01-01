package com.twister.fx.javafx.navigation;

/** A screen whose controller may hold input that is not stored; the {@link Navigator} asks before it drops one. */
public interface UnsavedInput {

    /** Whether leaving the screen now would lose something the user typed. */
    boolean hasUnsavedInput();
}
