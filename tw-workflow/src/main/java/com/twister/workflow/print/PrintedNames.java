package com.twister.workflow.print;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Names as the documents print them. */
final class PrintedNames {

    private PrintedNames() {}

    /** The parts that are given, with a space between them. */
    static String joined(String... parts) {
        return Stream.of(parts).filter(Objects::nonNull).collect(Collectors.joining(" "));
    }
}
