package org.kylebeep.legacyconnector.mixin;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.kylebeep.legacyconnector.core.original.OriginalDimensions;
import org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A legacy mod dimension keeps the chunks a world saved under another of its keys: when the folder of its key
 * ({@code dimensions/lotr/middle_earth}) does not exist and the folder of an older key does ({@code dimensions/legacyconnector/dim_100},
 * written before dimensions had names), the level uses that one. Turning a name off finds the named folder the same way.
 *
 * <p>In a world of the original game a mod's dimension is where the old game left it, {@code DIM7} ({@link OriginalDimensions#folder}): answered
 * here, so that the game's own storage and everything that asks for a dimension's folder (mods' files beside the chunks) agree.</p>
 */
@Mixin(DimensionType.class)
public abstract class DimensionStorageFolderMixin {
    @org.spongepowered.asm.mixin.Unique
    private static final java.util.Set<String> LEGACYCONNECTOR$LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Inject(method = "getStorageFolder", at = @At("RETURN"), cancellable = true, require = 0)
    private static void legacyconnector$oldFolder(ResourceKey<Level> key, Path levelFolder, CallbackInfoReturnable<Path> cir) {
        Path folder = cir.getReturnValue();
        if (folder == null || key.location().getNamespace().equals("minecraft")) return;
        Path original = OriginalDimensions.folder(key, levelFolder, folder);
        if (!original.equals(folder)) {
            cir.setReturnValue(original);
            return;
        }
        if (Files.isDirectory(folder)) return;
        java.util.List<ResourceLocation> others = new java.util.ArrayList<>(LegacyDimensions.otherKeys(key.location()));
        others.addAll(org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.otherKeys(key.location()));
        ResourceLocation other = org.kylebeep.legacyconnector.core.FormerDimensionKeys.saved(levelFolder, key.location(), others);
        if (other == null) return;
        Path old = org.kylebeep.legacyconnector.core.FormerDimensionKeys.folder(levelFolder, other);
        if (LEGACYCONNECTOR$LOGGED.add(key.location() + " " + old)) { // the game asks for the folder several times per level
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Dimensions").info("Dimension {} uses the folder of its older key {}", key.location(), other);
        }
        cir.setReturnValue(old);
    }
}
