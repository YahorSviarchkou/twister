package com.twister.workflow.access;

import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.UseCase;
import java.time.Instant;
import java.util.Optional;

@UseCase
public class SignInHandler {

    private final UserAccounts users;
    private final PinHasher hasher;
    private final SignInAttempts attempts;
    private final AccessSettingsStore settings;

    public SignInHandler(UserAccounts users, PinHasher hasher, SignInAttempts attempts, AccessSettingsStore settings) {
        this.users = users;
        this.hasher = hasher;
        this.attempts = attempts;
        this.settings = settings;
    }

    public SignInResult handle(SignIn command) {
        return attempts.serialized(command.userId(), () -> signIn(command));
    }

    private SignInResult signIn(SignIn command) {
        Optional<UserAccount> account = users.find(command.userId()).filter(UserAccount::active);
        if (account.isPresent() && !account.get().hasPin()) {
            return settings.load().mode() == SignInMode.PIN
                    ? new SignInResult.PinNotSet()
                    : new SignInResult.WrongPin();
        }
        Optional<Instant> locked = attempts.lockedUntil(command.userId());
        if (locked.isPresent()) {
            return new SignInResult.Locked(locked.get());
        }
        if (account.isPresent() && hasher.matches(command.pin(), account.get().pinHash())) {
            attempts.succeeded(command.userId());
            return SignInResult.SignedIn.from(account.get());
        }
        return attempts.failed(command.userId())
                .<SignInResult>map(SignInResult.Locked::new)
                .orElseGet(SignInResult.WrongPin::new);
    }
}
