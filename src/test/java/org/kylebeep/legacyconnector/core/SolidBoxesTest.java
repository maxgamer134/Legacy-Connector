package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Fisk's Superheroes: EntityIronMan.getBoundingBox() of an open suit is a plate at its feet, a fifth narrower on each side. */
class SolidBoxesTest {
    private static final AABB PLATE = new AABB(0.12, 64, 0.12, 0.48, 64, 0.48);

    /** The class Entity needs the registries. */
    @BeforeAll
    static void registries() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void thePilotWalksIntoTheOpenSuit() {
        AABB walking = new AABB(-0.7, 64, 0, 0.2, 65.8, 0.6);
        assertNull(SolidBoxes.shape(PLATE, walking));
    }

    @Test
    void aPlateStillStopsAFall() {
        AABB falling = new AABB(0, 63.5, 0, 0.6, 66, 0.6);
        var shape = SolidBoxes.shape(PLATE, falling);
        assertNotNull(shape);
        assertEquals(64.0, shape.max(Direction.Axis.Y), 1.0E-9);
        assertEquals(-0.5, shape.collide(Direction.Axis.Y, new AABB(0, 64.5, 0, 0.6, 66.3, 0.6), -1.0), 1.0E-6);
    }

    @Test
    void aFullBoxStaysAsItIs() {
        AABB box = new AABB(0, 64, 0, 1, 65, 1);
        assertEquals(box, SolidBoxes.shape(box, box).bounds());
    }

    /** Made without its constructor: no world is needed to ask it for its box. */
    private static class Solid extends Entity {
        Solid(EntityType<?> type, Level level) {
            super(type, level);
        }

        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}

        @Override protected void readAdditionalSaveData(CompoundTag tag) {}

        @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    }

    private static final class Suit extends Solid implements SolidBoxes.Owner {
        AABB box;

        Suit(EntityType<?> type, Level level) {
            super(type, level);
        }

        @Override public AABB mcc$solidBox() {
            return box;
        }
    }

    private static <E> E made(Class<E> type) throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
    }

    /** Lithium reads the entities of an area itself, and grows the area by 1.0E-7 before. */
    @Test
    void whoReadsTheEntitiesItselfFindsTheOpenSuitOnlyWhereItsPlateIs() throws Exception {
        Solid boat = made(Solid.class);
        Suit open = made(Suit.class), plain = made(Suit.class);
        open.box = PLATE;
        List<Entity> found = List.of(boat, open, plain);
        // the pilot on the same ground walks in, and stands in it
        for (AABB area : List.of(new AABB(-0.7, 64, 0, 0.2, 65.8, 0.6), new AABB(0, 64, 0, 0.6, 65.8, 0.6))) {
            assertEquals(List.of(boat, plain), SolidBoxes.reaching(found, area.inflate(1.0E-7D)));
        }
        // somebody falls onto it
        assertSame(found, SolidBoxes.reaching(found, new AABB(0, 63.5, 0, 0.6, 66, 0.6).inflate(1.0E-7D)));
        // the same at heights whose numbers are not exact
        for (double y : new double[] {64.9375, 11.0 / 3.0, -0.1, 1999.7}) {
            open.box = PLATE.move(0, y - 64, 0);
            assertEquals(List.of(boat, plain), SolidBoxes.reaching(found, new AABB(0, open.box.minY, 0, 0.6, open.box.minY + 1.8, 0.6).inflate(1.0E-7D)), "at " + y);
        }
    }

    @Test
    void whoReadsTheEntitiesItselfGetsTheBoxOfTheLegacyClass() throws Exception {
        AABB whole = new AABB(0, 64, 0, 0.6, 65.8, 0.6);
        Suit open = made(Suit.class), plain = made(Suit.class);
        open.box = PLATE;
        AABB plate = SolidBoxes.of(open, whole);
        assertEquals(0.12, plate.minX);
        assertEquals(64.0, plate.maxY);
        assertEquals(64.0 - SolidBoxes.PLATE, plate.minY, 1.0E-12);
        assertSame(whole, SolidBoxes.of(plain, whole)); // leaves it to the game
        assertSame(whole, SolidBoxes.of(made(Solid.class), whole));
    }
}
