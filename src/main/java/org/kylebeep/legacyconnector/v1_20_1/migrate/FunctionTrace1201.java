package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.Identifier;

/** 1.17 to 1.20.1's {@code ServerFunctionManager.TraceCallbacks}, handed to a function's entries ({@link FunctionEntry1201}); null without a trace. */
public interface FunctionTrace1201 {
    void onCommand(int depth, String command);

    void onReturn(int depth, String command, int result);

    void onError(int depth, String message);

    void onCall(int depth, Identifier function, int size);
}
