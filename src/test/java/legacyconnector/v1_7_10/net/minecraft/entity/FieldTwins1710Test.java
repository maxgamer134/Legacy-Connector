package legacyconnector.v1_7_10.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.IconFlipped;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.culling.Frustrum;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityLookHelper;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.event.ClickEvent;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.ChatStyle;
import legacyconnector.v1_7_10.net.minecraft.util.EnumFacing;
import legacyconnector.v1_7_10.net.minecraft.world.Explosion;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The fields 1.7.10 mods read hold the values the shim knows: they stood beside them, always 0 or null. */
class FieldTwins1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    /** The field under the name in a 1.7.10 jar, which must be the only one of its value. */
    private static Object read(Object owner, Class<?> type, String name) throws ReflectiveOperationException {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static Entity view(PrimedTnt modern) {
        return new Entity(modern) {};
    }

    private static PrimedTnt tnt() throws ReflectiveOperationException {
        return new PrimedTnt(EntityType.TNT, BlocksLevel.of(Map.of()));
    }

    @Test
    void anArrowsBlock() throws ReflectiveOperationException {
        var arrow = new EntityArrow((World) null);
        assertEquals(-1, read(arrow, EntityArrow.class, "field_145791_d"));
        var tag = new NBTTagCompound();
        tag.setShort("xTile", (short) 12);
        tag.setShort("yTile", (short) 70);
        tag.setShort("zTile", (short) -5);
        arrow.readEntityFromNBT(tag);
        assertEquals(12, read(arrow, EntityArrow.class, "field_145791_d"));
        assertEquals(70, read(arrow, EntityArrow.class, "field_145792_e"));
        assertEquals(-5, read(arrow, EntityArrow.class, "field_145789_f"));
    }

    @Test
    void valuesOfOtherClasses() throws ReflectiveOperationException {
        var frustum = new Frustrum();
        frustum.setPosition(1.5D, 2.5D, -3.5D);
        assertEquals(1.5D, read(frustum, Frustrum.class, "xPosition"));
        assertEquals(2.5D, read(frustum, Frustrum.class, "yPosition"));
        assertEquals(-3.5D, read(frustum, Frustrum.class, "zPosition"));
        for (EnumFacing side : EnumFacing.values()) {
            assertEquals(side.ordinal(), read(side, EnumFacing.class, "order_a"));
            assertEquals(side.ordinal() ^ 1, read(side, EnumFacing.class, "order_b"));
            assertEquals(side.getFrontOffsetX(), read(side, EnumFacing.class, "frontOffsetX"));
        }
        var click = new ClickEvent(ClickEvent.Action.OPEN_URL, "https://example.org");
        assertSame(click, read(new ChatStyle().setChatClickEvent(click), ChatStyle.class, "chatClickEvent"));
        var explosion = new Explosion(null, null, 0, 0, 0, 4.0F);
        assertSame(explosion.func_77277_b(), read(explosion, Explosion.class, "field_77288_k"));
        assertEquals(16, read(explosion, Explosion.class, "field_77289_h"));
        assertEquals(11, ((int[]) read(null, legacyconnector.v1_7_10.net.minecraft.item.ItemArmor.class, "maxDamageArray"))[0]);
        assertNull(read(new IconFlipped(null, true, false), IconFlipped.class, "baseIcon"));
        assertEquals(0x8D40, OpenGlHelper.field_153198_e);
        assertEquals(0x8D41, OpenGlHelper.field_153199_f);
        assertEquals(0x8CE0, OpenGlHelper.field_153200_g);
        assertEquals(0x8D00, OpenGlHelper.field_153201_h);
        assertEquals(0x8CD5, OpenGlHelper.field_153202_i);
    }

    @Test
    void whereTheServerLastSaidItIs() throws ReflectiveOperationException {
        var modern = tnt();
        var view = view(modern);
        modern.syncPacketPositionCodec(1.5D, 64.0D, -0.51D);
        assertEquals(48, Entity.mcc$get$serverPosX(view));
        assertEquals(2048, Entity.mcc$get$serverPosY(view));
        assertEquals(-17, Entity.mcc$get$serverPosZ(view));
        Entity.mcc$set$serverPosX(view, 80);
        assertEquals(80, Entity.mcc$get$serverPosX(view));
        assertEquals(2048, Entity.mcc$get$serverPosY(view));
        assertEquals(2.5D, modern.getPositionCodec().getBase().x);
    }

    @Test
    void fireAndTheFirstTick() throws ReflectiveOperationException {
        var modern = tnt();
        var view = view(modern);
        assertEquals(1, Entity.mcc$get$fireResistance(view));
        Entity.mcc$set$fireResistance(view, 7);
        assertEquals(7, Entity.mcc$get$fireResistance(view));
        assertEquals(-7, modern.getRemainingFireTicks());
        assertTrue(Entity.mcc$get$firstUpdate(view));
        Entity.mcc$set$firstUpdate(view, false);
        assertFalse(Entity.mcc$get$firstUpdate(view));
        assertFalse(Entity.mcc$get$inPortal(view));
        assertEquals(0, Entity.mcc$get$portalCounter(view));
    }

    /** A mod's override that reads the field its method stands for: the accessor must not come back to it. */
    public static class Avenger extends EntityLiving {
        public Avenger() {
            super((World) null);
        }

        @Override
        public EntityLivingBase getAITarget() {
            return mcc$get$entityLivingToAttack(this);
        }

        @Override
        public void setRevengeTarget(EntityLivingBase target) {
            mcc$set$entityLivingToAttack(this, target);
        }
    }

    @Test
    void anOverrideMayReadTheField() throws ReflectiveOperationException {
        var mob = org.kylebeep.legacyconnector.Allocated.of(Avenger.class);
        assertNull(mob.getAITarget());
        mob.setRevengeTarget(null);
        EntityLiving.mcc$set$persistenceRequired(mob, true);
        assertTrue(EntityLiving.mcc$get$persistenceRequired(mob));
    }

    @Test
    void aPlayer() throws ReflectiveOperationException {
        var modern = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.SURVIVAL);
        var player = new EntityPlayerMP(modern);
        assertEquals(20, Entity.mcc$get$fireResistance(player));
        assertEquals(0, EntityPlayerMP.mcc$get$ping(player)); // nobody connected
        EntityPlayerMP.mcc$set$playerConqueredTheEnd(player, true);
        assertTrue(modern.wonGame);
        assertEquals(0.0F, EntityPlayer.mcc$get$field_71079_bU(player));
        modern.tickCount = 10;
        modern.setDeltaMovement(0.0D, -0.5D, 0.0D);
        modern.setOnGround(false);
        assertEquals(0.0F, EntityLivingBase.mcc$get$cameraPitch(player));
        modern.tickCount = 11;
        // the test's player has the health the game gives a new one
        float expected = modern.getHealth() <= 0.0F ? 0.0F : (float) (Math.atan(0.1D) * 15.0D * 0.8D);
        assertEquals(expected, EntityLivingBase.mcc$get$cameraPitch(player), 1e-5);
    }

    @Test
    void whatAMobLooksAt() throws ReflectiveOperationException {
        var cow = EntityType.COW.create(BlocksLevel.of(Map.of()).withWorldData(), net.minecraft.world.entity.EntitySpawnReason.LOAD);
        var view = new EntityLiving(cow) {};
        var look = new EntityLookHelper(view);
        assertFalse(EntityLookHelper.mcc$get$isLooking(look));
        look.setLookPosition(3.0D, 70.0D, -4.0D, 10.0F, 40.0F);
        assertTrue(EntityLookHelper.mcc$get$isLooking(look));
        assertEquals(3.0D, EntityLookHelper.mcc$get$posX(look));
        assertEquals(-4.0D, EntityLookHelper.mcc$get$posZ(look));
        assertEquals(10.0F, EntityLookHelper.mcc$get$deltaLookYaw(look));
        assertEquals(40.0F, EntityLookHelper.mcc$get$deltaLookPitch(look));
        EntityLookHelper.mcc$set$posX(look, 8.0D);
        assertEquals(8.0D, cow.getLookControl().getWantedX());
        EntityLookHelper.mcc$set$isLooking(look, false);
        assertFalse(cow.getLookControl().isLookingAtTarget());
    }
}
