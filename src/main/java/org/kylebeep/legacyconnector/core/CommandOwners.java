package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which mod a command of the shim lanes belongs to. Their brigadier commands run in the layer's own code, so nothing on the command itself says it;
 * the test driver asks here.
 */
public final class CommandOwners {
    private static final Map<String, String> OWNERS = new ConcurrentHashMap<>();

    private CommandOwners() {}

    public static void note(String command, String modId) {
        OWNERS.put(command, modId);
    }

    /** The mod id of the command of that name, or null. */
    public static String of(String command) {
        return OWNERS.get(command);
    }
}
