package org.kylebeep.legacyconnector.v1_17_1.migrate;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import legacyconnector.v1_21_1.net.minecraft.world.item.Tier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat;

/** Members 1.17.1 mods use that later versions changed, found by the offline probe (forward stage A2). */
public final class ProbeGaps1171 {
    private ProbeGaps1171() {
    }

    /** Forge 37 {@code tier.getTag()}: a {@code Tag} then, a {@code TagKey} since 1.18.2. */
    @SuppressWarnings("unchecked")
    public static Tag1171<Block> tierTag(Tier tier) {
        Object tag = Round6Compat.declaredTierTag(tier);
        if (tag instanceof TagKey<?> key) return NamedTag1171.of((TagKey<Block>) key);
        return tag instanceof Tag1171<?> own ? (Tag1171<Block>) own : null;
    }

    /** {@code super(type, tag, level, settings)} of 1.17's {@code TemplateStructurePiece}: 1.18 takes the level's template manager. */
    public static StructureTemplateManager templateManager(ServerLevel level) {
        return level.getStructureManager();
    }
}
