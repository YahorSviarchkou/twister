package com.twister.persistence.shared;

import com.twister.workflow.access.NotSignedInException;
import com.twister.workflow.shared.CurrentActor;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.data.domain.AuditorAware;

/**
 * The author columns hold the id of the signed-in staff account, as its name may change, or {@value #SYSTEM} when
 * nobody is signed in.
 */
public class SignedInAuditor implements AuditorAware<String> {

    static final String SYSTEM = "SYSTEM";

    private final Supplier<CurrentActor> actor;

    /** @param actor gives {@code null} in an app without people */
    public SignedInAuditor(Supplier<CurrentActor> actor) {
        this.actor = actor;
    }

    @Override
    public Optional<String> getCurrentAuditor() {
        CurrentActor current = actor.get();
        if (current == null) {
            return Optional.of(SYSTEM);
        }
        try {
            return Optional.of(current.current().userId().value().toString());
        } catch (NotSignedInException nobody) {
            return Optional.of(SYSTEM);
        }
    }
}
