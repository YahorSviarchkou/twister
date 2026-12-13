package com.twister.workflow.access;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.random.RandomGenerator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Users, sign-in and permissions (tw-docs/adr/0010). Kept apart from the order use cases, so that an app can sign
 * people in before the order ports have adapters. The app provides {@code CurrentActor}, {@link UserAccounts} and
 * {@link AccessEvents} and {@link AccessSettingsStore}.
 */
@AutoConfiguration
@Import({
    SetUpFirstOwnerHandler.class,
    SignInHandler.class,
    SignInChoicesHandler.class,
    ShowSignInModeHandler.class,
    ChangeSignInModeHandler.class,
    SignInByNameHandler.class,
    SetOwnPinHandler.class,
    PeopleWithoutPinHandler.class,
    IssueRecoveryCodeHandler.class,
    ConfirmRecoveryCodeSavedHandler.class,
    RecoverWithCodeHandler.class,
    PendingAccessNoticesHandler.class,
    AcknowledgeAccessNoticesHandler.class,
    RecoveryCodes.class,
    ChangeOwnPinHandler.class,
    SetMissingOwnPinHandler.class,
    UserChanges.class,
    ListUsersHandler.class,
    CreateUserHandler.class,
    UpdateUserHandler.class,
    ResetPinHandler.class,
    DeactivateUserHandler.class,
    ReactivateUserHandler.class
})
public class AccessConfiguration {

    @Bean
    @ConditionalOnMissingBean
    AccessPolicy accessPolicy() {
        return new RolePermissions();
    }

    @Bean
    @ConditionalOnMissingBean
    PinHasher pinHasher() {
        return new BCryptPinHasher();
    }

    @Bean
    @ConditionalOnMissingBean
    RecoveryCodeHasher recoveryCodeHasher() {
        return new BCryptRecoveryCodeHasher();
    }

    @Bean
    @ConditionalOnMissingBean
    RandomGenerator recoveryCodeRandom() {
        return new SecureRandom();
    }

    @Bean
    @ConditionalOnMissingBean
    SignInAttempts signInAttempts(Clock clock) {
        return new SignInAttempts(clock);
    }
}
