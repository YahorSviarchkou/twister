package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import java.util.List;
import java.util.Optional;

/** Storage of staff accounts. A workshop has a handful, so they are read all at once. */
public interface UserAccounts {

    /** The account with this id, if it exists. */
    Optional<UserAccount> find(UserId id);

    /**
     * The account with this id.
     *
     * @throws NotFoundException if there is none
     */
    default UserAccount get(UserId id) {
        return find(id).orElseThrow(() -> new NotFoundException("user", id));
    }

    /** Every account, active or not, in no particular order. */
    List<UserAccount> all();

    /**
     * Saves the account if nobody saved it since it was loaded (optimistic locking).
     *
     * <p>{@link UserAccount#version()} {@code 0} means a new account: no account with its id may be stored yet. Any
     * other version must equal the stored one. A save that changes something increases the stored version by one, and one
     * that changes nothing keeps it; the saved object keeps its old version, so the next change starts from {@link
     * #find}.
     *
     * @throws StaleDataException if a new account's id is already stored, or the stored version differs
     */
    void save(UserAccount account);
}
