package com.twister.workflow.access;

class InMemoryAccessEventsTest extends AccessEventsContract {

    private final InMemoryAccessEvents events = new InMemoryAccessEvents();
    private final InMemoryUserAccounts accounts = new InMemoryUserAccounts();

    @Override
    protected AccessEvents events() {
        return events;
    }

    @Override
    protected UserAccounts accounts() {
        return accounts;
    }
}
