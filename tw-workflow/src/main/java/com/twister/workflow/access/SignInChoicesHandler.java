package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class SignInChoicesHandler {

    private final UserAccounts users;
    private final AccessEvents events;
    private final Clock clock;
    private final AccessSettingsStore settings;

    public SignInChoicesHandler(UserAccounts users, AccessEvents events, Clock clock, AccessSettingsStore settings) {
        this.users = users;
        this.events = events;
        this.clock = clock;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public SignInChoices.Result handle(SignInChoices query) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(Duration.ofDays(7));
        List<UserTile> people = users.all().stream()
                .filter(UserAccount::active)
                .map(account -> new UserTile(
                        account.id(),
                        account.displayName(),
                        account.isActiveOwner(),
                        account.hasPin(),
                        events.latest(account.id(), AccessEventKind.RECOVERED_WITH_CODE)
                                .map(AccessEvent::at)
                                .filter(at -> !at.isBefore(cutoff) && !at.isAfter(now))))
                .sorted(Comparator.comparing(UserTile::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new SignInChoices.Result(settings.load().mode(), people);
    }
}
