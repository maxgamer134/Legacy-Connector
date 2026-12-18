package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * A 1.20.1 plugin's Jade 11 {@code IServerExtensionProvider}: Jade 11 asked it for its view groups with {@code getGroups(player, level, target,
 * showDetails)}, Jade 15 asks {@code getGroups(accessor)}. The class implements this interface (lib-bridges.tsv, {@code self:} row) and gets the Jade 15
 * method, answered by {@link JadeCompat#serverGroups}, which calls the plugin's own method (its erased bridge has exactly this signature).
 */
public interface JadeServerExtension1201 {
    @SuppressWarnings("rawtypes")
    List getGroups(ServerPlayer player, ServerLevel level, Object target, boolean showDetails);
}
