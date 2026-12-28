package org.kylebeep.legacyconnector.core.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What the add packet of a Forge-spawned entity carries, per vanilla base class that reads it back. The entities are made without their constructors (which
 * need a world); only the fields the values come from are set.
 */
class ForgeSpawnDataTest {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static <T> T bare(Class<T> type) throws ReflectiveOperationException {
        Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object unsafe = field.get(null);
        return type.cast(unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type));
    }

    private static void set(Class<?> owner, Object target, String name, Object value) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test
    void fallingBlockIsNotAir() throws ReflectiveOperationException {
        assertEquals(Block.getId(Blocks.SAND.defaultBlockState()), ForgeSpawnData.data(bare(FallingBlockEntity.class)));
    }

    @Test
    void projectilesCarryTheirOwner() throws ReflectiveOperationException {
        Entity owner = bare(ItemEntity.class);
        set(Entity.class, owner, "id", 42);
        for (Class<? extends Projectile> type : java.util.List.of(Snowball.class, Arrow.class, SmallFireball.class, FishingHook.class)) {
            Projectile projectile = bare(type);
            assertEquals(0, ForgeSpawnData.data(projectile), type.getSimpleName());
            set(Projectile.class, projectile, "cachedOwner", owner);
            assertEquals(42, ForgeSpawnData.data(projectile), type.getSimpleName());
            assertNull(ForgeSpawnData.attachedAt(projectile));
        }
    }

    @Test
    void hangingEntitiesCarryDirectionAndBlock() throws ReflectiveOperationException {
        BlockPos at = new BlockPos(3, 4, 5);
        for (Class<? extends HangingEntity> type : java.util.List.of(ItemFrame.class, Painting.class)) {
            HangingEntity hanging = bare(type);
            set(HangingEntity.class, hanging, "direction", Direction.WEST);
            set(BlockAttachedEntity.class, hanging, "pos", at);
            assertEquals(Direction.WEST.get3DDataValue(), ForgeSpawnData.data(hanging), type.getSimpleName());
            assertEquals(at, ForgeSpawnData.attachedAt(hanging), type.getSimpleName());
        }
        LeashFenceKnotEntity knot = bare(LeashFenceKnotEntity.class);
        set(BlockAttachedEntity.class, knot, "pos", at);
        assertEquals(0, ForgeSpawnData.data(knot));
        assertEquals(at, ForgeSpawnData.attachedAt(knot));
    }

    @Test
    void otherEntitiesCarryNothing() throws ReflectiveOperationException {
        Entity item = bare(ItemEntity.class);
        assertEquals(0, ForgeSpawnData.data(item));
        assertNull(ForgeSpawnData.attachedAt(item));
    }
}
