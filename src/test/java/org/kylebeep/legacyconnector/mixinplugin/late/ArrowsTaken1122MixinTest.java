package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.tree.MethodInsnNode;

/** The game's bow, with the layer's mixin applied by the real Mixin, asks after both of its own questions about the arrow. */
class ArrowsTaken1122MixinTest {
    @Test
    void theBowAsks(@TempDir Path dir) throws Exception {
        var bow = PutBackHooks1165MixinTest.applied(dir, "ProjectileWeaponLegacyArrow1122Mixin", "net.minecraft.world.item.ProjectileWeaponItem");
        var calls = new ArrayList<String>();
        for (var m : bow.methods) {
            if (!m.name.equals("useAmmo")) continue;
            for (var insn : m.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                for (String name : List.of("hasInfiniteMaterials", "legacyInfinite", "processAmmoUse", "changedInfinity")) if (call.name.contains(name)) calls.add(name);
            }
        }
        assertEquals(List.of("hasInfiniteMaterials", "legacyInfinite", "processAmmoUse", "changedInfinity"), calls);
    }
}
