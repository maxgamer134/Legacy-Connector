package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerFunctionManager;
import org.kylebeep.legacyconnector.mixin.FunctionLibraryFunctionsAccess;
import org.kylebeep.legacyconnector.mixin.FunctionManagerLibraryAccess;

/** Forward stage A0 (1.15.2 and older): the function manager's own map of the loaded functions, in the function library since 1.16. */
public final class Functions1152 {
    private Functions1152() {}

    /** {@code manager.getFunctions()} and the field {@code functions}. */
    public static Map<Identifier, CommandFunction<CommandSourceStack>> functions(ServerFunctionManager manager) {
        return ((FunctionManagerLibraryAccess) manager).legacyconnector$library().getFunctions();
    }

    /** {@code manager.functions = map}: until the next reload, as in 1.15. */
    @SuppressWarnings("unchecked")
    public static void setFunctions(ServerFunctionManager manager, Map<?, ?> functions) {
        ((FunctionLibraryFunctionsAccess) ((FunctionManagerLibraryAccess) manager).legacyconnector$library())
                .legacyconnector$setFunctions((Map<Identifier, CommandFunction<CommandSourceStack>>) functions);
    }
}
