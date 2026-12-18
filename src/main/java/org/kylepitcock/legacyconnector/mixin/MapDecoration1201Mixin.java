package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyDecorationRender;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.MapDecorations1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 1.20.1's open {@code MapDecoration} on 1.21.1's record: Forge's {@code render(int)} is put back (a mod's subclass overrides it), and a subclass the
 * loader listed stores its own type, so it reaches the client as itself ({@link MapDecorations1201}).
 */
@Mixin(MapDecoration.class)
public abstract class MapDecoration1201Mixin implements LegacyDecorationRender {
    @ModifyVariable(method = "<init>", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/level/saveddata/maps/MapDecoration;type:Lnet/minecraft/core/Holder;"), argsOnly = true, require = 0)
    private Holder<MapDecorationType> legacyconnector$ownType(Holder<MapDecorationType> type) {
        return MapDecorations1201.ownType(this, type);
    }

    /** Forge 1.20.1: false draws the type's icon. */
    @Override
    public boolean render(int index) {
        return false;
    }
}
