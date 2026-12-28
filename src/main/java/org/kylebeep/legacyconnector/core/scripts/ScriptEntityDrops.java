package org.kylebeep.legacyconnector.core.scripts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/**
 * Entity drop changes of legacy scripts (CraftTweaker's {@code <entity:x>.clearDrops()}, {@code removeDrop}, {@code addDrop},
 * {@code addPlayerOnlyDrop}), applied where CraftTweaker applied them: the living-drops event, so they hold for legacy mods' entities
 * (whose drops come from their code, not a loot table) as for modern ones. Changes per entity type run in script order.
 */
public final class ScriptEntityDrops {
    /** {@code kind}: clear, remove, add, addPlayer, function ({@code item}: the drop function's {@link ScriptFunctions} key). */
    public record Change(String entity, String kind, String item, int min, int max, float chance) {}

    private static volatile Map<Identifier, List<Change>> byEntity = Map.of();

    private ScriptEntityDrops() {}

    /** Replaces the changes (each script run sets them anew). */
    public static void set(List<Change> changes) {
        Map<Identifier, List<Change>> map = new HashMap<>();
        for (Change c : changes) {
            Identifier id = Identifier.tryParse(c.entity());
            if (id != null) map.computeIfAbsent(id, k -> new ArrayList<>()).add(c);
        }
        byEntity = Map.copyOf(map);
    }

    public static void onLivingDrops(LivingDropsEvent event) {
        Map<Identifier, List<Change>> map = byEntity;
        if (map.isEmpty()) return;
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) return;
        List<Change> changes = map.get(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        if (changes == null) return;
        boolean byPlayer = event.getSource().getEntity() instanceof Player;
        for (Change c : changes) {
            switch (c.kind()) {
                case "clear" -> event.getDrops().clear();
                case "remove" -> {
                    Item item = item(c.item());
                    if (item != Items.AIR) event.getDrops().removeIf(e -> e.getItem().is(item));
                }
                case "add", "addPlayer" -> {
                    if (c.kind().equals("addPlayer") && !byPlayer) continue;
                    Item item = item(c.item());
                    if (item == Items.AIR || entity.getRandom().nextFloat() >= c.chance()) continue;
                    int count = c.min() + (c.max() > c.min() ? entity.getRandom().nextInt(c.max() - c.min() + 1) : 0);
                    if (count <= 0) continue;
                    ItemEntity drop = new ItemEntity(entity.level(), entity.getX(), entity.getY(), entity.getZ(), new ItemStack(item, count));
                    drop.setDefaultPickUpDelay();
                    event.getDrops().add(drop);
                }
                default -> {
                }
            }
        }
        // drop functions after the other changes, each result at the entity's position plus half a block (CraftTweaker's mobDrop)
        ScriptFunctions.Runner runner = ScriptFunctions.runner();
        if (runner == null) return;
        for (Change c : changes) {
            if (!c.kind().equals("function")) continue;
            ItemStack stack;
            try {
                stack = runner.drop(c.item(), entity, event.getSource());
            } catch (ScriptFunctions.Unknown e) {
                continue;
            }
            if (stack == null || stack.isEmpty()) continue;
            ItemEntity drop = new ItemEntity(entity.level(), entity.getX() + 0.5, entity.getY() + 0.5, entity.getZ() + 0.5, stack);
            drop.setDefaultPickUpDelay();
            event.getDrops().add(drop);
        }
    }

    private static Item item(String id) {
        Identifier key = id == null ? null : Identifier.tryParse(id);
        return key == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(key);
    }
}
