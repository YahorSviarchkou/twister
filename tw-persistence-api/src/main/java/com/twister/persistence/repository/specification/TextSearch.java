package com.twister.persistence.repository.specification;

import com.twister.persistence.shared.SearchFolding;
import com.twister.workflow.shared.TextFolding;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/** Text conditions of the specifications, folded by {@link TextFolding#fold} on both sides. */
public final class TextSearch {

    private TextSearch() {}

    /** Whether the column contains the term, ignoring case in any alphabet; {@code null} columns never match. */
    public static Predicate contains(CriteriaBuilder cb, Expression<String> column, String term) {
        return cb.like(
                cb.function(SearchFolding.FUNCTION, String.class, column),
                SearchFolding.containsPattern(term),
                SearchFolding.ESCAPE);
    }
}
