package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_6_4.bridge.BlockSwaps164;
import org.kylepitcock.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylepitcock.legacyconnector.v1_7_10.adapter.LegacyBlockCore;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * Block replacements of the numeric-id versions (1.2.5 to 1.6.4) reach the registry swap: a block constructed on an id its mod cleared
 * ({@code blocksList[id] = null}, then {@code new MyBlock(id)}), and a block object stored into {@code blocksList} directly. A block constructed on a
 * taken id without clearing it is no replacement (1.6.4 threw; here it moves to a free id). Once registered, the replacement runs in the replaced
 * block's modern hosts and its item block.
 */
class NumericIdBlockSwapTest {
    private static final IdRegistry.Resolver NO_OBJECTS = new IdRegistry.Resolver() {
        public Object block(String n) { return null; }
        public Object item(String n) { return null; }
        public Object biome(String f) { return null; }
        public Object potion(String f) { return null; }
        public Object enchantment(String f) { return null; }
    };

    static class Original extends Block {
        Original() {
            super(Material.rock);
        }
    }

    /** The other mod's replacement: a subclass with its own hardness. */
    static class Replacement extends Original {
        Replacement() {
            setHardness(7.0F);
        }
    }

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

    @BeforeEach
    void freshTables() {
        Ids.useForTest(IdRegistry.vanilla(NO_OBJECTS).logTo(s -> {}), new Block[IdRegistry.Kind.BLOCK.size], new Item[IdRegistry.Kind.ITEM.size]);
    }

    @Test
    void aBlockConstructedOnAClearedIdReplacesTheBlockThatHeldIt() {
        Original original = new Original();
        Ids.claimBlock(original, 900);
        Ids.blocksList()[900] = null; // the mod clears the entry
        Replacement replacement = new Replacement();
        Ids.claimBlock(replacement, 900); // its super(id)
        assertEquals(900, Ids.blockId(replacement));
        assertSame(original, BlockSwaps164.pendingOriginal(replacement));
    }

    @Test
    void aBlockStoredIntoTheMirrorReplacesTheBlockThatHeldIt() {
        Original original = new Original();
        Ids.claimBlock(original, 901);
        Replacement replacement = new Replacement();
        Ids.blocksList()[901] = replacement; // an array store the table never sees
        assertEquals(1, Ids.reconcileBlocks());
        assertEquals(901, Ids.claimedBlockId(replacement));
        assertEquals(-1, Ids.claimedBlockId(original));
        assertSame(original, BlockSwaps164.pendingOriginal(replacement));
        assertEquals(0, Ids.reconcileBlocks()); // in step now
    }

    @Test
    void aBlockConstructedOnATakenIdIsNoReplacement() {
        Original first = new Original();
        Ids.claimBlock(first, 902);
        Replacement second = new Replacement();
        Ids.claimBlock(second, 902);
        assertFalse(Ids.claimedBlockId(second) == 902);
        assertNull(BlockSwaps164.pendingOriginal(second));
        assertSame(first, Ids.block(902));
    }

    @Test
    void theRegisteredReplacementRunsInTheReplacedBlocksHostsAndItem() {
        Original original = new Original();
        LegacyBlockAdapter host = LegacyBlockAdapter.create(original);
        original.mcc$modern = host.block();
        ItemBlock item = new ItemBlock(original);
        ItemBridge.aliasBlockItem(original, item);
        Ids.claimBlock(original, 903);
        Ids.blocksList()[903] = null;
        Replacement replacement = new Replacement();
        Ids.claimBlock(replacement, 903);

        assertTrue(BlockSwaps164.adoptOnRegister(replacement)); // what the block bridge asks before registering
        assertSame(replacement, host.legacy());
        assertSame(host.block(), replacement.mcc$modern);
        assertTrue(LegacyBlockCore.hostsOf(replacement).contains(host));
        assertSame(replacement, item.mcc$block());
        assertEquals(7.0F, host.block().defaultBlockState().destroySpeed, 1e-6);
        assertNull(BlockSwaps164.pendingOriginal(replacement));
        assertTrue(BlockSwaps164.adoptOnRegister(replacement)); // a second registration registers nothing either
    }

    @Test
    void aVanillaBlockReplacedOnItsIdLendsTheReplacementItsIdentity() {
        Block sponge = org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge.vanilla("sponge", Block.class);
        Replacement replacement = new Replacement();
        BlockSwaps164.replaced(sponge, replacement); // what the id claim reports for blocksList[19] = null; new Replacement(19)
        try {
            assertTrue(BlockSwaps164.adoptOnRegister(replacement)); // the mod's registration registers no block of its own
            assertSame(sponge.mcc$vanilla, replacement.mcc$vanilla);
            assertSame(replacement, org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge.byName("minecraft:sponge"));
        } finally {
            org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge.adoptVanilla(sponge, replacement); // other tests see vanilla sponge again
        }
    }
}
