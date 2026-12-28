package org.kylebeep.legacyconnector.compat.forestry;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import forestry.api.IForestryApi;
import forestry.api.core.genetics.ForestrySpeciesTypes;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import legacyconnector.v1_7_10.forestry.api.storage.BackpackManager;
import legacyconnector.v1_7_10.forestry.api.storage.EnumBackpackType;
import legacyconnector.v1_7_10.forestry.api.storage.IBackpackDefinition;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.compat.forestry.base.IBackpackInterfaceBase;
import org.kylebeep.legacyconnector.compat.forestry.genetics.AlleleRegistry;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * Forestry 4.x's backpack interface on Forestry 1.21's: a legacy backpack definition becomes a real Forestry backpack item (Forestry's own
 * inventory, modes, stowing and GUI), registered under the defining mod's namespace; the legacy mod gets a legacy item standing for it, so
 * its own registerItem call, recipes and stacks all reach the modern backpack. T1 is Forestry's normal backpack, T2 the woven one, APIARIST
 * the naturalist (bee) backpack.
 */
public final class Backpacks extends IBackpackInterfaceBase {
    record Made(Identifier id, String type, IBackpackDefinition def, net.minecraft.world.item.Item item) {}

    static final List<Made> MADE = new ArrayList<>();

    @Override
    public synchronized Item addBackpack(IBackpackDefinition def, EnumBackpackType type) {
        if (def == null || type == null) return null;
        LegacyModContainer1710 owner = LegacyModContainer1710.active();
        String ns = owner != null ? owner.record().modernId : "legacyconnector";
        String key = def.getKey() == null ? "backpack" : def.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        String suffix = switch (type) {
            case T1 -> "backpack";
            case T2 -> "backpack_woven";
            case APIARIST -> "backpack";
        };
        Identifier id = Identifier.fromNamespaceAndPath(ns, key + "_" + suffix);
        forestry.api.core.backpacks.IBackpackDefinition modernDef = new ModernDefinition(def);
        try {
            var iface = IForestryApi.INSTANCE.getBackpackInterface();
            net.minecraft.world.item.Item modern = switch (type) {
                case T1 -> iface.createBackpack(modernDef, forestry.api.core.backpacks.EnumBackpackType.NORMAL);
                case T2 -> iface.createBackpack(modernDef, forestry.api.core.backpacks.EnumBackpackType.WOVEN);
                case APIARIST -> iface.createNaturalistBackpack(modernDef, ForestrySpeciesTypes.BEE);
            };
            LegacyRegistrar.register(BuiltInRegistries.ITEM, id, modern);
            MADE.add(new Made(id, type == EnumBackpackType.T2 ? "woven" : "normal", def, modern));
            BackpackManager.definitions.put(def.getKey(), def);
            return ItemBridge.wrapModern("forestry_backpack:" + id, modern);
        } catch (RuntimeException | LinkageError e) {
            AlleleRegistry.LOG.warn("Legacy Forestry backpack {} could not be made a Forestry backpack ({}); it is a plain item", id, e.toString());
            return new Item();
        }
    }

    /** A legacy definition seen by modern Forestry: legacy name and colours, the legacy item checks as filter. */
    record ModernDefinition(IBackpackDefinition legacy) implements forestry.api.core.backpacks.IBackpackDefinition {
        @Override
        public Component getName(net.minecraft.world.item.ItemStack backpack) {
            String name = legacy.getName(ItemStack.mcc$wrap(backpack));
            return Component.literal(name == null ? legacy.getKey() : name);
        }

        @Override public int getPrimaryColour() { return legacy.getPrimaryColour(); }
        @Override public int getSecondaryColour() { return legacy.getSecondaryColour(); }

        @Override
        public Predicate<net.minecraft.world.item.ItemStack> getFilter() {
            return stack -> !stack.isEmpty() && legacy.isValidItem(ItemStack.mcc$wrap(stack));
        }
    }

    /** Item models for the backpacks (Forestry's own backpack models), and their colours on the client. */
    public static final GeneratedPack.Contributor ASSETS = (type, out) -> {
        if (type != PackType.CLIENT_RESOURCES) return;
        List<Made> made;
        synchronized (Backpacks.class) {
            made = new ArrayList<>(MADE);
        }
        for (Made m : made) {
            JsonObject model = new JsonObject();
            model.addProperty("parent", "forestry:item/backpack/" + m.type() + "_neutral");
            JsonArray overrides = new JsonArray();
            String[] modes = {"locked", "receive", "resupply"};
            for (int i = 0; i < modes.length; i++) {
                JsonObject o = new JsonObject();
                o.addProperty("model", "forestry:item/backpack/" + m.type() + "_" + modes[i]);
                JsonObject pred = new JsonObject();
                pred.addProperty("minecraft:mode", (float) (i + 1));
                o.add("predicate", pred);
                overrides.add(o);
            }
            model.add("overrides", overrides);
            byte[] b = model.toString().getBytes(StandardCharsets.UTF_8);
            out.put("assets/" + m.id().getNamespace() + "/models/item/" + m.id().getPath() + ".json", () -> b);
        }
    };

    /** Forestry tints only its own backpacks: layer 0 takes the primary colour, layer 1 the secondary, as Forestry's backpack item does. */
    public static void registerItemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        if (!ForestryBridge.active()) return;
        List<Made> made;
        synchronized (Backpacks.class) {
            made = new ArrayList<>(MADE);
        }
        for (Made m : made) {
            event.register((stack, tint) -> switch (tint) {
                case 0 -> 0xFF000000 | m.def().getPrimaryColour();
                case 1 -> 0xFF000000 | m.def().getSecondaryColour();
                default -> -1;
            }, m.item());
        }
    }
}
