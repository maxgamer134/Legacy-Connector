package org.kylebeep.legacyconnector.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NeoForge refuses a second {@code setLootTableId}, also with the name the table already has. A mod for another loader copies the name onto the table it
 * rebuilds (porting_lib's builder), and the loader's own loot API then names it again (Fabric's), which stopped the loot load. The same name is no rename.
 */
@Mixin(LootTable.class)
public abstract class LootTableSameNameMixin {
    @Inject(method = "setLootTableId", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$sameName(Identifier id, CallbackInfo ci) {
        // the getter, not the field: a mod's mixin may replace both accessors with a field of its own
        if (id != null && id.equals(((LootTable) (Object) this).getLootTableId())) ci.cancel();
    }
}
