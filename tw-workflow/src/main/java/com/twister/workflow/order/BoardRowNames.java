package com.twister.workflow.order;

import com.twister.domain.order.SubjectId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class BoardRowNames {

    private final Map<SubjectId, String> names;

    BoardRowNames(SubjectNames subjects, Stream<BoardRow> rows) {
        names = subjects.namesOf(rows.map(BoardRow::subjectId).collect(Collectors.toSet()));
    }

    List<BoardRow> fill(List<BoardRow> rows) {
        return rows.stream()
                .map(row -> row.withSubjectName(names.get(row.subjectId())))
                .toList();
    }
}
