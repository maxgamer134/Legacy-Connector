package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import static org.kylepitcock.legacyconnector.loader.transform.compat.ports.Asm.*;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * MOD-SPECIFIC FIXES: Gany's Surface 1.12.x (1.7.10). Most of the mod back-ported 1.8 content that modern vanilla has: those features are
 * switched off after the mod reads its config, so the game has one andesite, one spruce door, one banner. The mod's own additions (wood
 * chests, ladders and bookshelves of every wood, work tables, basalt, ...) stay on.
 */
final class GanysSurfaceFixes {
    private static final String P = "ganymedes01/ganyssurface/";

    /** Config switches of features modern vanilla has (each a {@code GanysSurface.enableX} boolean). */
    private static final List<String> VANILLA_NOW = List.of(
            "enable18Stones", "enablePrismarineStuff", "enableBanners", "enableDoors", "enableFences", "enableIronTrapdoor",
            "enableInvertedDaylightSensor", "enableRedSandstone", "enableSlimeBlock", "enableSponge", "enableCoarseDirt", "enableMutton",
            "enableBeetroots", "enableSilkTouchingMushrooms", "enable18Enchants", "enableWoodenButtons", "enableWoodenPressurePlates",
            "enableWoodenSigns", "enableWoodenTrapdoors", "enableSpawnEggs", "enableDispenserShears", "enableEndermanDropsBlocks",
            "enableStoneBrickRecipes");

    private GanysSurfaceFixes() {}

    static List<PortFix> all() {
        return List.of(
                PortFix.of(P + "configuration/ConfigurationHandler", "Features modern vanilla has (1.8 stones, prismarine, banners, wood doors, fences, signs, buttons, trapdoors, red sandstone, slime blocks, ...) are switched off after the config is read", (c, a) -> {
                    MethodNode m = a.method("syncConfigs");
                    if (m == null) return false;
                    List<String> present = new ArrayList<>();
                    for (String name : VANILLA_NOW) {
                        if (!find(m, field(Opcodes.PUTSTATIC, name)).isEmpty()) present.add(name);
                    }
                    if (present.isEmpty()) return false;
                    String owner = P + "GanysSurface";
                    beforeReturns(m, () -> {
                        List<AbstractInsnNode> code = new ArrayList<>();
                        for (String name : present) {
                            code.add(insn(Opcodes.ICONST_0));
                            code.add(new FieldInsnNode(Opcodes.PUTSTATIC, owner, name, "Z"));
                        }
                        return code.toArray(AbstractInsnNode[]::new);
                    });
                    grow(m, 1, 0);
                    return true;
                }));
    }
}
