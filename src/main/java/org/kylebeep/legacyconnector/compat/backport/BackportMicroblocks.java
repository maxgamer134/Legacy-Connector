package org.kylebeep.legacyconnector.compat.backport;

import java.lang.reflect.Method;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ImcHooks;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaEquivalents;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo;
import org.slf4j.LoggerFactory;

/**
 * Forge Multipart's microblocks (covers, panels, strips) of the copies {@link BackportSwitches} switched off. Their materials are listed by block name in the
 * pack's {@code config/microblocks.cfg}, and a saved microblock holds that name ({@code etfuturum:concrete_5}). Without the copy the mod skips the line, and a
 * name it does not know becomes some other material when the world loads. The game's own block takes the line here, under the copy's name.
 */
public final class BackportMicroblocks {
    private BackportMicroblocks() {}

    /** Whether the list still holds a block's name with this metadata: no registered block took it. */
    interface Listed {
        boolean test(String name, int meta) throws ReflectiveOperationException;
    }

    interface Materials {
        void add(String name, int meta, Block block, int blockMeta) throws ReflectiveOperationException;
    }

    /** After every mod's init (the list is read in the microblock mod's), before its postInit numbers the materials. */
    public static void register() {
        ImcHooks.beforeDelivery("ForgeMicroblock", () -> {
            if (!BackportSwitches.any()) return;
            try {
                int added = fill();
                if (added > 0) LoggerFactory.getLogger("LegacyConnector/Backport").info("{} microblock material(s) of copies that are switched off use the game's blocks", added);
            } catch (ReflectiveOperationException e) {
                LoggerFactory.getLogger("LegacyConnector/Backport").warn("Microblocks of the copies that are switched off have no material", e);
            }
        });
    }

    static int add(Listed listed, Materials to) throws ReflectiveOperationException {
        int added = 0;
        for (BackportIds.Entry e : BackportIds.allBlocks().values()) {
            if (!BackportSwitches.replaced(e.mod, e.switches)) continue;
            String name = e.mod + ":" + e.name;
            Block own = null;
            for (int meta = 0; meta < 16; meta++) {
                if (!listed.test(name, meta)) continue;
                BlockState state = e.states[meta];
                Block block = BlockBridge.legacyBlock(state);
                int blockMeta = BlockBridge.legacyMeta(state);
                if (BlockBridge.toModern(block, blockMeta).getBlock() != state.getBlock()) { // read as an older block on purpose (a deepslate ore as the ore)
                    if (own == null) own = ownBlock(name, e.states);
                    block = own;
                    blockMeta = meta;
                }
                to.add(name, meta, block, blockMeta);
                added++;
            }
        }
        return added;
    }

    /** A block of the material alone that is these states; what other code reads for them stays as it is. */
    private static Block ownBlock(String name, BlockState[] states) {
        Block own = new Block(new VanillaInfo(name, -1, states[0].getBlock()));
        VanillaEquivalents.standFor(own, states);
        return own;
    }

    private static int fill() throws ReflectiveOperationException {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Object config = module(loader, "ConfigContent$"), registry = module(loader, "MicroMaterialRegistry$"), materials = module(loader, "BlockMicroMaterial$");
        Object names = Declared.publicMethod(config.getClass(), "codechicken$microblock$ConfigContent$$nameMap").invoke(config);
        Class<?> map = Class.forName("scala.collection.Map", false, loader);
        Method has = map.getMethod("contains", Object.class), get = map.getMethod("apply", Object.class),
                holds = Class.forName("scala.collection.Seq", false, loader).getMethod("contains", Object.class);
        var make = Class.forName("codechicken.microblock.BlockMicroMaterial", true, loader).getConstructor(Block.class, int.class);
        Method key = Declared.publicMethod(materials.getClass(), "materialKey", String.class, int.class);
        Method add = Declared.publicMethod(registry.getClass(), "registerMaterial", Class.forName("codechicken.microblock.MicroMaterialRegistry$IMicroMaterial", false, loader), String.class);
        return add((name, meta) -> (boolean) has.invoke(names, name) && (boolean) holds.invoke(get.invoke(names, name), meta),
                (name, meta, block, blockMeta) -> add.invoke(registry, make.newInstance(block, blockMeta), key.invoke(materials, name, meta)));
    }

    private static Object module(ClassLoader loader, String name) throws ReflectiveOperationException {
        return Class.forName("codechicken.microblock." + name, true, loader).getField("MODULE$").get(null);
    }
}
