package com.twister.workflow.access;

import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class SetOwnPinHandler {

    private final AccessSettingsStore settings;
    private final UserAccounts users;
    private final PinHasher pins;

    SetOwnPinHandler(AccessSettingsStore settings, UserAccounts users, PinHasher pins) {
        this.settings = settings;
        this.users = users;
        this.pins = pins;
    }

    public SignInResult.SignedIn handle(SetOwnPin command) {
        if (settings.load().mode() != SignInMode.PIN) {
            throw new DomainException("access.signIn.pinModeRequired");
        }
        UserAccount account = users.find(command.userId())
                .filter(UserAccount::active)
                .orElseThrow(() -> new NotFoundException("user", command.userId()));
        account.setPin(pins.hash(command.pin()));
        users.save(account);
        return SignInResult.SignedIn.from(account);
    }
}
