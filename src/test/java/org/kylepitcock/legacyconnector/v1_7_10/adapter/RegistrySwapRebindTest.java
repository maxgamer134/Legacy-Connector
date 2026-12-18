package org.kylepitcock.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.BiMap;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.util.RegistryNamespaced;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * 1.7.10 add-ons replace another mod's block by writing their own block object into the registry's raw tables. The modern block made for
 * the original then runs the replacement: every core of it (base, flattened members, deepslate twin) is rebound, the class flags are read
 * again from the replacement's class, and the item block points at the replacement. Modern registrations stay as they were.
 */
class RegistrySwapRebindTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    /** The other mod's block: overrides nothing the hooks look for. */
    static class Node extends Block {
        Node() {
            super(Material.rock);
            setHardness(1.0F);
        }

        @Override
        public int getRenderType() {
            return 0;
        }
    }

    /** The add-on's extension: overrides harvest, ray trace, bounds, ticking and activation, and has other bounds and hardness. */
    static class ExtendedNode extends Node {
        int ticks;
        int activations;

        ExtendedNode() {
            setHardness(5.0F);
            setBlockBounds(0.25F, 0.0F, 0.25F, 0.75F, 0.5F, 0.75F);
        }

        @Override
        public int getRenderType() {
            return -1;
        }

        @Override
        public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
        }

        @Override
        public MovingObjectPosition collisionRayTrace(World world, int x, int y, int z, Vec3 from, Vec3 to) {
            return null;
        }

        @Override
        public void updateTick(World world, int x, int y, int z, java.util.Random random) {
            ticks++;
        }

        @Override
        public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hx, float hy, float hz) {
            activations++;
            return true;
        }
    }

    /** A replacement of an unrelated class (not a subclass of the original). */
    static class Stranger extends Block {
        Stranger() {
            super(Material.glass);
        }

        @Override
        public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
            setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 0.25F, 1.0F);
        }
    }

    private record Hosted(Block original, LegacyBlockAdapter base, LegacyBlockAdapter member, LegacyBlockAdapter twin, ItemBlock item,
                          RegistryNamespaced registry, List<Object> byId) {}

    /** A hosted mod block with a flattened member, a deepslate twin and an item block, in a registry of its own (name mod:node, id 1). */
    private static Hosted hosted() {
        Block original = new Node();
        LegacyBlockAdapter base = LegacyBlockAdapter.create(original);
        LegacyBlockAdapter member = base.mcc$core().createMember(new int[] {3}, 3);
        base.linkMembers(List.of(member), memberOwners(member));
        LegacyBlockAdapter twin = LegacyBlockAdapter.create(original);
        base.linkDeepVariant(twin);
        original.mcc$modern = base.block();
        ItemBlock item = new ItemBlock(original);
        ItemBridge.aliasBlockItem(original, item);
        Map<String, Object> byName = new HashMap<>();
        byName.put("mod:node", original);
        List<Object> byId = new ArrayList<>(List.of(new Object(), original));
        Map<Object, String> names = new IdentityHashMap<>();
        byName.forEach((n, o) -> names.put(o, n));
        RegistryNamespaced registry = new RegistryNamespaced(byName::get, names::get, id -> id >= 0 && id < byId.size() ? byId.get(id) : null,
                byId::indexOf, byId::iterator);
        return new Hosted(original, base, member, twin, item, registry, byId);
    }

    private static LegacyBlockAdapter[] memberOwners(LegacyBlockAdapter member) {
        LegacyBlockAdapter[] owners = new LegacyBlockAdapter[16];
        owners[3] = member;
        return owners;
    }

    private static void assertRunsEverywhere(Hosted h, Block replacement) {
        assertSame(replacement, h.base().legacy(), "base");
        assertSame(replacement, h.member().legacy(), "flattened member");
        assertSame(replacement, h.twin().legacy(), "deepslate twin");
        assertSame(h.base().block(), replacement.mcc$modern, "the replacement answers the original's modern block");
        assertSame(replacement, h.item().mcc$block(), "the item block points at the replacement");
        assertSame(h.item(), ItemBridge.fromBlock(replacement));
        assertTrue(LegacyBlockCore.hostsOf(h.original()).isEmpty());
        assertEquals(3, LegacyBlockCore.hostsOf(replacement).size());
    }

    private static void swapVia(BiConsumer<Hosted, Block> path) {
        Hosted h = hosted();
        ExtendedNode replacement = new ExtendedNode();
        path.accept(h, replacement);
        assertRunsEverywhere(h, replacement);
    }

    @Test
    void swapThroughTheObjectToIdTable() {
        swapVia((h, r) -> h.registry().mcc$ids().field_148749_a.put(r, 1));
    }

    @Test
    void swapThroughTheIdToObjectList() {
        swapVia((h, r) -> h.registry().mcc$ids().field_148748_b.set(1, r));
    }

    @Test
    void swapThroughTheInverseBiMap() {
        swapVia((h, r) -> ((BiMap<Object, Object>) h.registry().field_148758_b).forcePut(r, "mod:node"));
    }

    @Test
    void swapThroughPutObjectOverAnExistingName() {
        swapVia((h, r) -> h.registry().putObject("mod:node", r));
    }

    @Test
    void swapThroughAddObjectOverAnExistingName() {
        swapVia((h, r) -> h.registry().addObject(1, "mod:node", r));
    }

    @Test
    void flagsAreReadAgainFromTheReplacementsClass() {
        Hosted h = hosted();
        LegacyBlockCore.Binding before = h.base().mcc$core().binding();
        assertFalse(before.customHarvest);
        assertFalse(before.ownRaycast);
        ExtendedNode replacement = new ExtendedNode();
        assertTrue(BlockBridge.adoptModBlock(replacement, h.original()));
        for (LegacyBlockAdapter a : List.of(h.base(), h.member(), h.twin())) {
            LegacyBlockCore.Binding after = a.mcc$core().binding();
            assertNotSame(before, after);
            assertSame(replacement, after.legacy);
            assertTrue(after.customHarvest, "harvestBlock override");
            assertTrue(after.ownRaycast, "collisionRayTrace override");
        }
    }

    @Test
    void theReplacementsOverridesRun() {
        Hosted h = hosted();
        var shapeBefore = h.base().block().defaultBlockState().getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        assertEquals(1.0, shapeBefore.max(net.minecraft.core.Direction.Axis.Y), 1e-6);
        assertEquals(RenderShape.MODEL, h.base().block().defaultBlockState().getRenderShape());
        ExtendedNode replacement = new ExtendedNode();
        assertTrue(BlockBridge.adoptModBlock(replacement, h.original()));
        // bounds: the old object's cached shape is gone, the replacement's bounds answer
        var shape = h.base().block().defaultBlockState().getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        assertEquals(0.5, shape.max(net.minecraft.core.Direction.Axis.Y), 1e-6);
        assertEquals(0.25, shape.min(net.minecraft.core.Direction.Axis.X), 1e-6);
        // render type
        assertEquals(RenderShape.INVISIBLE, h.base().block().defaultBlockState().getRenderShape());
        // properties the replacement's constructor set
        assertEquals(5.0F, h.base().block().defaultBlockState().destroySpeed, 1e-6);
        // tick and activation reach the object the core holds
        ((Block) h.member().legacy()).updateTick(null, 0, 0, 0, null);
        ((Block) h.twin().legacy()).onBlockActivated(null, 0, 0, 0, null, 0, 0, 0, 0);
        assertEquals(1, replacement.ticks);
        assertEquals(1, replacement.activations);
    }

    @Test
    void aReplacementOfAnotherClassIsReadAgainFromScratch() {
        Hosted h = hosted();
        Stranger replacement = new Stranger();
        assertTrue(BlockBridge.adoptModBlock(replacement, h.original()));
        assertRunsEverywhere(h, replacement);
        LegacyBlockCore.Binding after = h.base().mcc$core().binding();
        assertTrue(after.dynamicBounds, "setBlockBoundsBasedOnState of the new class");
        assertFalse(after.customHarvest);
        LevelReader level = (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[] {LevelReader.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getBlockState")) return h.base().block().defaultBlockState();
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == int.class) return 0;
                    return null;
                });
        var shape = h.base().block().defaultBlockState().getShape(level, BlockPos.ZERO, CollisionContext.empty());
        assertEquals(0.25, shape.max(net.minecraft.core.Direction.Axis.Y), 1e-6);
    }

    @Test
    void aSecondSwapOfTheSameSlotFollows() {
        Hosted h = hosted();
        ExtendedNode first = new ExtendedNode();
        ExtendedNode second = new ExtendedNode();
        assertTrue(BlockBridge.adoptModBlock(first, h.original()));
        assertTrue(BlockBridge.adoptModBlock(second, first));
        assertSame(second, h.base().legacy());
        assertSame(second, h.twin().legacy());
        assertSame(second, h.item().mcc$block());
    }
}
