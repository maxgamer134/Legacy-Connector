package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.UnreadHosted;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyEntityHost;

/** A saved entity whose mod's class cannot be constructed: its host leaves the world with its first tick, so the saved data is kept by a marker. */
class UnmadeHosts1122Test {
    /** Neither of these mods is translated in place. */
    private static final Predicate<String> NOT_IN_PLACE = ns -> false;
    private static BlocksLevel level;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    private static CompoundTag saved(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putInt("Fuel", 7);
        ListTag riders = new ListTag();
        riders.add(new CompoundTag());
        tag.put("Passengers", riders);
        return tag;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void isKept(Entity host) {
        // no class is known for this type, as for one that cannot be constructed
        Entity stands = UnreadHosted.entity(Optional.of(host), saved("minecraft:marker"), level, NOT_IN_PLACE).orElseThrow();
        assertNotSame(host, stands);
        assertSame(EntityType.MARKER, stands.getType());
        CompoundTag kept = stands.getPersistentData().getCompound(UnreadHosted.ENTITY_KEY);
        assertEquals(7, kept.getInt("Fuel"));
        assertFalse(kept.contains("Passengers"), "the riders are entities of their own");

        // at the next load it is that entity again, when it can be made
        Entity again = UnreadHosted.entity(Optional.of(stands), new CompoundTag(), level, NOT_IN_PLACE).orElseThrow();
        assertNotSame(stands, again);
        assertFalse(again.getPersistentData().contains(UnreadHosted.ENTITY_KEY));
        // and stays kept while it cannot
        kept.putString("id", "gone:cart");
        assertSame(stands, UnreadHosted.entity(Optional.of(stands), new CompoundTag(), level, NOT_IN_PLACE).orElseThrow());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theDataOfAnEntityOf1122IsKept() {
        isKept(new EntityHost1122((EntityType) EntityType.MARKER, level, null));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theDataOfAnEntityOf1710IsKept() {
        isKept(new LegacyEntityHost((EntityType) EntityType.MARKER, level, null));
    }

    public static class Cart extends legacyconnector.v1_12_2.net.minecraft.entity.Entity {
        public Cart(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(world);
        }

        @Override
        public void entityInit() {
        }

        @Override
        public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        }

        @Override
        public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        }
    }

    @Test
    void anEntityThatWasMadeIsLeftAlone() throws Exception {
        Entity host = HostedMob1122.thing(Cart.class, level).mcc$entity;
        assertSame(host, UnreadHosted.entity(Optional.of(host), saved("minecraft:marker"), level, NOT_IN_PLACE).orElseThrow());
    }

    @Test
    void mixinsThatHaveNothingLeftToSaveLeaveNothingBehind() throws Exception {
        boolean[] on = {true};
        var view = HostedMob1122.thing(Cart.class, level);
        var writing = new Cart(view.world) {
            @Override
            public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
                if (on[0]) tag.setInteger("charge", 5);
            }
        };
        Entity modern = EntityType.MARKER.create(level);
        CompoundTag data = modern.getPersistentData();
        // what is saved and was never read by this view is not its to remove
        CompoundTag earlier = new CompoundTag();
        earlier.putInt("charge", 3);
        data.put("LegacyConnector1122View", earlier);
        on[0] = false;
        MixedViews1122.save(modern, writing);
        assertEquals(3, data.getCompound("LegacyConnector1122View").getInt("charge"));
        on[0] = true;
        MixedViews1122.save(modern, writing);
        assertEquals(5, data.getCompound("LegacyConnector1122View").getInt("charge"));
        on[0] = false;
        MixedViews1122.save(modern, writing);
        assertFalse(data.contains("LegacyConnector1122View"), "it would come back with the next load");
    }
}
