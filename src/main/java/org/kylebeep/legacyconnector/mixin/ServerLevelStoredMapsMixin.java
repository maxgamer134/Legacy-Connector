package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.kylebeep.legacyconnector.core.StoredMaps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A map the game does not have may be one a 1.7.10 or 1.12.2 mod stored: up to 1.12.2 both were in one store ({@link StoredMaps}). */
@Mixin(ServerLevel.class)
public abstract class ServerLevelStoredMapsMixin {
    @Inject(method = "getMapData", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$storedByAMod(MapId id, CallbackInfoReturnable<MapItemSavedData> cir) {
        if (cir.getReturnValue() != null) return;
        MapItemSavedData stored = StoredMaps.find(((ServerLevel) (Object) this).getServer().overworld().getDataStorage(), id.id());
        if (stored != null) cir.setReturnValue(stored);
    }
}
