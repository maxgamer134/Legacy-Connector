package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AbstractAttributeMap;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeMap;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttributeInstance;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.RangedAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What is made for a mob nobody keeps: mods build many only to ask whether one could spawn. */
class BuiltMobs1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
    }

    public static class Plain extends EntityMob {
        public Plain(World world) {
            super(world);
        }
    }

    /** A mod's own map: it hears of every attribute the game's classes register. */
    public static class Listening extends AttributeMap {
        final java.util.List<String> heard = new java.util.ArrayList<>();

        @Override
        public IAttributeInstance registerAttribute(IAttribute attribute) {
            heard.add(attribute.getName());
            return super.registerAttribute(attribute);
        }
    }

    public static class WithItsOwnMap extends EntityMob {
        Listening map;

        public WithItsOwnMap(World world) {
            super(world);
        }

        @Override
        public AbstractAttributeMap getAttributeMap() {
            if (map == null) {
                map = new Listening();
                map.mcc$bind(() -> (net.minecraft.world.entity.LivingEntity) mcc$entity);
            }
            return map;
        }
    }

    private static Object field(Class<?> in, String name, Object of) throws ReflectiveOperationException {
        var f = in.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    @Test
    void aHostedMobDrawsNoIdOfItsOwn() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Plain.class);
        assertNull(field(Entity.class, "mcc$local_entityUniqueID", mob), "the modern mob has the id");
        assertEquals(mob.mcc$entity.getUUID(), mob.getUniqueID());
        assertNull(field(Entity.class, "mcc$local_entityUniqueID", mob));
    }

    @Test
    void oneWithoutAWorldKeepsTheFirstIdItIsAskedFor() {
        var mob = new Plain(null);
        var id = mob.getUniqueID();
        assertNotNull(id);
        assertEquals(id, mob.getUniqueID());
        assertNotEquals(id, new Plain(null).getUniqueID());
        var given = new java.util.UUID(1L, 2L);
        var other = new Plain(null);
        other.setUniqueId(given);
        assertEquals(given, other.getUniqueID());
    }

    @Test
    void of1710Too() throws ReflectiveOperationException {
        var item = new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        assertNull(field(legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, "mcc$uuid", item));
        var id = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$entityUniqueID(item);
        assertNotNull(id);
        assertEquals(id, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$entityUniqueID(item));
    }

    /** A legacy mob runs its tasks itself; only the list of a modern mob's view has goals to remember. */
    @Test
    void theTaskListOfA1710MobHasNoGoals() throws ReflectiveOperationException {
        var type = legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITasks.class;
        var own = new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITasks();
        var task = new Waits();
        own.addTask(1, task);
        own.removeTask(task);
        assertTrue(own.taskEntries.isEmpty());
        assertNull(field(type, "mcc$goals", own));

        var selector = new net.minecraft.world.entity.ai.goal.GoalSelector(() -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        var viewed = new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITasks();
        viewed.mcc$host(null, selector, false);
        viewed.removeTask(task);
        viewed.addTask(1, task);
        assertEquals(1, selector.getAvailableGoals().size());
        viewed.removeTask(task);
        assertTrue(selector.getAvailableGoals().isEmpty());
    }

    public static class Waits extends legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIBase {
        @Override
        public boolean shouldExecute() {
            return false;
        }
    }

    /** Every instance, a view as well, reads the default when it is made. */
    private static final class Counted extends RangedAttribute {
        int made;

        Counted() {
            super(null, "generic.maxHealth", 20.0D, 0.0D, 1024.0D);
        }

        @Override
        public double getDefaultValue() {
            made++;
            return super.getDefaultValue();
        }

        @Override
        public Holder<Attribute> mcc$modern() {
            return Attributes.MAX_HEALTH;
        }
    }

    @Test
    void registeringAGameAttributeMakesNoViewNobodyReads() throws ReflectiveOperationException {
        var host = HostedMob1122.host(HostedMob1122.of(Plain.class));
        var map = new AttributeMap();
        map.mcc$bind(() -> host);
        var attribute = new Counted();
        map.mcc$register(attribute);
        assertEquals(1, attribute.made, "the map's own instance alone");
        map.mcc$register(attribute);
        assertEquals(1, attribute.made, "registered twice");
        assertInstanceOf(AttributeView1122.class, map.getAttributeInstance(attribute), "asked for, it is the modern one's view as ever");
        assertInstanceOf(AttributeView1122.class, map.registerAttribute(attribute), "a mod's own call gets its answer");
        assertEquals(1, map.getAllAttributes().stream().filter(i -> i.getAttribute() == attribute).count());
    }

    @Test
    void theModernMobHasItsAttributesAsBefore() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Plain.class);
        var made = (java.util.Map<?, ?>) field(net.minecraft.world.entity.ai.attributes.AttributeMap.class, "attributes", HostedMob1122.host(mob).getAttributes());
        for (IAttribute a : java.util.List.of(SharedMonsterAttributes.MAX_HEALTH, SharedMonsterAttributes.KNOCKBACK_RESISTANCE, SharedMonsterAttributes.MOVEMENT_SPEED,
                SharedMonsterAttributes.ARMOR, SharedMonsterAttributes.ARMOR_TOUGHNESS, SharedMonsterAttributes.FOLLOW_RANGE, SharedMonsterAttributes.ATTACK_DAMAGE)) {
            if (HostedMob1122.host(mob).getAttributes().hasAttribute(a.mcc$modern())) assertTrue(made.containsKey(a.mcc$modern()), a.getName());
            assertNotNull(mob.getEntityAttribute(a), a.getName());
        }
    }

    @Test
    void aModsOwnMapHearsOfEachOfThem() throws ReflectiveOperationException {
        assertEquals(java.util.List.of("generic.maxHealth", "generic.knockbackResistance", "generic.movementSpeed", "generic.armor", "generic.armorToughness",
                "generic.followRange", "generic.attackDamage"), HostedMob1122.of(WithItsOwnMap.class).map.heard);
    }
}
