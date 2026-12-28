package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122.VILLAGE_DOOR/CHURCH_BUILT}) at 1.21's jigsaw villages, which replaced 1.12's village pieces:
 * <ul>
 * <li>{@code StructureVillagePieces.Village.biomeDoor} (the door of a village's biome): the doors of the village templates. A processor added to the
 * placement settings of village templates ({@code village/...}) asks the hook for the door of the biome at each door and swaps the block, keeping facing,
 * half, hinge and open.</li>
 * <li>{@code StructureVillagePieces.Church.addComponentParts} (the church built): the village temple templates ({@code village/<type>/houses/<type>_temple_N},
 * zombie variants too). Once a temple is placed in a chunk the hook gets a legacy church view whose coordinates put the church's altar spot at the
 * temple's cleric work site.</li>
 * </ul>
 * A no-op without such hooks.
 */
@CoremodHook
@Mixin(SinglePoolElement.class)
public abstract class SinglePoolElementGame1122Mixin {
    @Shadow
    @Final
    protected Either<Identifier, StructureTemplate> template;

    @ModifyReturnValue(method = "getSettings", at = @At("RETURN"), require = 0)
    private StructurePlaceSettings legacyconnector$coremodVillageDoors(StructurePlaceSettings settings) {
        if (!CoremodSitesGame1122.VILLAGE_DOOR.listed()) return settings;
        return CoremodSitesGame1122.villageDoors(template.left().orElse(null), settings);
    }

    @ModifyReturnValue(method = "place", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$coremodTempleBuilt(boolean placed, StructureTemplateManager templates, WorldGenLevel level, StructureManager structures,
            ChunkGenerator generator, BlockPos offset, BlockPos pos, Rotation rotation, BoundingBox box, RandomSource random, LiquidSettings liquid,
            boolean keepJigsaws) {
        if (!placed || !CoremodSitesGame1122.CHURCH_BUILT.listed()) return placed;
        Identifier id = template.left().orElse(null);
        if (CoremodSitesGame1122.isVillageTemple(id)) {
            CoremodSitesGame1122.templeBuilt(level, ((SinglePoolElement) (Object) this).getBoundingBox(templates, offset, rotation), box);
        }
        return placed;
    }
}
