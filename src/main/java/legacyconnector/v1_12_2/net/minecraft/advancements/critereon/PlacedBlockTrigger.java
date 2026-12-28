package legacyconnector.v1_12_2.net.minecraft.advancements.critereon;

import legacyconnector.v1_12_2.net.minecraft.advancements.ICriterionTrigger;
import legacyconnector.v1_12_2.net.minecraft.advancements.PlayerAdvancements;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * Vanilla's placed_block trigger. Mods fire it themselves ({@code CriteriaTriggers.PLACED_BLOCK.trigger(...)}); it fires the modern trigger, whose
 * listeners are the modern advancements. Listeners added here are the instances a mod built itself (its own test): the modern trigger's firing asks
 * them ({@link #mcc$nativeTrigger}).
 */
public class PlacedBlockTrigger implements ICriterionTrigger<PlacedBlockTrigger.Instance> {
    private static final ResourceLocation ID = new ResourceLocation("placed_block");
    private final LegacyListeners1122<Instance> mcc$listeners = new LegacyListeners1122<>();

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    public void addListener(PlayerAdvancements playerAdvancementsIn, ICriterionTrigger.Listener<Instance> listener) {
        mcc$listeners.add(playerAdvancementsIn, listener);
    }

    @Override
    public void removeListener(PlayerAdvancements playerAdvancementsIn, ICriterionTrigger.Listener<Instance> listener) {
        mcc$listeners.remove(playerAdvancementsIn, listener);
    }

    @Override
    public void removeAllListeners(PlayerAdvancements playerAdvancementsIn) {
        mcc$listeners.removeAll(playerAdvancementsIn);
    }

    /** The modern trigger fired (a block placed by the player): the legacy listeners' instances are asked as 1.12 asked them. */
    public void mcc$nativeTrigger(net.minecraft.server.level.ServerPlayer player, net.minecraft.core.BlockPos pos, net.minecraft.world.item.ItemStack stack) {
        if (mcc$listeners.isEmpty() || player == null || pos == null) return;
        var level = player.level();
        var state = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(level.getBlockState(pos));
        var legacyPos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ());
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer w ? w : null;
        var item = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
        mcc$listeners.fire(player, instance -> instance.test(state, legacyPos, world, item));
    }

    @Override
    public Instance deserializeInstance(com.google.gson.JsonObject json, com.google.gson.JsonDeserializationContext context) {
        return (Instance) new Instance().mcc$with(json);
    }

    public void trigger(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.item.ItemStack item) {
        var sp = player == null ? null : player.mcc$serverPlayer();
        if (sp == null) return;
        net.minecraft.advancements.CriteriaTriggers.PLACED_BLOCK.trigger(sp, pos.mcc$modern(), org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(item));
    }

    public static class Instance extends AbstractCriterionInstance {
        private legacyconnector.v1_12_2.net.minecraft.block.Block block;
        private java.util.Map<?, ?> properties;
        private LocationPredicate location;
        private ItemPredicate item;

        public Instance() {
            super(ID);
            mcc$with(null);
        }

        /** 1.12's constructor (its conditions, kept as their 1.12 JSON). */
        public Instance(legacyconnector.v1_12_2.net.minecraft.block.Block block, java.util.Map<?, ?> state, LocationPredicate location, ItemPredicate item) {
            super(ID);
            this.block = block;
            this.properties = state;
            this.location = location;
            this.item = item;
            mcc$with(org.kylebeep.legacyconnector.v1_12_2.advancement.LegacyJson1122.obj("block", block, "state", org.kylebeep.legacyconnector.v1_12_2.advancement.LegacyJson1122.state(state), "location", location, "item", item));
        }

        /** 1.12's test: the block, its properties, the place and the item used, each when given. */
        public boolean test(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
                legacyconnector.v1_12_2.net.minecraft.world.WorldServer world, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
            if (!EnterBlockTrigger.Instance.stateMatches(block, properties, state)) return false;
            if (location != null && (world == null || !location.test(world, (float) pos.getX(), (float) pos.getY(), (float) pos.getZ()))) return false;
            return item == null || item.test(stack);
        }
    }
}
