package org.kylebeep.legacyconnector.fabric.v1_16_5;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.kylebeep.legacyconnector.fabric.v1_20_1.FabricConventionTags;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ToolType1165;
import org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;

/**
 * Fabric API 1.16.5's {@code FabricToolTags}: the items that count as a kind of tool. Vanilla has these tags since 1.19.4, so {@code fabric:pickaxes} is
 * {@code minecraft:pickaxes} here and in the mods' data (the loader's {@code FabricTags}).
 */
public final class LegacyToolTags {
    public static final Tag1171<Item> AXES = tag("axes");
    public static final Tag1171<Item> HOES = tag("hoes");
    public static final Tag1171<Item> PICKAXES = tag("pickaxes");
    public static final Tag1171<Item> SHOVELS = tag("shovels");
    public static final Tag1171<Item> SWORDS = tag("swords");
    public static final Tag1171<Item> SHEARS = tag("shears");

    private LegacyToolTags() {}

    private static Tag1171<Item> tag(String name) {
        return NamedTag1171.of(FabricConventionTags.create(Registries.ITEM, Identifier.fromNamespaceAndPath("fabric", name)));
    }

    /** The tool type of a tool tag; null for swords, shears and tags of other mods, whose blocks have no mining tag in 1.21.1. */
    static ToolType1165 type(Tag1171<Item> tag) {
        if (tag == AXES) return ToolType1165.AXE;
        if (tag == HOES) return ToolType1165.HOE;
        if (tag == PICKAXES) return ToolType1165.PICKAXE;
        if (tag == SHOVELS) return ToolType1165.SHOVEL;
        return null;
    }
}
