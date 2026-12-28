package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs;

/**
 * Coremod places that were wrongly listed as handled by 1.21 (loss audit, 2026-12-18): the Strength/Weakness amount hook, the shaped recipe key
 * reader, and the entity tables' static initialiser. Hooks are test methods bound to the places as the loader's list would bind a mod's.
 */
class CoremodAuditSites1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private final List<CoremodSites.Site> installed = new java.util.ArrayList<>();

    @AfterEach
    void uninstall() throws Exception {
        for (CoremodSites.Site site : installed) {
            ((List<?>) field("listed").get(site)).clear();
            field("any").set(site, false);
            field("hooks").set(site, null);
        }
        installed.clear();
    }

    private static Field field(String name) throws Exception {
        Field f = CoremodSites.Site.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** Binds a static method of this class to the place, every parameter taken from the value of the same index. */
    @SuppressWarnings("unchecked")
    private void install(CoremodSites.Site site, String method, MethodType type) throws Exception {
        var raw = MethodHandles.lookup().findStatic(CoremodAuditSites1710Test.class, method, type);
        int n = type.parameterCount();
        var handle = raw.asType(raw.type().generic()).asSpreader(Object[].class, n).asType(MethodType.methodType(Object.class, Object[].class));
        int[] from = new int[n];
        for (int i = 0; i < n; i++) from[i] = i;
        var boundType = Class.forName(CoremodSites.class.getName() + "$Bound");
        var boundCtor = boundType.getDeclaredConstructors()[0];
        boundCtor.setAccessible(true);
        Object bound = boundCtor.newInstance(method, handle, from, new Class<?>[n], new Object[n], false, getClass().getClassLoader(), null, "");
        Object hooks = Array.newInstance(boundType, 1);
        Array.set(hooks, 0, bound);
        var listedCtor = Class.forName(CoremodSites.class.getName() + "$Listed").getDeclaredConstructors()[0];
        listedCtor.setAccessible(true);
        ((List<Object>) field("listed").get(site)).add(listedCtor.newInstance("test", "test", method, type.toMethodDescriptorString(), ""));
        field("any").set(site, true);
        field("hooks").set(site, hooks);
        installed.add(site);
    }

    /** LOTR's 1.7.10 curve: Weakness -0.5 per level, Strength (and anything else) +0.5 per level. */
    public static double strengthModifier(Potion potion, int amplifier, AttributeModifier modifier) {
        return potion.id == Potion.weakness.id ? -0.5D * (amplifier + 1) : 0.5D * (amplifier + 1);
    }

    private static net.minecraft.world.entity.ai.attributes.AttributeModifier attackDamage(Holder<MobEffect> effect, int amplifier) {
        net.minecraft.world.entity.ai.attributes.AttributeModifier[] found = new net.minecraft.world.entity.ai.attributes.AttributeModifier[1];
        effect.value().createModifiers(amplifier, (attribute, modifier) -> {
            if (attribute.value() == Attributes.ATTACK_DAMAGE.value()) found[0] = modifier;
        });
        return found[0];
    }

    @Test
    void strengthAndWeaknessTakeTheHooksAmountAndThe1710Operation() throws Exception {
        var strength = attackDamage(MobEffects.DAMAGE_BOOST, 0);
        var weakness = attackDamage(MobEffects.WEAKNESS, 0);
        install(CoremodSitesMobs.ATTACK_DAMAGE_AMOUNT, "strengthModifier", MethodType.methodType(double.class, Potion.class, int.class, AttributeModifier.class));
        try {
            CoremodSitesMobs.damageCurves();
            var s = attackDamage(MobEffects.DAMAGE_BOOST, 1);
            assertEquals(1.0D, s.amount(), 1e-9); // 0.5 * (1 + 1), where 1.21 alone gives 6
            assertEquals(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, s.operation());
            assertEquals(strength.id(), s.id());
            var w = attackDamage(MobEffects.WEAKNESS, 0);
            assertEquals(-0.5D, w.amount(), 1e-9);
            assertEquals(net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE, w.operation());
            assertEquals(weakness.id(), w.id());
        } finally {
            MobEffects.DAMAGE_BOOST.value().addAttributeModifier(Attributes.ATTACK_DAMAGE, strength.id(), strength.amount(), strength.operation());
            MobEffects.WEAKNESS.value().addAttributeModifier(Attributes.ATTACK_DAMAGE, weakness.id(), weakness.amount(), weakness.operation());
        }
    }

    public static HashMap<Character, Object> registryNames(int first, boolean ore, Object[] params) {
        HashMap<Character, Object> out = new HashMap<>();
        for (int i = first; i + 1 < params.length; i += 2) out.put((Character) params[i], ore ? "ore:" + params[i + 1] : "name:" + params[i + 1]);
        return out;
    }

    @Test
    void shapedKeysGoThroughTheHookOnlyWhenOneIsListed() throws Exception {
        Object[] params = {"#", '#', "minecraft:stone"};
        assertNull(CoremodSitesServer.shapedKeys(1, params)); // no hook: the shim reads the key as 1.7.10 did (a string leaves the slot empty)
        install(CoremodSitesServer.SHAPED_KEYS, "registryNames", MethodType.methodType(HashMap.class, int.class, boolean.class, Object[].class));
        Map<?, ?> map = CoremodSitesServer.shapedKeys(1, params);
        assertEquals(Map.of('#', "name:minecraft:stone"), map); // vanilla's shaped recipe is no ore recipe: the flag is false
    }

    public static void entityTables(EntityList ignored) {
        EntityList.entityEggs.put(53, new EntityList.EntityEggInfo(53, 44975, 5071681)); // Giant: 1.21 has no egg
        EntityList.entityEggs.put(99, new EntityList.EntityEggInfo(99, 12960449, 16769484)); // iron golem: 1.21 has one
    }

    @Test
    void entityTablesHookRunsOnceAndAddsOnlyTheEggs121Lacks() throws Exception {
        var items = org.kylebeep.legacyconnector.util.OpenItemRegistry.open(); // the eggs register items; put back frozen for later tests
        install(CoremodSitesMobs.ENTITY_TABLES, "entityTables", MethodType.methodType(void.class, EntityList.class));
        try {
            CoremodSitesMobs.afterPostInit();
            List<Identifier> eggs = LegacySpawnEggs.ids();
            assertTrue(eggs.contains(Identifier.fromNamespaceAndPath("legacyconnector", "giant_spawn_egg")), eggs.toString());
            assertFalse(eggs.stream().anyMatch(id -> id.getPath().equals("iron_golem_spawn_egg")), eggs.toString());
            assertTrue(EntityList.entityEggs.containsKey(53));
            int before = eggs.size();
            CoremodSitesMobs.afterPostInit(); // once only
            assertEquals(before, LegacySpawnEggs.ids().size());
        } finally {
            items.restore();
            EntityList.entityEggs.remove(53);
            EntityList.entityEggs.remove(99);
        }
    }

    @Test
    void scheduledTickFlagIsClearOutsideAHook() {
        assertSame(null, legacyconnector.v1_7_10.net.minecraft.block.Block.mcc$SCHEDULED.get());
    }

    public static void tableMade(Object container) {}

    /** The player's own 2x2 grid is no crafting table, whether a mod hooks the table's constructor or not. */
    @Test
    void ownGridUnderAWorkbenchHook() throws Exception {
        install(CoremodSitesServer.WORKBENCH_INIT, "tableMade", MethodType.methodType(void.class, Object.class));
        var inventory = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.inventory.InventoryMenu.class);
        var player = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        var level = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.ServerLevel.class);
        var table = new net.minecraft.world.inventory.CraftingMenu(1, new net.minecraft.world.entity.player.Inventory(null));
        var none = CoremodSitesServer.beginCrafting(table, player, level);
        try {
            var open = CoremodSitesServer.crafting();
            org.junit.jupiter.api.Assertions.assertNotNull(open);
            var outer = CoremodSitesServer.beginCrafting(inventory, player, level);
            assertSame(open, outer);
            assertNull(CoremodSitesServer.crafting());
            CoremodSitesServer.endCrafting(outer);
            assertSame(open, CoremodSitesServer.crafting());
        } finally {
            CoremodSitesServer.endCrafting(none);
        }
    }
}
