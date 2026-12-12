package com.twister.workflow.shared;

/**
 * The database holds a schema from a newer version of the application than this one, which must then not open it
 * (tw-docs/adr/0009). Thrown by the persistence adapter while the application starts, before anything is written;
 * the assembly tells the user to update the application.
 */
public class NewerDatabaseException extends RuntimeException {

    private final String databaseVersion;
    private final String knownVersion;

    /**
     * @param databaseVersion the newest schema version recorded in the database
     * @param knownVersion the newest schema version this build can create, {@code 0} when it knows none
     */
    public NewerDatabaseException(String databaseVersion, String knownVersion) {
        super("The database has schema version %s, this build knows versions up to %s"
                .formatted(databaseVersion, knownVersion));
        this.databaseVersion = databaseVersion;
        this.knownVersion = knownVersion;
    }

    public String databaseVersion() {
        return databaseVersion;
    }

    public String knownVersion() {
        return knownVersion;
    }
}
