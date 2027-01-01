package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableList;
import java.lang.reflect.Proxy;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10 saved an entity by its old name; the game's own whose old class makes nothing here come back too. */
class SavedByOldName1710Test {
    private static Map<String, EntityType<?>> old() {
        return Map.of("EnderDragon", EntityType.ENDER_DRAGON);
    }

    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void theGamesOwnComeBackByTheirOldNames() throws ReflectiveOperationException {
        // making and viewing one needs the running game; which present entity a name stands for does not
        var classes = EntityList.class.getDeclaredField("stringToClassMapping");
        classes.setAccessible(true);
        var only = EntityList.class.getDeclaredMethod("mcc$onlyModern", Class.class);
        only.setAccessible(true);
        var id = EntityList.class.getDeclaredMethod("mcc$modernId", Class.class);
        id.setAccessible(true);
        for (var e : old().entrySet()) {
            var cls = ((Map<?, ?>) classes.get(null)).get(e.getKey());
            assertNotNull(cls, e.getKey());
            assertEquals(true, only.invoke(null, cls), e.getKey());
            assertEquals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getValue()).toString(), id.invoke(null, cls));
        }
    }

    private static NBTTagCompound saved(String name, double y) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("id", name);
        tag.put("Pos", numbers(net.minecraft.nbt.DoubleTag::valueOf, 10.5D, y, -3.5D));
        tag.put("Motion", numbers(net.minecraft.nbt.DoubleTag::valueOf, 0.25D, 0.0D, 0.0D));
        tag.put("Rotation", numbers(v -> net.minecraft.nbt.FloatTag.valueOf((float) v), 30.0D, 0.0D));
        return new NBTTagCompound(tag);
    }

    private static net.minecraft.nbt.ListTag numbers(java.util.function.DoubleFunction<net.minecraft.nbt.Tag> form, double... values) {
        var list = new net.minecraft.nbt.ListTag();
        for (double v : values) list.add(form.apply(v));
        return list;
    }

    private static void assertPlace(Entity back, EntityType<?> type, double y, double bottom) {
        assertNotNull(back, type.toString());
        assertEquals(type, back.mcc$entity.getType());
        assertEquals(10.5D, Entity.mcc$get$posX(back), 1.0E-6D);
        assertEquals(y, Entity.mcc$get$posY(back), 1.0E-6D);
        assertEquals(y, Entity.mcc$get$prevPosY(back), 1.0E-6D);
        assertEquals(-3.5D, Entity.mcc$get$posZ(back), 1.0E-6D);
        assertEquals(bottom, back.mcc$entity.getBoundingBox().minY, 1.0E-6D);
        assertEquals(0.25D, Entity.mcc$get$motionX(back), 1.0E-6D);
        assertEquals(30.0F, Entity.mcc$get$rotationYaw(back), 1.0E-4F);
    }

    /** Tags as 1.7.10 wrote them: lit TNT by the middle of its box and with its fuse as Fuse, a boat 0.3 above its bottom, a thrown bottle as Potion. */
    @Test
    void whatTheOldGameWroteComesBackWithItsPlace() throws ReflectiveOperationException {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var world = World.mcc$wrap(BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage());

        var lit = saved("PrimedTnt", 64.49D);
        lit.setByte("Fuse", (byte) 33);
        var tnt = EntityList.createEntityFromNBT(lit, world);
        assertPlace(tnt, EntityType.TNT, 64.49D, 64.0D);
        assertEquals(33, legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed.mcc$get$fuse((legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed) tnt));

        var boat = EntityList.createEntityFromNBT(saved("Boat", 64.3D), world);
        assertPlace(boat, EntityType.BOAT, 64.3D, 64.0D);
        assertEquals(120.0F, boat.mcc$entity.getYRot(), 1.0E-4F);

        var thrown = saved("ThrownPotion", 64.0D);
        var bottle = new NBTTagCompound();
        new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem, 1, 16421).writeToNBT(bottle);
        thrown.setTag("Potion", bottle);
        var potion = (legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion) EntityList.createEntityFromNBT(thrown, world);
        assertEquals(16421, potion.getPotionDamage());
    }

    /** What the layer wrote of them for a mod is today's save under the old name: nothing of it is moved or changed. */
    @Test
    void whatWasSavedTodayIsNotMoved() throws ReflectiveOperationException {
        var world = World.mcc$wrap(BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage());
        var tnt = new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed(world, 10.5D, 64.49D, -3.5D, null);
        legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed.mcc$set$fuse(tnt, 33);
        var boat = new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat(world, 10.5D, 64.0D, -3.5D);
        for (Entity made : new Entity[] {tnt, boat}) {
            Entity.mcc$set$motionX(made, 0.25D);
            Entity.mcc$set$rotationYaw(made, 30.0F);
            var tag = new NBTTagCompound();
            assertTrue(made.writeToNBTOptional(tag));
            var back = EntityList.createEntityFromNBT(tag, world);
            assertPlace(back, made.mcc$entity.getType(), made == tnt ? 64.49D : 64.3D, 64.0D);
            if (made == tnt) assertEquals(33, ((net.minecraft.world.entity.item.PrimedTnt) back.mcc$entity).getFuse());
        }
    }

    /** The game's pig with the slot for its view, which a mixin gives it in the game. */
    private static final class Rider extends net.minecraft.world.entity.animal.Pig implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Rider(net.minecraft.world.level.Level level) {
            super(EntityType.PIG, level);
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

    /** A mod's entity that has a word in whether it is saved. */
    public static class Raft extends Entity {
        boolean wanted;

        public Raft(World world) {
            super(world);
        }

        @Override
        public boolean writeToNBTOptional(NBTTagCompound tag) {
            return wanted && super.writeToNBTOptional(tag);
        }

        @Override
        public boolean writeMountToNBT(NBTTagCompound tag) {
            return true;
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {}
    }

    @Test
    void oneThatIsRiddenIsSavedWithItsRider() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var carrier = EntityType.COW.create(level);
        Allocated.set(carrier, net.minecraft.world.entity.Entity.class, "passengers", ImmutableList.of(new Rider(level)));
        Raft raft = Allocated.of(Raft.class);
        Allocated.set(raft, Entity.class, "mcc$entity", carrier);
        var host = (LegacyHost) Proxy.newProxyInstance(LegacyHost.class.getClassLoader(), new Class<?>[] {LegacyHost.class},
                (proxy, method, args) -> method.getName().equals("mcc$legacy") ? raft : null);
        assertFalse(LegacyHosts.legacyKeeps(host), "the mod does not want it saved");
        raft.wanted = true;
        assertTrue(LegacyHosts.legacyKeeps(host));
        assertFalse(raft.writeToNBTOptional(new NBTTagCompound()), "a mod that asks itself gets 1.7.10's answer");
    }
}
