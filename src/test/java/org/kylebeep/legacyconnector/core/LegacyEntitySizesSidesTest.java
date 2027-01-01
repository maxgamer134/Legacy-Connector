package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * In single player one player is two objects with the same entity id, equal by {@code Entity.equals}: a size a mod writes on both sides and takes back
 * on both must end on both. Replays what Fisk's Superheroes does when a giant's suit goes on and off (setSize, then eyeHeight, on each side).
 */
class LegacyEntitySizesSidesTest {
    private static final float GIANT = 2.125F;

    /** A player-sized entity made without its constructor (no level): it answers refreshDimensions as the game does. */
    private static final class Body extends Entity {
        int refreshed;

        private Body(EntityType<?> type, Level level) {
            super(type, level);
        }

        @Override
        public EntityType<?> getType() {
            return EntityType.PLAYER;
        }

        /** The game asks the field, which this object made without its constructor does not have. */
        @Override
        public EntityDimensions getDimensions(Pose pose) {
            return getType().getDimensions();
        }

        @Override
        public void refreshDimensions() {
            refreshed++;
            var event = new EntityEvent.Size(this, Pose.STANDING, EntityType.PLAYER.getDimensions(), EntityType.PLAYER.getDimensions());
            LegacyEntitySizes.onEntitySize(event);
            dimensions(event.getNewSize());
        }

        void dimensions(EntityDimensions size) {
            try {
                Field dimensions = Entity.class.getDeclaredField("dimensions"), eye = Entity.class.getDeclaredField("eyeHeight");
                dimensions.setAccessible(true);
                eye.setAccessible(true);
                dimensions.set(this, size);
                eye.setFloat(this, size.eyeHeight());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {}

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {}

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {}
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Body body(int id) throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Body body = (Body) ((sun.misc.Unsafe) field.get(null)).allocateInstance(Body.class);
        body.setId(id);
        body.dimensions(EntityType.PLAYER.getDimensions());
        return body;
    }

    /** The mod's PlayerSize.apply: the size, then the eye 1.62 above the feet times the scale. */
    private static void scale(Body body, float scale) {
        LegacyEntitySizes.setSize(body, 0.6F * scale, 1.8F * scale, true);
        LegacyEntitySizes.setEyeHeight(body, 1.62F + (scale - 1.0F) * 1.62F, true);
    }

    private static void assertScale(Body body, float scale, String when) {
        assertEquals(0.6F * scale, body.getBbWidth(), 1e-3, when + ": width");
        assertEquals(1.8F * scale, body.getBbHeight(), 1e-3, when + ": height");
        assertEquals(1.62F * scale, body.getEyeHeight(), 1e-3, when + ": eye");
    }

    /** Ice and Fire's stone statue answers its size from a field its constructor sets after the game's, which asks for the size too. */
    private static final class Unready extends net.minecraft.world.entity.decoration.ArmorStand {
        private Unready(EntityType<? extends net.minecraft.world.entity.decoration.ArmorStand> type, Level level) {
            super(type, level);
        }

        @Override
        public EntityDimensions getDefaultDimensions(Pose pose) {
            return null;
        }
    }

    @Test
    void anEntityUnderConstructionIsNotAskedForItsSize() throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var statue = (Unready) ((sun.misc.Unsafe) field.get(null)).allocateInstance(Unready.class);
        statue.setId(7102);
        EntityDimensions given = EntityType.ARMOR_STAND.getDimensions();
        var event = new EntityEvent.Size(statue, Pose.STANDING, given, given);
        LegacyEntitySizes.onEntitySize(event);
        assertEquals(given, event.getNewSize());
    }

    @Test
    void bothSidesGrowAndShrinkWhicheverIsFirst() throws Exception {
        for (boolean clientFirst : new boolean[] {true, false}) {
            Body server = body(7101), client = body(7101);
            assertEquals(server, client, "the same player for Entity.equals");
            for (int suit = 0; suit < 2; suit++) { // giant suit, normal suit, and again
                scale(clientFirst ? client : server, GIANT);
                scale(clientFirst ? server : client, GIANT);
                assertScale(server, GIANT, "server grown");
                assertScale(client, GIANT, "client grown");
                scale(clientFirst ? client : server, 1.0F);
                scale(clientFirst ? server : client, 1.0F);
                assertScale(server, 1.0F, "server back");
                assertScale(client, 1.0F, "client back");
                assertTrue(Float.isNaN(LegacyEntitySizes.storedEyeHeight(server)) && Float.isNaN(LegacyEntitySizes.storedHeight(client)), "no override left");
            }
        }
    }

    @Test
    void oneSideAloneDoesNotChangeTheOther() throws Exception {
        Body server = body(7102), client = body(7102);
        scale(client, GIANT);
        server.refreshDimensions(); // a pose change on the server
        assertScale(server, 1.0F, "server");
        assertScale(client, GIANT, "client");
    }

    @Test
    void aNewObjectWithTheOldIdStartsAtTheDefaultSize() throws Exception {
        Body before = body(7103);
        scale(before, GIANT);
        Body after = body(7103); // respawned or logged in again: the game keeps or reuses the id
        after.refreshDimensions();
        assertScale(after, 1.0F, "new object");
        scale(after, GIANT);
        scale(after, 1.0F);
        assertScale(after, 1.0F, "new object, suit on and off");
        assertScale(before, GIANT, "old object");
    }

    @Test
    void writingTheDefaultOnAnUnchangedEntityRefreshesNothing() throws Exception {
        Body body = body(7104);
        scale(body, 1.0F);
        assertEquals(0, body.refreshed);
    }
}
