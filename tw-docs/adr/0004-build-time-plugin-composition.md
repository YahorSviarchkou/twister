# 0004. Build-time plugin composition

- **Status:** Accepted (target architecture; MVP scope below)
- **Date:** 2026-11-21
- **Deciders:** project owner (accepted 2026-11-22)
- **Amended:** 2026-12-06 by the owner, while implementing #91: navigation items belong to navigation sections, which are open beans too (see [Navigation sections](#navigation-sections)).
- **Amended:** 2026-12-06 by the owner, while implementing #90: a section has a placement, top or pinned to the bottom of the side panel; Administration is pinned to the bottom.
- **Amended:** 2026-12-24 while implementing #159: Work starts with the summary, so it is the screen after sign-in instead of the orders.

## Context

The owner wants to assemble both a desktop and a web app from plugins with different adapters. The current modules have no plugin mechanism; `tw-fx-plugin-api` is empty and tied to JavaFX by name. Details: [extension architecture](../notes/2026-11-15-extension-architecture.md).

## Decision

We will compose applications at build time:

- `tw-api` holds the domain, ports, domain events and extension-point interfaces, in plain Java without Spring types;
- `tw-kernel` holds use cases, state machines, the extension registry and the event bus;
- adapters (`tw-store-jpa`, `tw-store-remote`), shells (`tw-shell-javafx`, `tw-shell-web`, `tw-rest`) and plugins depend only on `tw-api`;
- an application is an assembly module that picks the kernel, adapters, a shell and plugins; plugins register through Spring Boot auto-configuration and are switched by properties;
- plugins contribute behaviour through domain events and `TransitionGuard`, integrations through provider interfaces, and UI through declarative contributions rendered by each shell.

Runtime loading of plugin jars (PF4J) is out of scope until third parties write plugins.

## MVP scope (accepted 2026-11-22)

Until phase 2 the build keeps five modules: `tw-core`, `tw-workflow`, `tw-persistence-api`, `tw-fx-javafx-starter`, `tw-app-desktop`. There is no `tw-api` module, no plugin modules, no UI slots and no module renames; ports live in `tw-workflow`. The full layout above is the target, reached when a second assembly or the first plugin appears.

Condition of acceptance: adding a feature later must not require rewriting existing modules. The MVP code therefore follows these rules (also in `.claude/rules/architecture.md`):

- Dependencies point only towards the domain. Gradle module boundaries and ArchUnit tests enforce this.
- Ports are plain Java interfaces with domain types only (no Spring Data, JPA or JavaFX types), so moving them to `tw-api` later is a package move.
- Packages are split by feature (`order`, `customer`, `vehicle`, `stock`, `billing`, `access`) with the same names in every module, so a feature can be extracted into its own module by moving packages.
- One use case is one handler class. A new feature adds handlers; it does not change existing ones.
- Side effects of a state change are listeners of domain events (after commit), not code added to an existing use case.
- Behaviour that varies (documents, notifications, fiscal registers, approval policy) sits behind a port with implementations chosen by configuration; the core never checks which implementation it has.
- Each module registers its beans through its own Spring Boot auto-configuration; the assembly chooses features by its dependencies.
- Navigation items and screens are beans collected by the shell, not a hard-coded menu, so they become the `nav.item` contribution later.

## Navigation sections

Added 2026-12-06 (#91). The side menu is grouped into captioned sections; sections are part of the future `nav.item` contribution:

- A section is a bean with an id, a caption key and a placement (`NavigationSection` in the desktop shell): `TOP` (the default) below the brand, or `BOTTOM`, pinned to the bottom of the side panel above the signed-in person, with the free space between. Its `@Order` gives its position among the sections of its placement. The set is open: a plugin may declare a section of its own.
- Every navigation item names the id of its section; its `@Order` gives its position among the items of that section. A plugin may put items into an existing section by naming its id.
- The app does not start when an item names a section nobody declared, or when two sections share an id, so a typo never hides a screen silently.
- The menu of a signed-in person shows the top sections in order, then the bottom ones, each with the items their permissions allow; a section with none of them is left out. When the window is too low, the top sections scroll and the bottom ones stay in sight. After sign-in the shell opens the first item shown.
- The shell declares the app-wide sections, gaps left between their positions for plugins: Work (`work`, 0: summary, orders, customers) and Catalogues (`catalogues`, 50: price list, spares) at the top, Administration (`administration`, 100: staff, workshop) at the bottom. Administration comes last so that the first item after sign-in is never an owner's setting.
## Options considered

- **Runtime plugins now (PF4J)** — flexible, but class-loader isolation and version compatibility cost a lot before the core works.
- **No plugin structure** — simplest, but desktop and web would duplicate wiring.
- **Build-time composition** — proposed.

## Consequences

- Module renames (deferred until the target layout, see MVP scope): `tw-core` → base of `tw-api`, `tw-workflow` → `tw-kernel`, `tw-persistence-api` → `tw-store-jpa`, `tw-fx-javafx-starter` → `tw-shell-javafx`.
- DAO ports lose `Page`/`Pageable`; `tw-kernel` stops depending on `spring-boot-starter-data-jpa`.
- An ArchUnit test enforces that plugins depend only on `tw-api`.
