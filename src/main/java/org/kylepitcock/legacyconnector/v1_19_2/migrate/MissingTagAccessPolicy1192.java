package org.kylepitcock.legacyconnector.v1_19_2.migrate;

/**
 * {@code CommandBuildContext.MissingTagAccessPolicy} (1.19.2, removed in 1.19.3): what a command argument did with a tag the registries did not have.
 * 1.21.1's command context decides that itself, so the policy a mod sets ({@link Common1192#missingTagAccessPolicy}) changes nothing.
 */
public enum MissingTagAccessPolicy1192 {
    CREATE_NEW,
    RETURN_EMPTY,
    FAIL
}
