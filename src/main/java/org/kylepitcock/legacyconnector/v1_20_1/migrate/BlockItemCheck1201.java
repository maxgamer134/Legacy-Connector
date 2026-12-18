package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Names the registered block items that answer no block once registration is over. Code that walks the item registry ({@code for (Item i :
 * Registry.ITEM) if (i instanceof BlockItem b) use(b.getBlock())}) fails on such an item with a bare NullPointerException and no id; this line
 * says which item, of which class, so the translation step that left the block out can be found.
 */
public final class BlockItemCheck1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Registry");
    private static final int MAX_NAMED = 20;

    private BlockItemCheck1201() {}

    public static void install(IEventBus layerBus) {
        layerBus.addListener((FMLCommonSetupEvent e) -> check());
    }

    static void check() {
        List<String> found = new ArrayList<>();
        int count = 0;
        try {
            for (Item item : BuiltInRegistries.ITEM) {
                if (!(item instanceof BlockItem blockItem)) continue;
                Object block;
                try {
                    block = blockItem.getBlock();
                } catch (RuntimeException ex) {
                    block = null;
                }
                if (block != null) continue;
                count++;
                if (found.size() < MAX_NAMED) found.add(BuiltInRegistries.ITEM.getKey(item) + " (" + item.getClass().getName() + ")");
            }
        } catch (RuntimeException | LinkageError ex) {
            LOG.debug("Legacy Connector: block item check skipped", ex);
            return;
        }
        if (count > 0) LOG.warn("Legacy Connector: {} registered block item(s) have no block (getBlock() is null); code walking the item registry fails on them: {}{}",
                count, found, count > found.size() ? " ..." : "");
    }
}
