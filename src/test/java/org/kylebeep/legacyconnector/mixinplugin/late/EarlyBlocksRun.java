package org.kylebeep.legacyconnector.mixinplugin.late;

import com.mojang.serialization.Lifecycle;
import java.util.Map;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/** {@link EarlyBlocksTest}'s process, whose {@code MappedRegistry} has the mixin. */
public final class EarlyBlocksRun {
    private EarlyBlocksRun() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        MappedRegistry<Block> blocks = new MappedRegistry<>(ResourceKey.<Block>createRegistryKey(ResourceLocation.parse("example:blocks")), Lifecycle.stable(), true);
        Block early = made(blocks, "1.16.5"), never = made(blocks, "1.16.5");
        blocks.freeze();
        blocks.unfreeze();
        Registry.register(blocks, ResourceLocation.parse("example:early"), early);
        System.out.println("EARLY closed without it, opened, registered " + blocks.getKey(early));
        blocks.freeze();
        blocks.unfreeze();
        System.out.println("EARLY closed with it, opened, waiting " + blocks.unregisteredIntrusiveHolders.size());
        blocks.freeze();
        System.out.println("EARLY closed again");
        blocks.unfreeze();
        made(blocks, "");
        String how = "closed";
        try {
            blocks.freeze();
        } catch (IllegalStateException e) {
            how = "refused";
        }
        System.out.println("EARLY the game's own: " + how);
        System.out.flush();
        System.exit(0);
    }

    /** A block that a jar of that version made (none: the game or a mod of today), with its holder in the registry. */
    private static Block made(MappedRegistry<Block> blocks, String version) throws Exception {
        Block block = Allocated.of(Block.class);
        blocks.createIntrusiveHolder(block);
        if (!version.isEmpty()) {
            var field = LegacyCallers.class.getDeclaredField("BUILT_BY");
            field.setAccessible(true);
            @SuppressWarnings("unchecked") Map<Object, String> by = (Map<Object, String>) field.get(null);
            by.put(block, version);
        }
        return block;
    }
}
