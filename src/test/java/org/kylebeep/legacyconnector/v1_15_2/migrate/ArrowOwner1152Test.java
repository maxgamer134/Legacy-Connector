package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.14's and 1.15's public arrow field {@code ownerUUID} (#717). */
class ArrowOwner1152Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theOwnersIdIsReadAndWritten() throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var arrow = (net.minecraft.world.entity.projectile.arrow.Arrow) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(net.minecraft.world.entity.projectile.arrow.Arrow.class);
        var shooter = (net.minecraft.world.entity.monster.zombie.Zombie) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(net.minecraft.world.entity.monster.zombie.Zombie.class);
        UUID id = new UUID(1, 2);
        shooter.setUUID(id);
        arrow.setOwner(shooter);
        assertEquals(id, Misc1152.arrowOwnerUuid(arrow));
        Misc1152.setArrowOwnerUuid(arrow, null);
        assertNull(Misc1152.arrowOwnerUuid(arrow));
        assertNull(arrow.getOwner(), "the owner the arrow remembered is dropped with the id");
        arrow.setOwner(shooter);
        arrow.setOwner(null);
        assertSame(shooter, arrow.getOwner(), "control: the game's own setOwner ignores null");
        Misc1152.setArrowOwner(arrow, null);
        assertNull(arrow.getOwner());
        assertNull(Misc1152.arrowOwnerUuid(arrow));
        // the owner fields of the other projectiles (fireballs, thrown items)
        var fireball = (net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball) ((sun.misc.Unsafe) unsafe.get(null))
                .allocateInstance(net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball.class);
        Misc1152.setProjectileOwner(fireball, shooter);
        assertSame(shooter, fireball.getOwner());
        Misc1152.setProjectileOwner(fireball, null);
        assertNull(fireball.getOwner());
        Mobs1152.setOwner(fireball, shooter);
        Mobs1152.setOwner(fireball, null);
        assertNull(fireball.getOwner());
    }
}
