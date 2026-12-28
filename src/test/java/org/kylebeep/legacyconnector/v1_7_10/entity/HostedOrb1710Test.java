package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import testmod1710.Orb1710;
import testmod1710.Shorn1710;

/** A mod's experience orb takes damage and keeps its health, and shears hand their Fortune level to a mod's sheep. */
class HostedOrb1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private static final class OrbHost extends LegacyEntityHost implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        @SuppressWarnings({"unchecked", "rawtypes"})
        OrbHost(Level level) {
            super((EntityType) EntityType.EXPERIENCE_ORB, level, null);
        }

        @Override
        public void mcc$setSize(float width, float height) {}

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static final class MobHost extends LegacyMobHost implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        @SuppressWarnings({"unchecked", "rawtypes"})
        MobHost(Level level) {
            super((EntityType) EntityType.ZOMBIE, level, null);
        }

        @Override
        public void mcc$setSize(float width, float height) {}

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static <T extends Entity> T hosted(Class<T> type, Class<?> hostClass, net.minecraft.world.entity.Entity host) throws ReflectiveOperationException {
        var legacy = LegacyHosts.construct(type, (LegacyHost) host, host.level());
        assertNotNull(legacy, "constructed");
        Allocated.set(host, hostClass, "legacy", legacy);
        EntityBridge.bind(legacy, host);
        assertTrue(legacy.mcc$hosted());
        return type.cast(legacy);
    }

    private static Orb1710 orb() throws ReflectiveOperationException {
        return hosted(Orb1710.class, LegacyEntityHost.class, new OrbHost(BlocksLevel.of(Map.of())));
    }

    @Test
    void anOrbTakesFivePointsOfDamage() throws ReflectiveOperationException {
        var orb = orb();
        assertFalse(orb.attackEntityFrom(DamageSource.inFire, 4.0F));
        assertEquals(0, orb.removed);
        assertFalse(orb.attackEntityFrom(DamageSource.inFire, 1.0F));
        assertEquals(1, orb.removed);
    }

    @Test
    void anOrbKeepsItsHealth() throws ReflectiveOperationException {
        var orb = orb();
        orb.attackEntityFrom(DamageSource.inFire, 3.0F);
        var tag = new CompoundTag();
        orb.mcc$writeEntityToNBT(new NBTTagCompound(tag));
        assertEquals(2, tag.getShortOr("Health", (short) 0));
        var back = orb();
        back.mcc$readEntityFromNBT(new NBTTagCompound(tag));
        back.attackEntityFrom(DamageSource.inFire, 1.0F);
        assertEquals(0, back.removed);
        back.attackEntityFrom(DamageSource.inFire, 1.0F);
        assertEquals(1, back.removed);
    }

    @Test
    void shearsTellTheirFortune() throws ReflectiveOperationException {
        new EnchantmentWorld("minecraft:fortune", "minecraft:unbreaking").join();
        var sheep = hosted(Shorn1710.class, LegacyMobHost.class, new MobHost(BlocksLevel.of(Map.of())));
        var shears = new ItemStack(Items.shears);
        assertTrue(shears.getItem().itemInteractionForEntity(shears, null, sheep));
        assertEquals(0, sheep.fortune);
        shears.addEnchantment(Enchantment.fortune, 3);
        assertTrue(shears.getItem().itemInteractionForEntity(shears, null, sheep));
        assertEquals(3, sheep.fortune);
        assertEquals(2, shears.getItemDamage());
    }
}
