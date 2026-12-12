package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.SubjectId;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.customer.Phones;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ShowBoardHandler {

    // The number as printed on the receipt; a sequence of up to nine digits still fits an int.
    private static final Pattern NUMBER = Pattern.compile("(\\d{4})-(\\d{1,9})");
    private static final Pattern PLAIN_DIGITS = Pattern.compile("\\d{1,9}");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    private final OrderQueries queries;
    private final SubjectNames subjects;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public ShowBoardHandler(
            OrderQueries queries, SubjectNames subjects, CurrentActor actor, AccessPolicy access, Clock clock) {
        this.queries = queries;
        this.subjects = subjects;
        this.actor = actor;
        this.access = access;
        this.clock = clock;
    }

    /**
     * The board page with the subjects named; an order is overdue by the workshop's calendar day.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view orders
     */
    @Transactional(readOnly = true)
    public Board handle(ShowBoard command) {
        access.require(actor.current(), Permission.ORDER_VIEW);
        Board board = queries.board(filter(command, LocalDate.now(clock)));
        Map<SubjectId, String> names =
                subjects.namesOf(board.rows().stream().map(BoardRow::subjectId).collect(Collectors.toSet()));
        return new Board(
                board.rows().stream()
                        .map(row -> row.withSubjectName(names.get(row.subjectId())))
                        .toList(),
                board.total());
    }

    private static BoardFilter filter(ShowBoard command, LocalDate today) {
        String text = command.text() == null ? "" : command.text().strip();
        Integer year = null;
        Integer sequence = null;
        String words = null;
        String phone = null;
        Matcher number = NUMBER.matcher(text);
        if (number.matches()) {
            year = Integer.valueOf(number.group(1));
            sequence = Integer.valueOf(number.group(2));
        } else if (LETTER.matcher(text).find()) {
            words = text;
        } else if (!text.isEmpty()) {
            phone = Phones.digits(text);
            if (PLAIN_DIGITS.matcher(text).matches()) {
                sequence = Integer.valueOf(text);
            }
            if (phone.isEmpty()) {
                // Neither digits nor letters, for example a lone "-": compared with the names like other text.
                words = text;
                phone = null;
            }
        }
        return new BoardFilter(
                command.statuses(), words, year, sequence, phone, today, command.limit(), command.offset());
    }
}
