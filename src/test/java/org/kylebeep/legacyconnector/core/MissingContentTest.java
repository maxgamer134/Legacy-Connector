package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Renamed blocks and items of legacy mods in a world saved before the rename. */
class MissingContentTest {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A version whose mod had "lcTest:Tool" with two subtypes and now names it as a stick (subtype 0) and a bone (subtype 1). */
    private static final class TestLane implements MissingContent.Lane {
        final List<String> asked = new ArrayList<>();

        @Override
        public void collect(MissingContent.Names out) {
            out.add(MissingContent.Kind.ITEM, id("lctest:tool"), "lcTest:Tool", 0);
            out.add(MissingContent.Kind.ITEM, id("lctest:tool_1"), "lcTest:Tool", 1);
            out.add(MissingContent.Kind.ITEM, id("lctest:lost"), "lctest:lost", 0);
            out.add(MissingContent.Kind.ITEM, id("lctest:old_subtype_7"), "lctest:kept", 7);
            out.add(MissingContent.Kind.ITEM, id("minecraft:stick"), "lctest:kept", 0);
            out.add(MissingContent.Kind.ENTITY, id("lctest:golem"), "lctest:golem", 0);
        }

        @Override
        public void ask(List<MissingContent.Missing> missing) {
            for (MissingContent.Missing m : missing) {
                asked.add(m.name);
                if (m.name.equals("lcTest:Tool")) m.target = "new tool";
                if (m.kind == MissingContent.Kind.ENTITY) m.target = "new golem";
            }
        }

        @Override
        public Identifier idOf(MissingContent.Kind kind, Object target, int meta) {
            if (kind == MissingContent.Kind.ENTITY) return id("minecraft:iron_golem");
            assertSame("new tool", target);
            return id(meta == 0 ? "minecraft:stick" : "minecraft:bone");
        }
    }

    private static Identifier id(String s) {
        return Identifier.parse(s);
    }

    @Test
    void renamedItemsKeepTheirSubtypes() {
        TestLane lane = new TestLane();
        MissingContent.resetNames();
        CompoundTag saved = MissingContent.write(Map.of("1.7.10", lane));
        MissingContent.read(saved, Map.of("1.7.10", lane));
        assertEquals(List.of("lcTest:Tool", "lctest:lost", "lctest:golem"), lane.asked, "one question per legacy name, none for an item the mod still has");
        assertSame(Items.STICK, BuiltInRegistries.ITEM.getValue(id("lctest:tool")));
        assertSame(Items.BONE, BuiltInRegistries.ITEM.getValue(id("lctest:tool_1")));
        assertSame(EntityType.IRON_GOLEM, EntityType.byString("lctest:golem").orElseThrow(), "saved entities are read by this");

        CompoundTag again = MissingContent.write(Map.of("1.7.10", lane));
        MissingContent.onServerStopped();
        assertSame(Items.AIR, BuiltInRegistries.ITEM.getValue(id("lctest:tool")), "the next world starts without them");
        again.getCompoundOrEmpty("names").getCompoundOrEmpty("1.7.10").put("item", new ListTag());
        MissingContent.read(again, Map.of("1.7.10", lane));
        assertSame(Items.BONE, BuiltInRegistries.ITEM.getValue(id("lctest:tool_1")), "the world keeps its aliases");
        MissingContent.onServerStopped();
        MissingContent.resetNames();
        assertFalse(BuiltInRegistries.ITEM.containsKey(id("lctest:tool_1")));
    }
}
