package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.MapDecorations1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/** Decorations a client receives: a record of a legacy subclass's own type becomes that subclass again ({@link MapDecorations1201#clientSide}). */
@Mixin(MapItemSavedData.class)
public abstract class MapDataClient1201Mixin {
    @ModifyVariable(method = "addClientSideDecorations", at = @At("HEAD"), argsOnly = true, require = 0)
    private List<MapDecoration> legacyconnector$legacySubclasses(List<MapDecoration> decorations) {
        return MapDecorations1201.clientSide(decorations);
    }
}
