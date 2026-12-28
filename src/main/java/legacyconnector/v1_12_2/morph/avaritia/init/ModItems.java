package legacyconnector.v1_12_2.morph.avaritia.init;

import committee.nova.mods.avaritia.init.registry.ModDataComponents;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.morph.avaritia.item.ItemResource;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

public class ModItems {
    public static final ItemStack redstoneSingularity = redstone();

    public static final ItemResource resource = bound();

    // Each subtype as a stack, which is one of the native mod's item.
    public static ItemStack diamond_lattice = resource("diamond_lattice");
    public static ItemStack crystal_matrix_ingot = resource("crystal_matrix_ingot");
    public static ItemStack neutron_pile = resource("neutron_pile");
    public static ItemStack neutron_nugget = resource("neutron_nugget");
    public static ItemStack neutronium_ingot = resource("neutron_ingot");
    public static ItemStack infinity_catalyst = resource("infinity_catalyst");
    public static ItemStack infinity_ingot = resource("infinity_ingot");
    public static ItemStack record_fragment = resource("record_fragment");

    private static ItemResource bound() {
        Map<Integer, net.minecraft.world.item.Item> items = new LinkedHashMap<>();
        for (int meta = 0; meta < ItemResource.mcc$NATIVE.size(); meta++) {
            int subtype = meta;
            BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("avaritia", ItemResource.mcc$NATIVE.get(meta)))
                    .ifPresent(i -> items.put(subtype, i));
        }
        ItemResource item = new ItemResource();
        if (!items.isEmpty()) {
            ItemBridge1122.bindVariants(item, items);
            Registries1122.ITEMS.answer(item.getRegistryName(), item);
        }
        return item;
    }

    /** Empty when the installed native mod has no such item (another release of it). */
    private static ItemStack resource(String name) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("avaritia", name))
                .map(item -> Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item))).orElse(ItemStack.EMPTY);
    }

    private static ItemStack redstone() {
        var stack = committee.nova.mods.avaritia.init.registry.ModItems.singularity.toStack();
        stack.set(ModDataComponents.SINGULARITY_ID, Identifier.fromNamespaceAndPath("avaritia", "redstone"));
        return Stacks1122.fromModern(stack);
    }
}
