package com.twister.desktop.shell;

import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.IntakeStarter;
import com.twister.desktop.shared.OrderOpener;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.workshop.Workshop;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.SignInChoicesHandler;
import com.twister.workflow.workshop.ShowWorkshop;
import com.twister.workflow.workshop.ShowWorkshopHandler;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * What the main window shows for the person at the PC: the menu entries they may open, the keys that work for them on
 * every screen, the new order of the top bar, who they are with what they can do to their session, the workshop's
 * name under the brand, and while the app is locked, the people to sign in as.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class ShellViewModel {

    static final String SIGN_IN_CHOICES_FAILED = "signIn.choices.failed";

    private final NavigationMenu menu;
    private final List<ShellAction> actions;
    private final AccessPolicy access;
    private final SignInChoicesHandler choices;
    private final ShowWorkshopHandler workshop;
    private final DesktopSession session;
    private final SideMenuState sideMenu;
    private final Background background;
    private final ReadOnlyStringWrapper workshopName = new ReadOnlyStringWrapper("");
    private Runnable changePinDialog = () -> {};
    private BooleanSupplier setPinDialog = () -> false;
    private Runnable recoveryCodeDialog = () -> {};
    private IntakeStarter intake;
    private OrderOpener orders;
    private UserId lastSignedIn;

    public ShellViewModel(
            NavigationMenu menu,
            List<ShellAction> actions,
            AccessPolicy access,
            SignInChoicesHandler choices,
            ShowWorkshopHandler workshop,
            DesktopSession session,
            SideMenuState sideMenu,
            Background background) {
        this.menu = menu;
        this.actions = actions;
        this.access = access;
        this.choices = choices;
        this.workshop = workshop;
        this.session = session;
        this.sideMenu = sideMenu;
        this.background = background;
    }

    /**
     * The sections of the menu with the entries this person may open (any one of an entry's permissions is enough), in
     * menu order, those pinned to the bottom last; sections with none are left out. The first entry of the first
     * section is the screen a person starts on.
     */
    public List<MenuSection> menuFor(Actor actor) {
        return menu.filter(item -> item.requires().isEmpty()
                || item.requires().stream().anyMatch(permission -> access.allows(actor, permission)));
    }

    /** What finds an order by its number; {@code null} while the app has no orders, which hides the field. */
    public void setOrderOpener(OrderOpener orders) {
        this.orders = orders;
    }

    public boolean mayFindOrder(Actor actor) {
        return orders != null && access.allows(actor, Permission.ORDER_VIEW);
    }

    /**
     * Opens the card of the order with this number, scanned from a tag or typed.
     *
     * @param onOpened the field is done with
     * @param onFailed receives the message key that says why no card opened
     */
    public void findOrder(String number, Runnable onOpened, Consumer<String> onFailed) {
        if (orders == null || number == null || number.isBlank()) {
            return;
        }
        orders.open(
                number,
                opened -> {
                    if (opened) {
                        onOpened.run();
                    } else {
                        onFailed.accept("shell.findOrder.none");
                    }
                },
                onFailed);
    }

    /** The keys this person may use from any screen. */
    public List<ShellAction> actionsFor(Actor actor) {
        return actions.stream()
                .filter(action -> action.requires() == null || access.allows(actor, action.requires()))
                .toList();
    }

    /**
     * Notes who signed in.
     *
     * @return true if it is someone else than last time, so the screen of the previous person must not stay open
     */
    public boolean switchesTo(Actor actor) {
        boolean someoneElse = !actor.userId().equals(lastSignedIn);
        lastSignedIn = actor.userId();
        return someoneElse;
    }

    /**
     * Loads the people to sign in as and how they sign in; none means the owner sets up first. A list that could not
     * be read is not an empty one: {@code failed} gets the message key to show with a way to try again.
     */
    public void loadSignInChoices(Consumer<SignInChoices.Result> show, Consumer<String> failed) {
        background.run(
                () -> choices.handle(new SignInChoices()),
                show,
                refused -> failed.accept(refused.messageKey()),
                () -> failed.accept(SIGN_IN_CHOICES_FAILED));
    }

    /**
     * Reads the workshop's name again, for the brand of the side panel; empty until the owner saved the details. Only
     * while someone is signed in, as anyone may read it but nobody locked out.
     */
    public void loadWorkshopName() {
        if (session.signedIn().isEmpty()) {
            return;
        }
        background.run(
                () -> workshop.handle(new ShowWorkshop()),
                stored -> workshopName.set(nameOf(stored)),
                refused -> {}); // signed out meanwhile: the name stays until the next one signs in
    }

    public ReadOnlyStringProperty workshopNameProperty() {
        return workshopName.getReadOnlyProperty();
    }

    /**
     * The message keys of the roles to show under the person's name, in the order of {@link Role}. An owner is shown
     * as the owner only, as that role already allows everything the others do.
     */
    public List<String> roleKeys(Actor actor) {
        if (actor.has(Role.OWNER)) {
            return List.of(roleKey(Role.OWNER));
        }
        return Arrays.stream(Role.values())
                .filter(actor::has)
                .map(ShellViewModel::roleKey)
                .toList();
    }

    /**
     * The initials of the avatar: the first letters of the first two words of the name, in upper case; one letter for
     * a name of one word.
     */
    public static String initials(String displayName, Locale locale) {
        return Arrays.stream(displayName.strip().split("\\s+"))
                .filter(word -> !word.isEmpty())
                .limit(2)
                .map(word -> word.substring(0, Character.charCount(word.codePointAt(0))))
                .collect(Collectors.joining())
                .toUpperCase(locale);
    }

    /**
     * The message key of the person menu's PIN entry: someone who signed in by name without having a PIN sets their
     * first one, everyone else changes theirs.
     */
    public String pinMenuKey() {
        return session.hasPin() ? "shell.user.changePin" : "shell.user.setPin";
    }

    /**
     * Opens the dialog for the signed-in person's PIN, through what {@link #setPinDialogs} gave: the change of their
     * PIN, or the first PIN if they have none. Once that is stored, the entry changes the PIN from then on.
     */
    public void openPinDialog() {
        if (session.signedIn().isEmpty()) {
            return;
        }
        if (session.hasPin()) {
            changePinDialog.run();
            return;
        }
        long generation = session.generation();
        if (setPinDialog.getAsBoolean()) {
            session.pinSet(generation);
        }
    }

    /**
     * What the PIN entry opens: the view knows its dialogs.
     *
     * @param setPin opens the dialog for a first PIN and tells whether the person has a PIN afterwards, stored there or
     *     set before
     */
    public void setPinDialogs(Runnable changePin, BooleanSupplier setPin) {
        this.changePinDialog = Objects.requireNonNull(changePin);
        this.setPinDialog = Objects.requireNonNull(setPin);
    }

    /** Whether the person's menu offers a new recovery code: only owners have one (tw-docs/adr/0010). */
    public boolean mayRenewRecoveryCode(Actor actor) {
        return actor.has(Role.OWNER);
    }

    /** Opens the dialog for a new recovery code of the signed-in owner, through what {@link #setRecoveryCodeDialog} gave. */
    public void renewRecoveryCode() {
        if (session.signedIn().filter(this::mayRenewRecoveryCode).isPresent()) {
            recoveryCodeDialog.run();
        }
    }

    /** What a new recovery code opens: the view knows its dialogs. */
    public void setRecoveryCodeDialog(Runnable recoveryCodeDialog) {
        this.recoveryCodeDialog = Objects.requireNonNull(recoveryCodeDialog);
    }

    /**
     * Where a new order starts; {@code null} while the app has no intake, which hides the top bar's button.
     */
    public void setIntakeStarter(IntakeStarter intake) {
        this.intake = intake;
    }

    /** Whether the top bar offers this person a new order: the app has an intake and they may accept orders. */
    public boolean mayStartOrder(Actor actor) {
        return intake != null && access.allows(actor, Permission.ORDER_ACCEPT);
    }

    /** Opens the intake of a new order over the current screen, as Ctrl+N does, if the signed-in person may. */
    public void startOrder() {
        if (session.signedIn().filter(this::mayStartOrder).isPresent()) {
            intake.start();
        }
    }

    /** Signs the person out to the sign-in screen, as Ctrl+L does, in either sign-in mode. */
    public void signOut() {
        session.lock();
    }

    public SideMenuState sideMenu() {
        return sideMenu;
    }

    private static String nameOf(Workshop stored) {
        return stored.isSetUp() ? stored.details().name() : "";
    }

    private static String roleKey(Role role) {
        return "access.role." + role.name();
    }
}
