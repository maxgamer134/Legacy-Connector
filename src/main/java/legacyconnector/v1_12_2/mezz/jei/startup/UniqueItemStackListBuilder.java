package legacyconnector.v1_12_2.mezz.jei.startup;

import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_12_2.mezz.jei.util.Log;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;

/** JEI 4's (1.12.2) list of stacks that holds each subtype once, the first one given. */
public class UniqueItemStackListBuilder {
    private final StackHelper stackHelper;
    private final NonNullList<ItemStack> ingredients = NonNullList.create();
    private final Set<String> uids = new HashSet<>();

    public UniqueItemStackListBuilder(StackHelper stackHelper) {
        this.stackHelper = stackHelper;
    }

    public void add(ItemStack itemStack) {
        if (itemStack == null || itemStack.isEmpty()) return;
        try {
            String uid = stackHelper.getUniqueIdentifierForStack(itemStack);
            // an ore and its deepslate form are one item to 1.12.2 mods, but two to the viewer
            if (uids.add(itemStack.mcc$deepslate ? uid + "#deepslate" : uid)) ingredients.add(itemStack);
        } catch (RuntimeException | LinkageError e) {
            Log.get().error("Failed to get unique identifier for stack.", e);
        }
    }

    public NonNullList<ItemStack> build() {
        return ingredients;
    }
}
