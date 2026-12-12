package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessNotice;
import com.twister.workflow.access.AcknowledgeAccessNotices;
import com.twister.workflow.access.AcknowledgeAccessNoticesHandler;
import com.twister.workflow.access.IssueRecoveryCode;
import com.twister.workflow.access.IssueRecoveryCodeHandler;
import com.twister.workflow.access.PendingAccessNotices;
import com.twister.workflow.access.PendingAccessNoticesHandler;
import com.twister.workflow.access.RecoveryCodeIssue;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * What an owner sees right after signing in, in this order: a new recovery code to write down (after the first run or
 * a recovery) or the offer of one when they have no saved code, then what other owners did to access since they last
 * looked (tw-docs/adr/0010). A sign-in screen leaves its part here just before it signs the person in; the shell runs
 * it then.
 */
@Component
public class SignInPrompts {

    private final IssueRecoveryCodeHandler issueCode;
    private final PendingAccessNoticesHandler pendingNotices;
    private final AcknowledgeAccessNoticesHandler acknowledgeNotices;
    private final DesktopSession session;
    private final Background background;

    private Pending pending;

    public SignInPrompts(
            IssueRecoveryCodeHandler issueCode,
            PendingAccessNoticesHandler pendingNotices,
            AcknowledgeAccessNoticesHandler acknowledgeNotices,
            DesktopSession session,
            Background background) {
        this.issueCode = issueCode;
        this.pendingNotices = pendingNotices;
        this.acknowledgeNotices = acknowledgeNotices;
        this.session = session;
        this.background = background;
    }

    /** The windows the prompts open. Each returns once the person closed it. */
    public interface Windows {

        void code(RecoveryCode code);

        /** @return true if the owner wants a recovery code now, false for later */
        boolean offerCode();

        /** @return true if the owner acknowledged the notices, false if they closed the window */
        boolean notices(List<AccessNotice> notices);

        void error(String key);
    }

    /** The owner signing in next gets this code shown before the app. */
    public void showCode(UserId owner, RecoveryCode code) {
        pending = new Pending(owner, code, null);
    }

    /**
     * The owner signing in next has no saved code and is offered one; the PIN they just typed issues it and is
     * forgotten after that step.
     */
    public void offerCode(UserId owner, Pin typed) {
        pending = new Pending(owner, null, typed);
    }

    /** Whether this person sees a new code before the app opens. */
    public boolean showsCodeFirst(Actor actor) {
        return pending != null && pending.owner().equals(actor.userId()) && pending.code() != null;
    }

    /**
     * Runs the prompts of the person who just signed in.
     *
     * @param enter opens the app; called once, after the new code if there is one, else first, and not at all if
     *     someone locked the app meanwhile
     */
    public void run(Actor actor, Windows windows, Runnable enter) {
        Pending due = pending != null && pending.owner().equals(actor.userId()) ? pending : null;
        pending = null;
        if (due != null && due.code() != null) {
            windows.code(due.code());
            if (signedIn(actor)) {
                enter.run();
                notices(actor, windows);
            }
            return;
        }
        enter.run();
        if (!actor.has(Role.OWNER)) {
            return;
        }
        if (due != null && due.pin() != null && windows.offerCode()) {
            issue(actor, due.pin(), windows);
        } else {
            notices(actor, windows);
        }
    }

    private void issue(Actor actor, Pin pin, Windows windows) {
        if (!signedIn(actor)) {
            return;
        }
        background.run(
                () -> issueCode.handle(new IssueRecoveryCode(pin)),
                result -> {
                    switch (result) {
                        case RecoveryCodeIssue.Issued(var code) -> windows.code(code);
                        case RecoveryCodeIssue.WrongPin() -> windows.error("signIn.pin.wrong");
                        case RecoveryCodeIssue.Locked(var until) -> windows.error("signIn.locked");
                    }
                    notices(actor, windows);
                },
                refused -> {
                    windows.error(refused.messageKey());
                    notices(actor, windows);
                });
    }

    private void notices(Actor actor, Windows windows) {
        if (!signedIn(actor)) {
            return;
        }
        background.run(
                () -> pendingNotices.handle(new PendingAccessNotices()),
                notices -> {
                    if (notices.isEmpty() || !signedIn(actor) || !windows.notices(notices) || !signedIn(actor)) {
                        return;
                    }
                    Instant newest = notices.stream()
                            .map(AccessNotice::at)
                            .max(Comparator.naturalOrder())
                            .orElseThrow();
                    background.run(
                            () -> {
                                acknowledgeNotices.handle(new AcknowledgeAccessNotices(newest));
                                return null;
                            },
                            done -> {},
                            refused -> windows.error(refused.messageKey()));
                },
                refused -> {}); // signed out or no longer an owner: nothing to show
    }

    private boolean signedIn(Actor actor) {
        return session.signedIn()
                .filter(current -> current.userId().equals(actor.userId()))
                .isPresent();
    }

    private record Pending(UserId owner, RecoveryCode code, Pin pin) {}
}
