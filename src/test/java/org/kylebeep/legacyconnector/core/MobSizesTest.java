package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's own mobs keep their size when an old mod sees them, and a size an old mod does write is measured against the one they have. */
class MobSizesTest {
    private static Level level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private interface Viewed extends org.kylebeep.legacyconnector.core.perf.LegacySlot {
        Map<Object, Object> VIEWS = new IdentityHashMap<>();

        @Override
        default Object legacyconnector$slot1710() {
            return VIEWS.get(this);
        }

        @Override
        default void legacyconnector$setSlot1710(Object value) {
            VIEWS.put(this, value);
        }
    }

    private static final class ASlime extends Slime implements Viewed {
        ASlime(int size) {
            super(EntityType.SLIME, MobSizesTest.level);
            setSize(size, true);
        }
    }

    private static final class ACube extends MagmaCube implements Viewed {
        ACube(int size) {
            super(EntityType.MAGMA_CUBE, MobSizesTest.level);
            setSize(size, true);
        }
    }

    private static final class ACow extends Cow implements Viewed {
        ACow(boolean baby) {
            super(EntityType.COW, MobSizesTest.level);
            if (baby) setBaby(true);
        }
    }

    private static final class AZombie extends Zombie implements Viewed {
        AZombie(boolean baby) {
            super(EntityType.ZOMBIE, MobSizesTest.level);
            if (baby) setBaby(true);
        }
    }

    private static final class ASquid extends Squid implements Viewed {
        ASquid() {
            super(EntityType.SQUID, MobSizesTest.level);
        }
    }

    private static final class AnItem extends net.minecraft.world.entity.item.ItemEntity implements Viewed {
        AnItem() {
            super(EntityType.ITEM, MobSizesTest.level);
        }
    }

    private static List<Entity> mobs() {
        List<Entity> out = new ArrayList<>();
        for (int size : new int[] {1, 2, 4}) {
            out.add(new ASlime(size));
            out.add(new ACube(size));
        }
        for (boolean baby : new boolean[] {false, true}) {
            out.add(new ACow(baby));
            out.add(new AZombie(baby));
        }
        out.add(new ASquid());
        return out;
    }

    private static void unchanged(Entity mob, String by) {
        assertTrue(Float.isNaN(LegacyEntitySizes.storedWidth(mob)) && Float.isNaN(LegacyEntitySizes.storedHeight(mob)),
                mob.getType() + " " + mob.getDimensions(Pose.STANDING) + " was given the size " + LegacyEntitySizes.storedWidth(mob) + " by " + by);
    }

    @Test
    void lookingAtAMobLeavesItsSize() {
        for (Entity mob : mobs()) {
            var view = org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(mob);
            assertEquals(mob, view.mcc$entity);
            unchanged(mob, "its 1.12.2 view " + view.getClass().getSimpleName());
        }
        for (Entity mob : mobs()) {
            var view = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(mob);
            assertEquals(mob, view.mcc$entity);
            unchanged(mob, "its 1.7.10 view " + view.getClass().getSimpleName());
        }
    }

    /** 1.7.10's setSize (bytecode) picks the tracker's rounding from width % 2: below .375, .75, 1, 1.375, 1.75, or above. */
    @Test
    void aGameEntitySeenHasTheRoundingOfItsWidth() {
        assertEquals("SIZE_3", rounding(new ACow(false)));
        assertEquals("SIZE_2", rounding(new ACow(true)));
        assertEquals("SIZE_1", rounding(new ASlime(4)));
        assertEquals("SIZE_1", rounding(new AnItem()));
        assertEquals("SIZE_2", rounding(new AZombie(false)));
    }

    private static String rounding(Entity mob) {
        return legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$myEntitySize(org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(mob)).name();
    }

    /** A slime 1.7.10's setSlimeSize makes bigger: 0.52 a size, so 2.08 and then 0.52 wide here. */
    @Test
    void theRoundingFollowsASizeThatChanges() {
        var slime = new ASlime(4);
        var view = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(slime);
        assertEquals("SIZE_1", legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$myEntitySize(view).name());
        slime.setSize(1, true);
        assertEquals(0.52F, slime.getBbWidth(), 1.0E-4F);
        assertEquals("SIZE_2", legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$myEntitySize(view).name());
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$myEntitySize(view, legacyconnector.v1_7_10.net.minecraft.entity.Entity.EnumEntitySize.SIZE_6);
        assertEquals("SIZE_6", legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$myEntitySize(view).name(), "what a mod writes stays while the size does");
    }

    private static EntityDimensions sized(Entity mob) {
        EntityDimensions own = mob.getDimensions(Pose.STANDING);
        var event = new EntityEvent.Size(mob, Pose.STANDING, own, own);
        LegacyEntitySizes.onEntitySize(event);
        return event.getNewSize();
    }

    @Test
    void aWrittenHeightLeavesTheWidth() {
        for (boolean absolute : new boolean[] {false, true}) {
            var slime = new ASlime(4);
            EntityDimensions own = slime.getDimensions(Pose.STANDING);
            assertEquals(2.08F, own.width(), 1.0E-4F);
            LegacyEntitySizes.setHeight(slime, 1.0F, absolute);
            assertEquals(own.width(), sized(slime).width(), 1.0E-4F);
            assertEquals(1.0F, sized(slime).height(), 1.0E-4F);
            LegacyEntitySizes.setHeight(slime, own.height(), absolute);
            unchanged(slime, "its own height written back");
        }
    }

    @Test
    void aWrittenSizeGrowsWithTheMob() {
        var slime = new ASlime(1);
        LegacyEntitySizes.setSize(slime, 0.26F, 0.26F);
        slime.setSize(4, true);
        assertEquals(1.04F, sized(slime).width(), 1.0E-4F);
        assertEquals(1.04F, sized(slime).height(), 1.0E-4F);
        LegacyEntitySizes.setWidth(slime, 2.08F);
        assertEquals(2.08F, sized(slime).width(), 1.0E-4F);
        assertEquals(1.04F, sized(slime).height(), 1.0E-4F);
    }
}
