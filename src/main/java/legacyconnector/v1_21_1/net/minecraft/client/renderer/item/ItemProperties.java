package legacyconnector.v1_21_1.net.minecraft.client.renderer.item;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import org.jspecify.annotations.Nullable;

/** The values item models choose their overrides by, as in Minecraft 1.21.1 and older. */
public class ItemProperties {
    private static final Identifier DAMAGED = Identifier.withDefaultNamespace("damaged");
    private static final Identifier DAMAGE = Identifier.withDefaultNamespace("damage");
    private static final ClampedItemPropertyFunction IS_DAMAGED = (stack, level, entity, seed) -> stack.isDamaged() ? 1.0f : 0.0f;
    private static final ClampedItemPropertyFunction HOW_DAMAGED = (stack, level, entity, seed) ->
            Mth.clamp((float) stack.getDamageValue() / (float) stack.getMaxDamage(), 0.0f, 1.0f);
    private static final Map<Identifier, ItemPropertyFunction> GENERIC = new HashMap<>();
    private static final Map<Item, Map<Identifier, ItemPropertyFunction>> OWN = new HashMap<>();

    static {
        registerGeneric(Identifier.withDefaultNamespace("lefthanded"), (stack, level, entity, seed) ->
                entity == null || entity.getMainArm() == HumanoidArm.RIGHT ? 0.0f : 1.0f);
        registerGeneric(Identifier.withDefaultNamespace("cooldown"), (stack, level, entity, seed) ->
                entity instanceof Player player ? player.getCooldowns().getCooldownPercent(stack, 0.0f) : 0.0f);
        registerGeneric(Identifier.withDefaultNamespace("custom_model_data"), (stack, level, entity, seed) -> {
            CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
            Float first = data == null ? null : data.getFloat(0);
            return first == null ? 0.0f : first;
        });
    }

    public static ItemPropertyFunction registerGeneric(Identifier name, ItemPropertyFunction property) {
        GENERIC.put(name, property);
        return property;
    }

    public static void register(Item item, Identifier name, ItemPropertyFunction property) {
        OWN.computeIfAbsent(item, i -> new HashMap<>()).put(name, property);
    }

    @Nullable
    public static ItemPropertyFunction getProperty(ItemStack stack, Identifier name) {
        if (stack.getMaxDamage() > 0) {
            if (name.equals(DAMAGE)) return HOW_DAMAGED;
            if (name.equals(DAMAGED)) return IS_DAMAGED;
        }
        ItemPropertyFunction generic = GENERIC.get(name);
        if (generic != null) return generic;
        Map<Identifier, ItemPropertyFunction> own = OWN.get(stack.getItem());
        return own == null ? null : own.get(name);
    }
}
