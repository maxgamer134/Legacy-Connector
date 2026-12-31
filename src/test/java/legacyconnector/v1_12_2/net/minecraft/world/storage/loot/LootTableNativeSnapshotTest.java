package legacyconnector.v1_12_2.net.minecraft.world.storage.loot;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.LootMetadata1122;

class LootTableNativeSnapshotTest {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @SuppressWarnings("unchecked")
    private static List<LootPool> exposedPools(LootTable table) throws Exception {
        var field = LootTable.class.getDeclaredField("pools");
        field.setAccessible(true);
        return (List<LootPool>) field.get(table);
    }

    @Test void exposesUnnamedNativePoolsWithLegacyNamesAndPreservesNativeEntries() throws Exception {
        var nativePool = net.minecraft.world.level.storage.loot.LootPool.lootPool()
                .setRolls(ConstantValue.exactly(2)).add(LootItem.lootTableItem(Items.DIAMOND)).build();
        var second = net.minecraft.world.level.storage.loot.LootPool.lootPool()
                .setRolls(ConstantValue.exactly(1)).add(LootItem.lootTableItem(Items.STONE)).build();
        var nativeTable = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        nativeTable.addPool(nativePool);
        nativeTable.addPool(second);
        LootTable view = LootTable.mcc$view(nativeTable);
        var pools = exposedPools(view);
        assertEquals(List.of("main", "pool1"), pools.stream().map(LootPool::getName).toList());
        assertEquals("minecraft:diamond", pools.get(0).mcc$entries().get(0).getEntryName());
        var rebuilt = new LootPool(pools.get(0).mcc$entries().toArray(LootEntry[]::new),
                pools.get(0).mcc$conditions().toArray(legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition[]::new),
                pools.get(0).getRolls(), pools.get(0).getBonusRolls(), pools.get(0).getName());
        var replacement = new LootTable(new LootPool[] {rebuilt, pools.get(1)});
        assertTrue(replacement.mcc$canRebuildFrom(view));
        assertEquals(2, LootMetadata1122.pools(replacement.mcc$modern()).size());
        assertEquals(2, rebuilt.getRolls().getMin(), 0.001f);
    }

    @Test void ambiguousAliasesRefuseUnsafeSnapshots() throws Exception {
        var unnamed = net.minecraft.world.level.storage.loot.LootPool.lootPool().setRolls(ConstantValue.exactly(1)).build();
        var named = net.minecraft.world.level.storage.loot.LootPool.lootPool().name("main").setRolls(ConstantValue.exactly(1)).build();
        var nativeTable = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        nativeTable.addPool(unnamed);
        nativeTable.addPool(named);
        LootTable view = LootTable.mcc$view(nativeTable);
        assertTrue(exposedPools(view).isEmpty());
        assertFalse(new LootTable(new LootPool[0]).mcc$canRebuildFrom(view));
    }
    @Test void unnamedPoolAppendedAfterANamedMainPoolGetsTheNextFreeName() throws Exception {
        // NeoForge names a single-pool table's pool "main"; another mod then appends a pool without a name
        var named = net.minecraft.world.level.storage.loot.LootPool.lootPool().name("main").setRolls(ConstantValue.exactly(1)).build();
        var appended = net.minecraft.world.level.storage.loot.LootPool.lootPool().setRolls(ConstantValue.exactly(1)).build();
        var nativeTable = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        nativeTable.addPool(named);
        nativeTable.addPool(appended);
        LootTable view = LootTable.mcc$view(nativeTable);
        assertEquals(2, exposedPools(view).size());
        assertEquals("main", view.getPool("main").getName());
        assertEquals("pool1", exposedPools(view).get(1).getName());
    }

    /** A mod that runs its tables itself (pools shared by all chests of a building) finds its own condition objects in the pools. */
    @Test void poolConditionsOfAModKeepTheirClass() throws Exception {
        class Shared implements legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition {
            @Override public boolean testCondition(java.util.Random random, LootContext context) { return false; }
        }
        var condition = new Shared();
        var second = new Shared();
        var built = new LootPool(new LootEntry[0], new legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition[] {condition, second},
                new RandomValueRange(1, 3), new RandomValueRange(0), "shared");
        var table = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        table.addPool(built.mcc$modern());
        assertEquals(List.of(condition, second), LootTable.mcc$view(table).getPool("shared").mcc$conditions());
        // and again when the view is built into a table (LootTableLoadEvent)
        var staged = LootPool.mcc$snapshot(LootMetadata1122.pools(table).get(0), "shared", true).orElseThrow();
        assertEquals(List.of(condition, second), LootPool.mcc$snapshot(staged.mcc$modern(), "shared", false).orElseThrow().mcc$conditions());
        // a native condition stays a view of it
        var nativePool = net.minecraft.world.level.storage.loot.LootPool.lootPool().name("native").setRolls(ConstantValue.exactly(1))
                .when(net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition.randomChance(0.5F)).build();
        var view = LootPool.mcc$snapshot(nativePool, "native", false).orElseThrow().mcc$conditions();
        assertInstanceOf(org.kylebeep.legacyconnector.v1_12_2.bridge.NativeLootCondition1122.class, view.get(0));
    }

    private static net.minecraft.world.level.storage.loot.LootTable twoUnnamedPools() {
        var table = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        table.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().setRolls(ConstantValue.exactly(1)).add(LootItem.lootTableItem(Items.DIAMOND)).build());
        table.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().setRolls(ConstantValue.exactly(2)).add(LootItem.lootTableItem(Items.STONE)).build());
        return table;
    }

    @Test void removesAliasedUnnamedNativePoolByIdentity() {
        var table = twoUnnamedPools();
        var original = LootMetadata1122.pools(table);
        var view = LootTable.mcc$view(table);
        assertEquals("pool1", view.removePool("pool1").getName());
        assertEquals(List.of(original.get(0)), LootMetadata1122.pools(table));
        assertEquals("main", view.removePool("main").getName());
        assertTrue(LootMetadata1122.pools(table).isEmpty());
    }

    /** What the loot table manager hands out after NeoForge named the pools of a table with several of them. */
    private static net.minecraft.world.level.storage.loot.LootTable tableOfTheGame() {
        var table = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        table.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().name("pool0").setRolls(ConstantValue.exactly(1)).add(LootItem.lootTableItem(Items.DIAMOND)).build());
        table.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().name("pool1").setRolls(ConstantValue.exactly(2)).add(LootItem.lootTableItem(Items.STONE)).build());
        return table;
    }

    /** Forge 1.12.2 named them "main" and "pool1". */
    @Test void theFirstPoolOfAGameTableIsMain() throws Exception {
        var table = tableOfTheGame();
        var original = LootMetadata1122.pools(table);
        var view = LootTable.mcc$view(table);
        assertEquals(List.of("main", "pool1"), exposedPools(view).stream().map(LootPool::getName).toList());
        assertSame(original.get(0), view.getPool("main").mcc$sourcePool());
        assertEquals("minecraft:diamond", view.getPool("main").mcc$entries().get(0).getEntryName());
        assertSame(original.get(1), view.getPool("pool1").mcc$sourcePool());
        assertEquals("main", view.removePool("main").getName());
        assertEquals(List.of(original.get(1)), LootMetadata1122.pools(table));
    }

    /** The game's own pool keeps the name the other mods know, also when an old mod's listener has the table built again. */
    @Test void theNameAnOldModSeesIsNotGivenToTheGamesPool() {
        var staged = LootTable.mcc$stagedView(tableOfTheGame(), true);
        assertEquals("main", staged.getPool("main").getName());
        assertEquals(List.of("pool0", "pool1"), LootMetadata1122.pools(staged.mcc$modern()).stream()
                .map(net.minecraft.world.level.storage.loot.LootPool::getName).toList());
    }

    @Test void aPoolThatIsNamedMainKeepsTheName() throws Exception {
        var table = tableOfTheGame();
        table.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().name("main").setRolls(ConstantValue.exactly(1)).build());
        assertEquals(List.of("pool0", "pool1", "main"), exposedPools(LootTable.mcc$view(table)).stream().map(LootPool::getName).toList());
    }

    @Test void failedDispatchCannotChangeNativePoolAndSuccessfulDispatchCommitsRemoval() {
        var table = twoUnnamedPools();
        var original = LootMetadata1122.pools(table);
        var name = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test", "loot");
        assertThrows(IllegalStateException.class, () -> org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(table, name, event -> {
            var view = event.getTable();
            view.getPool("main").setRolls(new RandomValueRange(9));
            view.removePool("pool1");
            throw new IllegalStateException("listener failure");
        }));
        assertEquals(original, LootMetadata1122.pools(table));
        assertEquals(1, LootPool.mcc$snapshot(original.get(0), "main", true).orElseThrow().getRolls().getMin(), 0.001f);
        var result = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(table, name, event -> {
            event.getTable().removePool("main");
            return false;
        });
        assertNotNull(result);
        assertEquals(1, LootMetadata1122.pools(result).size());
        assertEquals(2, LootMetadata1122.pools(table).size());
    }

    @Test void failedNativeEntryUpdateDoesNotChangeView() throws Exception {
        var view = LootTable.mcc$view(twoUnnamedPools());
        var main = view.getPool("main");
        var other = view.getPool("pool1").getEntry("minecraft:stone");
        var weight = LootEntry.class.getDeclaredField("weight");
        weight.setAccessible(true);
        weight.setInt(other, 99);
        assertThrows(IllegalStateException.class, () -> main.addEntry(other));
        assertNull(main.getEntry("minecraft:stone"));
        assertEquals(1, main.mcc$entries().size());
    }

    private static net.minecraft.world.level.storage.loot.LootTable ambiguousTable() {
        var table = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        table.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().setRolls(ConstantValue.exactly(1)).build());
        table.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().name("main").setRolls(ConstantValue.exactly(1)).build());
        return table;
    }

    @Test void incompleteSnapshotKeepsAddedPoolsAndStillDispatchesObserverCancellationAndStandaloneReplacement() {
        var original = ambiguousTable();
        var name = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test", "ambiguous");
        var observed = new java.util.concurrent.atomic.AtomicBoolean();
        assertNull(org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original, name, event -> false));
        var added = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original, name, event -> {
            observed.set(true);
            event.getTable().addPool(new LootPool(new LootEntry[0], null, null, null, "extra"));
            return false;
        });
        assertTrue(observed.get());
        assertEquals(2, LootMetadata1122.pools(original).size());
        assertEquals(3, LootMetadata1122.pools(added).size());
        assertEquals(LootMetadata1122.pools(original), LootMetadata1122.pools(added).subList(0, 2));
        assertEquals("extra", LootMetadata1122.pools(added).get(2).getName());
        // a name the hidden pools hold already: refused, the original stays
        assertNull(org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original, name, event -> {
            event.getTable().addPool(new LootPool(new LootEntry[0], null, null, null, "main"));
            return false;
        }));
        assertEquals(2, LootMetadata1122.pools(original).size());
        var cancelled = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original, name, event -> true);
        assertNotNull(cancelled);
        assertTrue(LootMetadata1122.pools(cancelled).isEmpty());
        var replaced = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original, name, event -> {
            event.setTable(new LootTable(new LootPool[] {new LootPool(new LootEntry[0], null, null, null, "replacement")}));
            return false;
        });
        assertEquals("replacement", LootMetadata1122.pools(replaced).get(0).getName());
    }

    private static class MutableEntry extends LootEntry {
        int state;
        MutableEntry() { super(1, 0, null, "mutable"); }
        @Override public void addLoot(java.util.Collection<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> stacks,
                java.util.Random random, LootContext context) { state++; }
    }

    @Test void stagedLegacyEntryDoesNotExposeMutableNativeEntry() {
        var entry = new MutableEntry();
        var table = new LootTable(new LootPool[] {new LootPool(new LootEntry[] {entry}, null, null, null, "main")}).mcc$modern();
        var name = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test", "mutable");
        assertThrows(IllegalStateException.class, () -> org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(table, name, event -> {
            var exposed = event.getTable().getPool("main").getEntry("mutable");
            assertNotNull(exposed);
            assertNotSame(entry, exposed);
            assertFalse(exposed instanceof MutableEntry);
            assertThrows(UnsupportedOperationException.class, () -> exposed.addLoot(new java.util.ArrayList<>(), new java.util.Random(), null));
            throw new IllegalStateException("listener failure");
        }));
        assertEquals(0, entry.state);
    }

    @Test void ambiguousPoolReachesRealEventBusListeners() {
        var bus = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventBus();
        var observed = new java.util.concurrent.atomic.AtomicInteger();
        Object observer = new Object() {
            @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
            public void receive(legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent event) { observed.incrementAndGet(); }
        };
        Object canceller = new Object() {
            @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
            public void receive(legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent event) { event.setCanceled(true); }
        };
        Object replacer = new Object() {
            @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
            public void receive(legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent event) {
                event.setTable(new LootTable(new LootPool[] {new LootPool(new LootEntry[0], null, null, null, "replacement")}));
            }
        };
        var name = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test", "bus");
        bus.register(observer);
        assertNull(org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(ambiguousTable(), name, bus::post));
        assertEquals(1, observed.get());
        bus.unregister(observer);
        bus.register(canceller);
        var cancelled = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(ambiguousTable(), name, bus::post);
        assertTrue(LootMetadata1122.pools(cancelled).isEmpty());
        bus.unregister(canceller);
        bus.register(replacer);
        var replaced = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(ambiguousTable(), name, bus::post);
        assertEquals("replacement", LootMetadata1122.pools(replaced).get(0).getName());
        bus.unregister(replacer);
    }

    @Test void autonomousReplacementDropsOriginalTableFunctionsForCompleteAndIncompleteSources() throws Exception {
        var name = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test", "replacement");
        var functions = net.minecraft.world.level.storage.loot.LootTable.class.getDeclaredField("functions");
        functions.setAccessible(true);
        for (boolean ambiguous : new boolean[] {false, true}) {
            var builder = net.minecraft.world.level.storage.loot.LootTable.lootTable()
                    .apply(net.minecraft.world.level.storage.loot.functions.SetItemCountFunction.setCount(ConstantValue.exactly(3)));
            var original = builder.build();
            original.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().setRolls(ConstantValue.exactly(1)).build());
            if (ambiguous) original.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool().name("main").setRolls(ConstantValue.exactly(1)).build());
            assertEquals(1, ((List<?>) functions.get(original)).size());
            var replacement = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original, name, event -> {
                event.setTable(new LootTable(new LootPool[] {new LootPool(new LootEntry[0], null, null, null, "replacement")}));
                return false;
            });
            assertNotNull(replacement);
            assertTrue(((List<?>) functions.get(replacement)).isEmpty(), "original functions leaked for ambiguous=" + ambiguous);
            assertEquals(1, ((List<?>) functions.get(original)).size());
        }
    }

    @Test void dispatchReusesRegisteredLootNameForIdentityComparisons() {
        var nativeName = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft", "chests/abandoned_mineshaft");
        var result = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(twoUnnamedPools(), nativeName, event -> {
            assertSame(LootTableList.CHESTS_ABANDONED_MINESHAFT, event.getName());
            return false;
        });
        assertNotNull(result);
        var modId = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("example", "chests/custom");
        assertSame(modId, LootTableList.register(modId));
        assertTrue(LootTableList.getAll().contains(modId));
        assertThrows(IllegalArgumentException.class, () -> LootTableList.register(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("example", "chests/custom")));
        assertThrows(IllegalArgumentException.class, () -> LootTableList.register(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft", "chests/abandoned_mineshaft")));
        var nativeModId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("example", "chests/custom");
        org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(twoUnnamedPools(), nativeModId, event -> {
            assertSame(modId, event.getName());
            return false;
        });
    }

    @Test void identityBasedInjectorRunsBeforeLowPriorityLootEditor() {
        var bus = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventBus();
        Object injector = new Object() {
            @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
            public void receive(legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent event) {
                if (event.getName() == LootTableList.CHESTS_ABANDONED_MINESHAFT)
                    event.getTable().addPool(new LootPool(new LootEntry[] {new LootEntryEmpty(1, 0, null, "crystal")}, null, null, null, "AE2 Crystals"));
            }
        };
        Object editor = new Object() {
            @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent(priority = legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventPriority.LOW)
            public void receive(legacyconnector.v1_12_2.net.minecraftforge.event.LootTableLoadEvent event) {
                var pool = event.getTable().getPool("AE2 Crystals");
                assertNotNull(pool);
                assertNotNull(pool.removeEntry("crystal"));
            }
        };
        bus.register(injector);
        bus.register(editor);
        var original = twoUnnamedPools();
        var result = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft", "chests/abandoned_mineshaft"), bus::post);
        assertNotNull(result);
        assertEquals(3, LootMetadata1122.pools(result).size());
        assertEquals(2, LootMetadata1122.pools(original).size());
        bus.unregister(injector);
        bus.unregister(editor);
    }

    @Test void duplicateEntriesUseForgeSuffixAndRetainNativeIdentity() throws Exception {
        var nativePool = net.minecraft.world.level.storage.loot.LootPool.lootPool().setRolls(ConstantValue.exactly(1))
                .add(LootItem.lootTableItem(Items.BOOK).apply(net.minecraft.world.level.storage.loot.functions.SetItemCountFunction.setCount(ConstantValue.exactly(2))))
                .add(LootItem.lootTableItem(Items.BOOK).apply(net.minecraft.world.level.storage.loot.functions.SetItemCountFunction.setCount(ConstantValue.exactly(3))))
                .add(LootItem.lootTableItem(Items.BOOK).apply(net.minecraft.world.level.storage.loot.functions.SetItemCountFunction.setCount(ConstantValue.exactly(4)))).build();
        var original = net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
        original.addPool(nativePool);
        var entriesField = net.minecraft.world.level.storage.loot.LootPool.class.getDeclaredField("entries");
        entriesField.setAccessible(true);
        var originals = (List<?>) entriesField.get(nativePool);
        var first = originals.get(0);
        var second = originals.get(1);
        var third = originals.get(2);
        var nativeName = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft", "chests/stronghold_library");
        var unchanged = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original, nativeName, event -> {
            var entries = event.getTable().getPool("main").mcc$entries();
            assertEquals(List.of("minecraft:book", "minecraft:book#0", "minecraft:book#1"), entries.stream().map(LootEntry::getEntryName).toList());
            return false;
        });
        assertEquals(List.of(first, second, third), entriesField.get(LootMetadata1122.pools(unchanged).get(0)));
        var removed = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original, nativeName, event -> {
            assertNotNull(event.getTable().getPool("main").removeEntry("minecraft:book#0"));
            return false;
        });
        assertEquals(List.of(first, third), entriesField.get(LootMetadata1122.pools(removed).get(0)));
        assertEquals(List.of(first, second, third), entriesField.get(nativePool));
        var nonVanilla = org.kylebeep.legacyconnector.v1_12_2.bridge.Loot1122.mcc$applyLegacyEvent(original,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("example", "loot"), event -> {
            assertEquals(List.of("minecraft:book", "minecraft:book#0", "minecraft:book#1"),
                    event.getTable().getPool("main").mcc$entries().stream().map(LootEntry::getEntryName).toList());
            event.getTable().addPool(new LootPool(new LootEntry[0], null, null, null, "extra"));
            return false;
        });
        assertEquals(List.of(first, second, third), entriesField.get(LootMetadata1122.pools(nonVanilla).get(0)));
        assertEquals(2, LootMetadata1122.pools(nonVanilla).size());
    }

}
