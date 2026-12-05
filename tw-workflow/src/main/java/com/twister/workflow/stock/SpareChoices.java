package com.twister.workflow.stock;

import java.util.List;

/** The spare types and brands to pick from, each by name. */
public record SpareChoices(List<SpareChoice> types, List<SpareChoice> brands) {

    public SpareChoices {
        types = List.copyOf(types);
        brands = List.copyOf(brands);
    }
}
