package com.twister.workflow.access;

/** The fake the scenarios run on keeps the same contract as the storage adapter. */
class InMemoryUserAccountsTest extends UserAccountsContract {

    @Override
    protected UserAccounts accounts() {
        return new InMemoryUserAccounts();
    }
}
