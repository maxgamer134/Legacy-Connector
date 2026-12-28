package legacyconnector.v1_12_2.net.minecraft.advancements.critereon;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.advancements.CriteriaTriggers;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class InventoryChangeTriggerTest {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void exposesRegisteredVanillaTrigger() {
        assertNotNull(CriteriaTriggers.INVENTORY_CHANGED);
        assertSame(CriteriaTriggers.INVENTORY_CHANGED, CriteriaTriggers.get(new ResourceLocation("minecraft:inventory_changed")));
    }

    @Test void fullInventoryReachesModernSingleAndMultiItemPredicates() {
        Inventory inventory = new Inventory(null);
        inventory.setItem(0, new ItemStack(Items.STONE));
        inventory.setItem(1, new ItemStack(Items.DIAMOND));
        var single = new net.minecraft.advancements.criterion.InventoryChangeTrigger.TriggerInstance(
                Optional.empty(), net.minecraft.advancements.criterion.InventoryChangeTrigger.TriggerInstance.Slots.ANY,
                List.of(ItemPredicate.Builder.item().of(Items.DIAMOND).build()));
        var multi = new net.minecraft.advancements.criterion.InventoryChangeTrigger.TriggerInstance(
                Optional.empty(), net.minecraft.advancements.criterion.InventoryChangeTrigger.TriggerInstance.Slots.ANY,
                List.of(ItemPredicate.Builder.item().of(Items.STONE).build(), ItemPredicate.Builder.item().of(Items.DIAMOND).build()));
        assertFalse(single.matches(inventory, ItemStack.EMPTY, 0, 39, 2));
        List<ItemStack> candidates = new ArrayList<>();
        InventoryChangeTrigger.forEachCandidate(inventory, candidates::add);
        assertEquals(2, candidates.size());
        assertTrue(candidates.stream().anyMatch(stack -> single.matches(inventory, stack, 0, 39, 2)));
        assertTrue(candidates.stream().anyMatch(stack -> multi.matches(inventory, stack, 0, 39, 2)));
    }

    @Test void legacyListenersAreMatchedAndCanBeRemoved() throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) field.get(null);
        var nativeAdvancements = (net.minecraft.server.PlayerAdvancements) unsafe.allocateInstance(net.minecraft.server.PlayerAdvancements.class);
        var advancements = new legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements(null) {
            @Override public net.minecraft.server.PlayerAdvancements mcc$modern() { return nativeAdvancements; }
        };
        var inventory = new legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer(null) {
            @Override public int getSizeInventory() { return 2; }
            @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getStackInSlot(int slot) {
                return legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY;
            }
        };
        var trigger = CriteriaTriggers.INVENTORY_CHANGED;
        var bounds = MinMaxBounds.UNBOUNDED;
        var expected = new InventoryChangeTrigger.Instance(bounds, bounds, new MinMaxBounds(2f, 2f), new legacyconnector.v1_12_2.net.minecraft.advancements.critereon.ItemPredicate[0]);
        var nonmatching = new InventoryChangeTrigger.Instance(bounds, bounds, new MinMaxBounds(1f, 1f), new legacyconnector.v1_12_2.net.minecraft.advancements.critereon.ItemPredicate[0]);
        var matched = new legacyconnector.v1_12_2.net.minecraft.advancements.ICriterionTrigger.Listener<>(expected, null, "matched");
        var missed = new legacyconnector.v1_12_2.net.minecraft.advancements.ICriterionTrigger.Listener<>(nonmatching, null, "missed");
        int[] count = {0};
        matched.mcc$grant = () -> count[0]++;
        missed.mcc$grant = () -> fail("unmatched criterion was granted");
        trigger.addListener(advancements, matched);
        trigger.addListener(advancements, missed);
        trigger.triggerListeners(advancements, inventory);
        assertEquals(1, count[0]);
        trigger.removeListener(advancements, matched);
        trigger.triggerListeners(advancements, inventory);
        assertEquals(1, count[0]);
        trigger.addListener(advancements, matched);
        CriteriaTriggers.removeAllListenersForPlayer(advancements); // logout / reload
        trigger.triggerListeners(advancements, inventory);
        assertEquals(1, count[0]);
        trigger.addListener(advancements, matched); // new registrations after reload
        trigger.triggerListeners(advancements, inventory);
        assertEquals(2, count[0]);
        CriteriaTriggers.removeAllListenersForPlayer(advancements);
        // a mod's subclass of the instance (no items, its own test of the inventory) is asked with the inventory itself
        int[] asked = {0};
        var own = new InventoryChangeTrigger.Instance(bounds, bounds, bounds, null) {
            @Override public boolean test(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inv) {
                asked[0]++;
                return inv == inventory;
            }
        };
        var ownListener = new legacyconnector.v1_12_2.net.minecraft.advancements.ICriterionTrigger.Listener<InventoryChangeTrigger.Instance>(own, null, "own");
        ownListener.mcc$grant = () -> count[0]++;
        trigger.addListener(advancements, ownListener);
        trigger.triggerListeners(advancements, inventory);
        assertEquals(1, asked[0]);
        assertEquals(3, count[0]);
        CriteriaTriggers.removeAllListenersForPlayer(advancements);
        assertTrue(new InventoryChangeTrigger.Instance(bounds, bounds, bounds, null).test(inventory), "no items is any inventory");
    }

    @Test void matchAllListenersBeforeGrantCallbacksMutateInventory() throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) field.get(null);
        var nativeAdvancements = (net.minecraft.server.PlayerAdvancements) unsafe.allocateInstance(net.minecraft.server.PlayerAdvancements.class);
        var advancements = new legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements(null) {
            @Override public net.minecraft.server.PlayerAdvancements mcc$modern() { return nativeAdvancements; }
        };
        boolean[] empty = {true};
        var nonempty = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new legacyconnector.v1_12_2.net.minecraft.item.Item());
        var inventory = new legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer(null) {
            @Override public int getSizeInventory() { return 1; }
            @Override public legacyconnector.v1_12_2.net.minecraft.item.ItemStack getStackInSlot(int slot) {
                return empty[0] ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : nonempty;
            }
        };
        var trigger = new InventoryChangeTrigger();
        var condition = new InventoryChangeTrigger.Instance(MinMaxBounds.UNBOUNDED, MinMaxBounds.UNBOUNDED,
                new MinMaxBounds(1f, 1f), new legacyconnector.v1_12_2.net.minecraft.advancements.critereon.ItemPredicate[0]);
        var a = new legacyconnector.v1_12_2.net.minecraft.advancements.ICriterionTrigger.Listener<>(condition, null, "a");
        var b = new legacyconnector.v1_12_2.net.minecraft.advancements.ICriterionTrigger.Listener<>(condition, null, "b");
        int[] count = {0};
        a.mcc$grant = b.mcc$grant = () -> { count[0]++; empty[0] = false; };
        trigger.addListener(advancements, a);
        trigger.addListener(advancements, b);
        trigger.triggerListeners(advancements, inventory);
        assertEquals(2, count[0]);
        trigger.removeAllListeners(advancements);
    }

    @Test void emptyInventoryStillFiresSlotOnlyCriteria() {
        Inventory inventory = new Inventory(null);
        var slotsOnly = new net.minecraft.advancements.criterion.InventoryChangeTrigger.TriggerInstance(
                Optional.empty(), net.minecraft.advancements.criterion.InventoryChangeTrigger.TriggerInstance.Slots.ANY, List.of());
        List<ItemStack> candidates = new ArrayList<>();
        InventoryChangeTrigger.forEachCandidate(inventory, candidates::add);
        assertEquals(1, candidates.size());
        assertTrue(candidates.get(0).isEmpty());
        assertTrue(slotsOnly.matches(inventory, candidates.get(0), 0, 41, 0));
    }

    /**
     * The 1.12 readers of the vanilla triggers keep the conditions they read (what a coremod hook that rebuilds an advancement writes back), over every
     * advancement file of the 1.12.2 client jar named by the environment variable {@code LC_MC1122_JAR} (skipped without it).
     */
    @Test void vanilla112AdvancementFilesKeepTheirConditions() throws Exception {
        String jar = System.getenv("LC_MC1122_JAR");
        org.junit.jupiter.api.Assumptions.assumeTrue(jar != null && new java.io.File(jar).isFile(), "LC_MC1122_JAR names no 1.12.2 client jar");
        com.google.gson.JsonDeserializationContext context = new com.google.gson.JsonDeserializationContext() {
            @Override public <T> T deserialize(com.google.gson.JsonElement json, java.lang.reflect.Type type) {
                return new com.google.gson.Gson().fromJson(json, type);
            }
        };
        List<String> wrong = new ArrayList<>();
        int criteria = 0;
        try (var zip = new java.util.zip.ZipFile(jar)) {
            for (var entry : java.util.Collections.list(zip.entries())) {
                String name = entry.getName();
                if (!name.startsWith("assets/minecraft/advancements/") || !name.endsWith(".json")) continue;
                com.google.gson.JsonObject root;
                try (var in = new java.io.InputStreamReader(zip.getInputStream(entry), java.nio.charset.StandardCharsets.UTF_8)) {
                    root = com.google.gson.JsonParser.parseReader(in).getAsJsonObject();
                }
                for (var c : root.getAsJsonObject("criteria").entrySet()) {
                    var criterion = c.getValue().getAsJsonObject();
                    String trigger = criterion.get("trigger").getAsString();
                    var conditions = criterion.has("conditions") ? criterion.getAsJsonObject("conditions") : new com.google.gson.JsonObject();
                    var t = CriteriaTriggers.get(new ResourceLocation(trigger));
                    criteria++;
                    if (t == null) {
                        wrong.add(name + "#" + c.getKey() + ": no trigger " + trigger);
                        continue;
                    }
                    try {
                        Object instance = t.deserializeInstance(conditions, context);
                        var kept = instance instanceof AbstractCriterionInstance a ? a.mcc$conditions : null;
                        if (!conditions.equals(kept)) wrong.add(name + "#" + c.getKey() + " (" + trigger + "): " + kept + " for " + conditions);
                    } catch (RuntimeException | LinkageError e) {
                        wrong.add(name + "#" + c.getKey() + " (" + trigger + "): " + e);
                    }
                }
            }
        }
        assertTrue(criteria > 400, "read " + criteria + " criteria");
        assertTrue(wrong.isEmpty(), wrong.size() + " of " + criteria + ":\n" + String.join("\n", wrong.subList(0, Math.min(40, wrong.size()))));
    }

    /** A display a mod built goes to the client in 1.12's form, each written by the mod's own object (with its extra data) and read back on its own. */
    @Test void modDisplaysTravelIn112Form() {
        var title = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("Spells");
        var description = new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString("Cast one");
        var own = new legacyconnector.v1_12_2.net.minecraft.advancements.DisplayInfo(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY, title,
                description, new ResourceLocation("mod:textures/gui/bg.png"), legacyconnector.v1_12_2.net.minecraft.advancements.FrameType.GOAL, true, true, false) {
            @Override public void write(legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer buf) {
                super.write(buf);
                buf.writeInt(0xFF00FF);
            }
        };
        own.setPosition(3f, 4.5f);
        java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.advancements.DisplayInfo> displays = new java.util.LinkedHashMap<>();
        displays.put("mod:a", own);
        displays.put("mod:b", new legacyconnector.v1_12_2.net.minecraft.advancements.DisplayInfo(legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY,
                title, description, null, legacyconnector.v1_12_2.net.minecraft.advancements.FrameType.TASK, false, false, true));
        var read = org.kylebeep.legacyconnector.v1_12_2.advancement.AdvancementDisplays1122.read(
                org.kylebeep.legacyconnector.v1_12_2.advancement.AdvancementDisplays1122.write(displays));
        assertEquals(java.util.List.of("mod:a", "mod:b"), java.util.List.copyOf(read.keySet()));
        var a = read.get("mod:a");
        assertEquals("Spells", a.getTitle().getUnformattedText());
        assertEquals(legacyconnector.v1_12_2.net.minecraft.advancements.FrameType.GOAL, a.getFrame());
        assertEquals("mod:textures/gui/bg.png", a.getBackground().toString());
        assertEquals(4.5f, a.getY());
        assertTrue(a.shouldShowToast());
        assertTrue(read.get("mod:b").isHidden());
        assertEquals(null, read.get("mod:b").getBackground());
    }

    /** 1.12's tests of the block instances (what a mod's own subclass falls back on): the block, then each listed property. */
    @Test void blockInstancesTestTheBlockAndItsProperties() {
        var stone = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE;
        var dirt = legacyconnector.v1_12_2.net.minecraft.init.Blocks.DIRT;
        var state = stone.getDefaultState();
        assertTrue(new EnterBlockTrigger.Instance(stone, null).test(state));
        assertFalse(new EnterBlockTrigger.Instance(dirt, null).test(state));
        assertTrue(new EnterBlockTrigger.Instance(null, null).test(state));
        assertTrue(new PlacedBlockTrigger.Instance(stone, null, null, null).test(state, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0), null,
                legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY));
        assertFalse(new PlacedBlockTrigger.Instance(dirt, null, null, null).test(state, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0), null,
                legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY));
    }
}
