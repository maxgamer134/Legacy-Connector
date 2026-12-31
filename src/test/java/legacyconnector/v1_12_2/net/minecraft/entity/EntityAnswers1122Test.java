package legacyconnector.v1_12_2.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.IFixableData;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Portal;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Answers of 1.12.2's Entity, EntityLivingBase and EntityLiving. */
class EntityAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static final class Thing extends Entity {
        Thing() {
            super((World) null);
        }
    }

    /** A modern entity that records what it rides. */
    private static final class Rider extends PrimedTnt implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private net.minecraft.world.entity.Entity vehicle;
        private Object view;

        Rider(Level level) {
            super(EntityType.TNT, level);
        }

        @Override
        public boolean startRiding(net.minecraft.world.entity.Entity on, boolean force) {
            vehicle = on;
            return true;
        }

        @Override
        public void stopRiding() {
            vehicle = null;
        }

        @Override
        public net.minecraft.world.entity.Entity getVehicle() {
            return vehicle;
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static Entity over(net.minecraft.world.entity.Entity modern) throws ReflectiveOperationException {
        var thing = new Thing();
        Allocated.set(thing, Entity.class, "mcc$entity", modern);
        return thing;
    }

    private static AServerPlayer player() throws ReflectiveOperationException {
        return AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
    }

    /** 1.12.2: every explosion may destroy blocks for an entity that does not say otherwise. */
    @Test
    void anEntityLetsAnExplosionDestroy() {
        assertTrue(new Thing().canExplosionDestroyBlock(null, null, null, null, 1.0F));
    }

    /** 1.12.2 keeps the portal block entered last in the field lastPortalPos. */
    @Test
    void theLastPortalPlaceIsReadAndWritten() throws Exception {
        var alone = new Thing();
        Entity.mcc$set$lastPortalPos(alone, new BlockPos(1, 2, 3));
        assertEquals(new BlockPos(1, 2, 3), Entity.mcc$get$lastPortalPos(alone));
        var modern = new Rider(BlocksLevel.of(Map.of()).withWorldData());
        modern.portalProcess = new PortalProcessor((Portal) net.minecraft.world.level.block.Blocks.NETHER_PORTAL, new net.minecraft.core.BlockPos(4, 5, 6));
        var entity = over(modern);
        assertEquals(new BlockPos(4, 5, 6), Entity.mcc$get$lastPortalPos(entity));
        Entity.mcc$set$lastPortalPos(entity, new BlockPos(7, 8, 9));
        assertEquals(new net.minecraft.core.BlockPos(7, 8, 9), modern.portalProcess.getEntryPosition());
    }

    /** 1.12.2: no flying sound of its own, 0 distance to the next. */
    @Test
    void noSoundOfFlyingByDefault() {
        assertEquals(0.0F, new Thing().mcc$playFlySound(3.0F));
    }

    /** 1.8 to 1.12 mods read and write the vehicle field directly. */
    @Test
    void theRiddenEntityFieldMountsAndDismounts() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var rider = new Rider(level);
        var mount = new Rider(level);
        var entity = over(rider);
        assertNull(Entity.mcc$get$ridingEntity(entity));
        Entity.mcc$set$ridingEntity(entity, over(mount));
        assertSame(mount, rider.getVehicle());
        assertSame(mount, Entity.mcc$get$ridingEntity(entity).mcc$entity);
        Entity.mcc$set$ridingEntity(entity, null);
        assertNull(rider.getVehicle());
    }

    public static class Knocked extends EntityCreature {
        final List<Object> knocks = new ArrayList<>();

        public Knocked() {
            super((World) null);
        }

        @Override
        public void knockBack(Entity source, float strength, double xRatio, double zRatio) {
            knocks.add(List.of(source, strength, xRatio, zRatio));
        }
    }

    /** 1.12.2: the attacker is knocked back with strength 0.5, away from the defender. */
    @Test
    void aShieldKnocksTheAttackerBack() {
        var defender = new Knocked();
        var attacker = new Knocked();
        Entity.mcc$set$posX(defender, 10.0D);
        Entity.mcc$set$posZ(defender, 20.0D);
        Entity.mcc$set$posX(attacker, 7.0D);
        Entity.mcc$set$posZ(attacker, 24.0D);
        defender.blockUsingShield(attacker);
        assertEquals(List.of(List.of(defender, 0.5F, 3.0D, -4.0D)), attacker.knocks);
        assertTrue(defender.knocks.isEmpty());
    }

    /** 1.12.2 walks a mob's ArmorItems and HandItems with the item fixes. */
    @Test
    void theMobsItemsAreFixed() {
        var fixer = new DataFixer();
        EntityLiving.registerFixesMob(fixer, EntityZombie.class);
        fixer.registerFix(FixTypes.ITEM_INSTANCE, new IFixableData() {
            @Override
            public int getFixVersion() {
                return 1;
            }

            @Override
            public NBTTagCompound fixTagCompound(NBTTagCompound tag) {
                tag.setBoolean("fixed", true);
                return tag;
            }
        });
        var mob = new NBTTagCompound();
        mob.setString("id", EntityList.getKey(EntityZombie.class).toString());
        for (String key : List.of("ArmorItems", "HandItems", "Other")) {
            var list = new NBTTagList();
            list.appendTag(new NBTTagCompound());
            mob.setTag(key, list);
        }
        var out = fixer.process(FixTypes.ENTITY, mob, 0);
        assertTrue(out.getTagList("ArmorItems", 10).getCompoundTagAt(0).getBoolean("fixed"));
        assertTrue(out.getTagList("HandItems", 10).getCompoundTagAt(0).getBoolean("fixed"));
        assertTrue(!out.getTagList("Other", 10).getCompoundTagAt(0).getBoolean("fixed"));
    }

    /** 1.12.2's placement types, in order. */
    @Test
    void theThreePlacementTypes() {
        assertEquals("[ON_GROUND, IN_AIR, IN_WATER]", java.util.Arrays.toString(EntityLiving.SpawnPlacementType.values()));
        assertEquals(1, EntityLiving.SpawnPlacementType.IN_AIR.ordinal());
    }

    /** 1.12.2: a living entity can be hit by potions unless its class says no. */
    @Test
    void aLivingEntityCanBeHitByAPotion() throws Exception {
        assertTrue(new EntityPlayerMP(player()).canBeHitWithPotion());
    }

    /** 1.12.2's private prevBlockpos: the block the entity was last seen in. */
    @Test
    void thePreviousBlockIsReadAndWritten() throws Exception {
        var entity = new EntityPlayerMP(player());
        EntityLivingBase.mcc$set$prevBlockpos(entity, new BlockPos(3, 4, 5));
        assertEquals(new BlockPos(3, 4, 5), EntityLivingBase.mcc$get$prevBlockpos(entity));
    }

    /** 1.12.2 counts the ticks since the swing up without limit; the player's tick adds one. */
    @Test
    void theTicksSinceTheLastSwingAreNotCapped() throws Exception {
        var modern = player();
        var ticker = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("attackStrengthTicker");
        ticker.setAccessible(true);
        var entity = new EntityPlayerMP(modern);
        ticker.setInt(modern, 100);
        assertEquals(100, EntityLivingBase.mcc$get$ticksSinceLastSwing(entity));
        EntityLivingBase.mcc$set$ticksSinceLastSwing(entity, 0);
        assertEquals(0, EntityLivingBase.mcc$get$ticksSinceLastSwing(entity));
    }

    /** 1.12.2: a running swing moves one step of its six (empty hand); no swing leaves 0. */
    @Test
    void theArmSwingMovesOn() throws Exception {
        var modern = player();
        var entity = new EntityPlayerMP(modern);
        modern.swinging = true;
        modern.swingTime = 2;
        entity.updateArmSwingProgress();
        assertEquals(3, modern.swingTime);
        assertEquals(0.5F, modern.attackAnim);
        modern.swinging = false;
        entity.updateArmSwingProgress();
        assertEquals(0, modern.swingTime);
        assertEquals(0.0F, modern.attackAnim);
    }
}
