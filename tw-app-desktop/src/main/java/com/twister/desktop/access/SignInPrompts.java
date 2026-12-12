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
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * What an owner sees right after signing in, in this order: a new recovery code to write down (after the first run or
 * a recovery) or the offer of one when they have no saved code, then what other owners did to access since they last
 * looked (tw-docs/adr/0010). A sign-in screen leaves its part here just before it signs the person in; the shell runs
 * it then. Every step belongs to the session generation of that sign-in and is dropped once it has passed.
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

        void code(UserId owner, RecoveryCode code);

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
     * @param generation the session generation of that sign-in
     * @param enter opens the app; called once, after the new code if there is one, else first, and not at all if
     *     the session changed meanwhile
     */
    public void run(Actor actor, long generation, Windows windows, Runnable enter) {
        Pending due = pending != null && pending.owner().equals(actor.userId()) ? pending : null;
        pending = null;
        if (!current(actor, generation)) {
            return;
        }
        if (due != null && due.code() != null) {
            windows.code(actor.userId(), due.code());
            if (current(actor, generation)) {
                enter.run();
                notices(actor, generation, windows);
            }
            return;
        }
        enter.run();
        if (!actor.has(Role.OWNER)) {
            return;
        }
        if (due != null && due.pin() != null && windows.offerCode()) {
            issue(actor, generation, due.pin(), windows);
        } else {
            notices(actor, generation, windows);
        }
    }

    private void issue(Actor actor, long generation, Pin pin, Windows windows) {
        if (!current(actor, generation)) {
            return;
        }
        var command = new IssueRecoveryCode(actor.userId(), pin);
        background.run(
                // Checked again when the worker starts: a queued request must not run for the next person.
                () -> session.isCurrent(generation) ? issueCode.handle(command) : null,
                result -> {
                    if (result == null || !current(actor, generation)) {
                        return;
                    }
                    switch (result) {
                        case RecoveryCodeIssue.Issued(var code) -> windows.code(actor.userId(), code);
                        case RecoveryCodeIssue.WrongPin() -> windows.error("signIn.pin.wrong");
                        case RecoveryCodeIssue.Locked(var until) -> windows.error("signIn.locked");
                    }
                    notices(actor, generation, windows);
                },
                refused -> {
                    if (current(actor, generation)) {
                        windows.error(refused.messageKey());
                        notices(actor, generation, windows);
                    }
                });
    }

    private void notices(Actor actor, long generation, Windows windows) {
        if (!current(actor, generation)) {
            return;
        }
        background.run(
                () -> pendingNotices.handle(new PendingAccessNotices()),
                notices -> {
                    if (notices.isEmpty() || !current(actor, generation) || !windows.notices(notices)) {
                        return;
                    }
                    long newest =
                            notices.stream().mapToLong(AccessNotice::seq).max().orElseThrow();
                    var command = new AcknowledgeAccessNotices(actor.userId(), newest);
                    background.run(
                            () -> {
                                acknowledgeNotices.handle(command);
                                return null;
                            },
                            done -> {},
                            refused -> {}); // signed out meanwhile: the notices come again next time
                },
                refused -> {}); // signed out or no longer an owner: nothing to show
    }

    private boolean current(Actor actor, long generation) {
        return session.isCurrent(generation)
                && session.signedIn()
                        .filter(signedIn -> signedIn.userId().equals(actor.userId()))
                        .isPresent();
    }

    private record Pending(UserId owner, RecoveryCode code, Pin pin) {}
}
