package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;

/**
 * FML global entity eggs ({@code registerGlobalEntityID} with colours) as modern spawn eggs: one item per legacy mob,
 * with the mod's colours, in the spawn egg tab.
 */
public final class LegacySpawnEggs {
    private static final List<Identifier> EGGS = new CopyOnWriteArrayList<>();

    private LegacySpawnEggs() {}

    @SuppressWarnings("unchecked")
    public static synchronized void register(LegacyHosts.Info info, int background, int foreground) {
        if (info == null || !info.kind().living()) return;
        Identifier id = Identifier.fromNamespaceAndPath(info.id().getNamespace(), info.id().getPath() + "_spawn_egg");
        if (BuiltInRegistries.ITEM.containsKey(id)) return;
        EntityType<? extends Mob> type = (EntityType<? extends Mob>) info.type();
        Supplier<EntityType<? extends Mob>> supplier = () -> type;
        add(id, new Egg(supplier, background, foreground, type));
    }

    /**
     * A legacy egg for a vanilla mob: nothing when 1.21 has an egg for it (its own colours win), else a layer egg ({@code legacyconnector:<path>_spawn_egg})
     * for a mob type (the giant). Other types get none.
     */
    @SuppressWarnings("unchecked")
    public static synchronized void registerVanilla(EntityType<?> type, int background, int foreground) {
        if (type == null || net.minecraft.world.item.SpawnEggItem.byId(type) != null) return;
        Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        Identifier id = Identifier.fromNamespaceAndPath(org.kylebeep.legacyconnector.LegacyConnector.MOD_ID, key.getPath() + "_spawn_egg");
        // mob types only: every type outside MISC is a mob, and the MISC mobs (golems, villagers) have 1.21 eggs; a lightning bolt gets none
        if (BuiltInRegistries.ITEM.containsKey(id) || type.getCategory() == net.minecraft.world.entity.MobCategory.MISC) return;
        EntityType<? extends Mob> mob = (EntityType<? extends Mob>) type;
        add(id, new Egg(() -> mob, background, foreground, type));
    }

    private static void add(Identifier id, Egg egg) {
        LegacyRegistrar.register(BuiltInRegistries.ITEM, id, egg);
        EGGS.add(id);
        org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.computed(net.minecraft.util.Util.makeDescriptionId("item", id), () -> egg.getName(ItemStack.EMPTY).getString());
    }

    private static final List<Identifier> UNLISTED = new CopyOnWriteArrayList<>();

    /**
     * Eggs for the mobs their mod gave none: modern code shows a mob by its spawn egg ({@code SpawnEggItem.byId}), and without one it had a blank picture.
     * No creative tab lists them and the middle click still gives what the old game gave ({@link #listed}). Runs at the end of loading.
     */
    public static void registerMissing(java.util.Collection<? extends EntityType<?>> types, java.util.function.Function<EntityType<?>, Component> names) {
        List<EntityType<?>> sorted = new java.util.ArrayList<>(types);
        sorted.sort(java.util.Comparator.comparing(BuiltInRegistries.ENTITY_TYPE::getKey)); // the same order in every game
        for (EntityType<?> type : sorted) {
            Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            Identifier id = key.withSuffix("_spawn_egg");
            if (BuiltInRegistries.ITEM.containsKey(id)) continue;
            @SuppressWarnings("unchecked")
            EntityType<? extends Mob> mob = (EntityType<? extends Mob>) type;
            LegacyRegistrar.register(BuiltInRegistries.ITEM, id, new UnlistedEgg(() -> mob, type, names));
            UNLISTED.add(id);
            org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.computed(net.minecraft.util.Util.makeDescriptionId("item", id),
                    () -> name(names.apply(type), type).getString());
        }
    }

    /** Two colours for the egg of a mob whose mod chose none, always the same for the same mob. */
    public static int[] madeColors(String mob) {
        return EggColors.made(mob);
    }

    /** What the middle click on a mob gives, without the eggs of {@link #registerMissing}: the old game gave nothing there. */
    public static ItemStack listed(ItemStack picked) {
        return picked != null && picked.getItem() instanceof UnlistedEgg ? null : picked;
    }

    public static List<Identifier> unlisted() {
        return List.copyOf(UNLISTED);
    }

    private static Component name(Component entity, EntityType<?> type) {
        return Component.translatable("legacyconnector.spawn_egg", entity != null ? entity : type.getDescription());
    }

    public static List<Identifier> ids() {
        return List.copyOf(EGGS);
    }

    public static void addToTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != CreativeModeTabs.SPAWN_EGGS) return;
        for (Identifier id : EGGS) event.accept(org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ITEM, id));
    }

    /** Generated item models (the vanilla spawn egg template; NeoForge tints its two layers). */
    public static void contributeModels(Map<String, Supplier<byte[]>> out) {
        byte[] model = "{\"parent\":\"minecraft:item/template_spawn_egg\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (Identifier id : EGGS) out.put("assets/" + id.getNamespace() + "/models/item/" + id.getPath() + ".json", () -> model);
        for (Identifier id : UNLISTED) out.put("assets/" + id.getNamespace() + "/models/item/" + id.getPath() + ".json", () -> model);
    }

    /** An egg of {@link #registerMissing}, in the colours of the mod's own egg item for the mob when it has one, else in two of its own. */
    private static final class UnlistedEgg extends DeferredSpawnEggItem {
        private final EntityType<?> type;
        private final java.util.function.Function<EntityType<?>, Component> names;
        private int[] colors;

        UnlistedEgg(Supplier<EntityType<? extends Mob>> supplier, EntityType<?> type, java.util.function.Function<EntityType<?>, Component> names) {
            super(supplier, 0, 0, org.kylebeep.legacyconnector.core.host.HostProperties.item());
            this.type = type;
            this.names = names;
        }

        @Override
        public int getColor(int layer) {
            if (colors == null) {
                Component entity = names.apply(type);
                int[] own = entity == null ? null : EggColors.of(entity.getString());
                colors = own != null ? own : EggColors.made(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
            }
            return 0xFF000000 | colors[layer == 0 ? 0 : 1];
        }

        @Override
        public Component getName(ItemStack stack) {
            return name(names.apply(type), type);
        }
    }

    private static final class Egg extends DeferredSpawnEggItem {
        private final EntityType<?> type;

        Egg(Supplier<EntityType<? extends Mob>> supplier, int background, int foreground, EntityType<?> type) {
            super(supplier, background, foreground, org.kylebeep.legacyconnector.core.host.HostProperties.item());
            this.type = type;
        }

        @Override
        public Component getName(ItemStack stack) {
            Component entity = LegacyHosts.displayName(type);
            return Component.translatable("legacyconnector.spawn_egg", entity != null ? entity : type.getDescription());
        }
    }
}
