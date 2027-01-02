package com.twister.desktop.shell;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.desktop.shared.RecordingIntakeStarter;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.workshop.PaperFormat;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.UserTile;
import com.twister.workflow.workshop.ChangeWorkshop;
import com.twister.workflow.workshop.WorkshopTestWorkflow;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import org.junit.jupiter.api.Test;

class ShellViewModelTest {

    private static final NavigationSection WORK = new NavigationSection("work", "navigation.section.work");
    private static final NavigationSection CATALOGUES =
            new NavigationSection("catalogues", "navigation.section.catalogues");
    private static final NavigationSection ADMINISTRATION = new NavigationSection(
            "administration", "navigation.section.administration", NavigationSection.Placement.BOTTOM);
    private static final NavigationItem ORDERS =
            new NavigationItem("work", "navigation.orders", String.class, Permission.ORDER_VIEW);
    private static final NavigationItem CUSTOMERS =
            new NavigationItem("work", "navigation.customers", Long.class, Permission.CUSTOMER_VIEW);
    private static final NavigationItem PRICE_LIST =
            new NavigationItem("catalogues", "navigation.priceList", Short.class, Permission.REFERENCES_VIEW);
    private static final NavigationItem HELP = new NavigationItem("catalogues", "navigation.help", Byte.class);
    private static final NavigationItem USERS =
            new NavigationItem("administration", "navigation.users", Integer.class, Permission.USERS_MANAGE);
    private static final NavigationItem SETTINGS = new NavigationItem(
            "administration",
            "navigation.workshop",
            Double.class,
            Set.of(Permission.WORKSHOP_MANAGE, Permission.USERS_MANAGE),
            null);
    private static final ShellAction NEW_ORDER = new ShellAction(
            new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN), Permission.ORDER_ACCEPT, () -> {});
    private static final ShellAction HELP_KEY = new ShellAction(new KeyCodeCombination(KeyCode.F1), null, () -> {});

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();
    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final WorkshopTestWorkflow workshop = new WorkshopTestWorkflow(session);
    private final SideMenuState sideMenu = new SideMenuState(null);
    private final ShellViewModel model = model(new DirectBackground());

    private ShellViewModel model(Background background) {
        return model(new RolePermissions(), background);
    }

    private ShellViewModel model(AccessPolicy access, Background background) {
        return new ShellViewModel(
                // Beans come in their @Order, which mixes the sections; each item keeps its place within its own.
                new NavigationMenu(
                        List.of(WORK, CATALOGUES, ADMINISTRATION),
                        List.of(ORDERS, USERS, CUSTOMERS, PRICE_LIST, SETTINGS, HELP)),
                List.of(NEW_ORDER, HELP_KEY),
                access,
                workflow.choices,
                workshop.show,
                session,
                sideMenu,
                background);
    }

    @Test
    void theOwnerSeesEverySectionWithItsItemsInOrder() {
        var owner = new Actor(UserId.newId(), "Ivan", Set.of(Role.OWNER));

        assertThat(model.menuFor(owner))
                .containsExactly(
                        new MenuSection(WORK, List.of(ORDERS, CUSTOMERS)),
                        new MenuSection(CATALOGUES, List.of(PRICE_LIST, HELP)),
                        new MenuSection(ADMINISTRATION, List.of(USERS, SETTINGS)));
    }

    @Test
    void aSectionWithNothingThePersonMayOpenIsLeftOut() {
        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));

        for (Actor actor : List.of(anna, oleg)) {
            assertThat(model.menuFor(actor))
                    .as(actor.displayName())
                    .containsExactly(
                            new MenuSection(WORK, List.of(ORDERS, CUSTOMERS)),
                            new MenuSection(CATALOGUES, List.of(PRICE_LIST, HELP)));
        }
    }

    // Roles are fixed today, so a policy of single permissions stands in for a person who has only one of them.
    @Test
    void settingsOpenForWhoeverMayChangeTheWorkshopOrManageTheStaff() {
        var person = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        for (Permission granted : List.of(Permission.WORKSHOP_MANAGE, Permission.USERS_MANAGE)) {
            var shell = model((actor, permission) -> permission == granted, new DirectBackground());

            assertThat(shell.menuFor(person))
                    .as(granted.name())
                    .flatExtracting(MenuSection::items)
                    .contains(SETTINGS);
        }
        var neither = model((actor, permission) -> permission == Permission.ORDER_VIEW, new DirectBackground());
        assertThat(neither.menuFor(person)).flatExtracting(MenuSection::items).doesNotContain(SETTINGS);
    }

    @Test
    void onlyTheOwnerHasSectionsPinnedToTheBottom() {
        for (Role role : Role.values()) {
            var actor = new Actor(UserId.newId(), role.name(), Set.of(role));

            assertThat(model.menuFor(actor))
                    .filteredOn(section -> section.section().placement() == NavigationSection.Placement.BOTTOM)
                    .as(role.name())
                    .extracting(MenuSection::section)
                    .isEqualTo(role == Role.OWNER ? List.of(ADMINISTRATION) : List.of());
        }
    }

    @Test
    void everyoneStartsOnTheOrders() {
        for (Role role : Role.values()) {
            var actor = new Actor(UserId.newId(), role.name(), Set.of(role));

            assertThat(model.menuFor(actor).getFirst().items().getFirst())
                    .as(role.name())
                    .isEqualTo(ORDERS);
        }
    }

    @Test
    void keysWorkOnlyForThoseTheirActionsAllow() {
        var owner = new Actor(UserId.newId(), "Ivan", Set.of(Role.OWNER));
        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));

        assertThat(model.actionsFor(owner)).containsExactly(NEW_ORDER, HELP_KEY);
        assertThat(model.actionsFor(anna)).containsExactly(NEW_ORDER, HELP_KEY);
        // Oleg takes the PC over from Anna: her new order key goes with her.
        assertThat(model.switchesTo(anna)).isTrue();
        assertThat(model.switchesTo(oleg)).isTrue();
        assertThat(model.actionsFor(oleg)).containsExactly(HELP_KEY);
    }

    @Test
    void anotherPersonStartsFromTheFirstScreen() {
        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));

        assertThat(model.switchesTo(anna)).isTrue();
        // Anna signs in again after the idle lock and finds her screen as she left it.
        assertThat(model.switchesTo(anna)).isFalse();
        assertThat(model.switchesTo(oleg)).isTrue();
    }

    @Test
    void offersThePeopleToSignInAs() {
        List<SignInChoices.Result> shown = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        model.loadSignInChoices(shown::add, failed::add);
        var anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        model.loadSignInChoices(shown::add, failed::add);

        assertThat(shown)
                .containsExactly(
                        new SignInChoices.Result(SignInMode.PIN, List.of()),
                        new SignInChoices.Result(
                                SignInMode.PIN,
                                List.of(new UserTile(anna.id(), "Anna", false, true, Optional.empty()))));
        assertThat(failed).isEmpty();
    }

    // TW-46: the shell opens the first-owner setup for an empty list, so a list it could not read must not look empty.
    @Test
    void aListThatCouldNotBeReadIsAFailureToRetryNotANewInstallation() {
        workflow.person("Anna", "2468", Role.FRONT_DESK);
        List<SignInChoices.Result> shown = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        var refusing = new Background() {
            @Override
            public <T> void run(
                    Supplier<? extends T> work,
                    Consumer<? super T> onDone,
                    Consumer<? super DomainException> onRefused) {
                onRefused.accept(new DomainException("database.busy"));
            }
        };

        model(new FailingBackground()).loadSignInChoices(shown::add, failed::add);
        model(refusing).loadSignInChoices(shown::add, failed::add);

        assertThat(shown).isEmpty();
        assertThat(failed).containsExactly("signIn.choices.failed", "database.busy");
    }

    // The owner's role already allows all the others do, so it alone says who they are.
    @Test
    void theRoleCaptionNamesEveryRoleUnlessTheOwnerHasThemAll() {
        var owner = new Actor(UserId.newId(), "Ivan", Set.of(Role.MECHANIC, Role.OWNER));
        var both = new Actor(UserId.newId(), "Anna", Set.of(Role.MECHANIC, Role.FRONT_DESK));
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));

        assertThat(model.roleKeys(owner)).containsExactly("access.role.OWNER");
        assertThat(model.roleKeys(both)).containsExactly("access.role.FRONT_DESK", "access.role.MECHANIC");
        assertThat(model.roleKeys(oleg)).containsExactly("access.role.MECHANIC");
    }

    @Test
    void theAvatarShowsTheInitialsOfTheFirstTwoWords() {
        assertThat(ShellViewModel.initials("Anna Petrova", Locale.ENGLISH)).isEqualTo("AP");
        assertThat(ShellViewModel.initials("  иван   сергеевич петров ", Locale.of("ru")))
                .isEqualTo("ИС");
        assertThat(ShellViewModel.initials("Oleg", Locale.ENGLISH)).isEqualTo("O");
    }

    @Test
    void thePersonChangesTheirPinOrLocksTheApp() {
        var pinDialogs = new ArrayList<String>();
        model.setPinDialogs(() -> pinDialogs.add("change"), () -> pinDialogs.add("set"));

        model.openPinDialog();
        assertThat(pinDialogs).as("nobody signed in").isEmpty();

        session.signIn(new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK)));
        assertThat(model.pinMenuKey()).isEqualTo("shell.user.changePin");
        model.openPinDialog();
        assertThat(pinDialogs).containsExactly("change");

        model.signOut();
        assertThat(session.signedIn()).isEmpty();
        assertThat(session.actorProperty().get()).isNull();
    }

    @Test
    void someoneWhoPickedTheirNameWithoutAPinSetsOneAndThenChangesIt() {
        var pinDialogs = new ArrayList<String>();
        var stored = new boolean[] {false};
        model.setPinDialogs(() -> pinDialogs.add("change"), () -> pinDialogs.add("set") && stored[0]);
        session.signInByName(new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC)), false);
        assertThat(model.pinMenuKey()).isEqualTo("shell.user.setPin");

        model.openPinDialog();
        assertThat(pinDialogs).as("closed without a PIN").containsExactly("set");
        assertThat(model.pinMenuKey()).isEqualTo("shell.user.setPin");

        stored[0] = true;
        model.openPinDialog();
        assertThat(model.pinMenuKey()).isEqualTo("shell.user.changePin");
        model.openPinDialog();
        assertThat(pinDialogs).containsExactly("set", "set", "change");
    }

    @Test
    void aFirstPinSetWhileTheAppLockedIsNotTheNextPersons() {
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));
        var boris = new Actor(UserId.newId(), "Boris", Set.of(Role.MECHANIC));
        model.setPinDialogs(() -> {}, () -> {
            // The idle lock and the next person's name pick while the dialog was open.
            session.lock();
            session.signInByName(boris, false);
            return true;
        });
        session.signInByName(oleg, false);

        model.openPinDialog();

        assertThat(session.current()).isEqualTo(boris);
        assertThat(model.pinMenuKey()).isEqualTo("shell.user.setPin");
    }

    @Test
    void onlyOwnersGetANewRecoveryCode() {
        var dialogs = new ArrayList<String>();
        model.setRecoveryCodeDialog(() -> dialogs.add("code"));
        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        var ivan = new Actor(UserId.newId(), "Ivan", Set.of(Role.OWNER));

        model.renewRecoveryCode();
        session.signIn(anna);
        model.renewRecoveryCode();
        assertThat(model.mayRenewRecoveryCode(anna)).isFalse();
        assertThat(dialogs).isEmpty();

        session.signIn(ivan);
        model.renewRecoveryCode();
        assertThat(model.mayRenewRecoveryCode(ivan)).isTrue();
        assertThat(dialogs).containsExactly("code");
    }

    @Test
    void theBrandNamesTheWorkshopOnceTheOwnerSavedIt() {
        model.loadWorkshopName();
        assertThat(model.workshopNameProperty().get()).as("locked").isEmpty();

        session.signIn(new Actor(UserId.newId(), "Ivan", Set.of(Role.OWNER)));
        model.loadWorkshopName();
        assertThat(model.workshopNameProperty().get()).as("not set up").isEmpty();

        workshop.change.handle(
                new ChangeWorkshop("Velo Service", null, null, null, null, null, null, null, PaperFormat.A4, null, 0));
        model.loadWorkshopName();
        assertThat(model.workshopNameProperty().get()).isEqualTo("Velo Service");
    }

    @Test
    void theTopBarStartsANewOrderForThoseWhoAcceptOrders() {
        var intake = new RecordingIntakeStarter();
        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));
        var ivan = new Actor(UserId.newId(), "Ivan", Set.of(Role.OWNER));
        assertThat(model.mayStartOrder(anna)).as("no intake in the app").isFalse();
        model.setIntakeStarter(intake);

        assertThat(model.mayStartOrder(ivan)).isTrue();
        assertThat(model.mayStartOrder(anna)).isTrue();
        assertThat(model.mayStartOrder(oleg)).isFalse();

        model.startOrder();
        session.signIn(oleg);
        model.startOrder();
        assertThat(intake.started).as("locked, then a mechanic").isEmpty();

        session.signIn(anna);
        model.startOrder();
        assertThat(intake.started).containsExactly("new");
    }

    @Test
    void theSideMenuCollapsesAndExpands() {
        assertThat(model.sideMenu().isCollapsed()).isFalse();

        model.sideMenu().toggle();
        assertThat(model.sideMenu().collapsedProperty().get()).isTrue();

        model.sideMenu().toggle();
        assertThat(model.sideMenu().isCollapsed()).isFalse();
    }

    @Test
    void anOrderIsFoundByItsNumberAndAMissingOneIsExplained() {
        var opened = new AtomicInteger();
        var failed = new ArrayList<String>();
        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        assertThat(model.mayFindOrder(anna)).isFalse();

        model.setOrderOpener((number, onDone, onRefused) -> onDone.accept(number.equals("2026-0142")));

        assertThat(model.mayFindOrder(anna)).isTrue();
        model.findOrder(" ", opened::incrementAndGet, failed::add);
        model.findOrder("2026-0142", opened::incrementAndGet, failed::add);
        assertThat(opened).hasValue(1);
        assertThat(failed).isEmpty();

        model.findOrder("2026-0143", opened::incrementAndGet, failed::add);
        assertThat(opened).hasValue(1);
        assertThat(failed).containsExactly("shell.findOrder.none");
    }
}
