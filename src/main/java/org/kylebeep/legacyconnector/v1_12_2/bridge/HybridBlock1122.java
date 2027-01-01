package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.IdentityHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.core.crossversion.CrossVersion;
import org.kylebeep.legacyconnector.core.crossversion.Hybrid;

/**
 * The 1.12.2 view of another version's hybrid block ({@link Hybrid}: a 1.12.2 add-on's block that extends a 1.7.10 mod's block), one per
 * block. The add-on's code names, registers and makes item blocks of it as of any 1.12 block; its registration registers the block itself
 * through its own version ({@link Hybrid.Host}), and the view then stands for the block's modern block (states, item blocks, world reads),
 * while a cast to the add-on's class gives the block back.
 */
public final class HybridBlock1122 extends Block implements Hybrid.View, org.kylebeep.legacyconnector.compat.jdk.GameClasses.Subclass {
    private static final Map<net.minecraft.world.level.block.Block, HybridBlock1122> BY_MODERN = new IdentityHashMap<>();
    private final Object hybrid;

    HybridBlock1122(Object hybrid) {
        super(Material.ROCK);
        this.hybrid = hybrid;
        // the parent's release for 1.12.2 named the block in its constructor (Botania's botania:<name>): the add-on reads that name, renames it
        // (Incorporeal moves it to its own namespace) or registers it as it is (Botania Tweaks' override of Botania's block)
        Hybrid.Host host = CrossVersion.hybridHost(hybrid);
        String name = host == null ? null : host.defaultName(hybrid);
        if (name != null) {
            try {
                setRegistryName(new ResourceLocation(name));
            } catch (RuntimeException e) {
                // not a valid name: the add-on names it itself
            }
        }
    }

    @Override
    public Object mcc$hybrid() {
        return hybrid;
    }

    /** The states its parent's 1.12.2 release defined, or null for the one plain state (HybridStates1122). */
    private HybridStates1122.States states;

    @Override
    public void mcc$ready() {
        HybridStates1122.States s = HybridStates1122.of(hybrid);
        if (s == null) return;
        try {
            mcc$replaceBlockState(s.container(this));
            states = s;
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("The 1.12.2 states of {} could not be built: {}", hybrid.getClass().getName(), e.toString());
        }
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getStateFromMeta(int meta) {
        return states == null ? super.getStateFromMeta(meta) : states.fromMeta(this, meta);
    }

    @Override
    public int getMetaFromState(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return states == null ? super.getMetaFromState(state) : states.toMeta(this, state);
    }

    @Override
    public Block setUnlocalizedName(String name) {
        super.setUnlocalizedName(name);
        Hybrid.Host host = CrossVersion.hybridHost(hybrid);
        if (host != null && name != null) host.translationKey(hybrid, name);
        return this;
    }

    /** Registers the block through its own version under {@code name} (the 1.12 registry's); answers whether it was registered. */
    boolean register(ResourceLocation name) {
        Hybrid.Host host = CrossVersion.hybridHost(hybrid);
        if (host == null) return false;
        Object modern = host.register(hybrid, org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(name.getNamespace()), name.getPath());
        if (!(modern instanceof net.minecraft.world.level.block.Block block)) return false;
        mcc$modern = block;
        BlockBridge1122.bindModern(this, block);
        synchronized (BY_MODERN) {
            BY_MODERN.put(block, this);
        }
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").info("1.12.2 block {} ({}) is a {} block: registered through it as {}", name,
                hybrid.getClass().getName(), CrossVersion.kindOf(hybrid.getClass()).family(),
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block));
        return true;
    }

    /** The view standing for a modern block that is a hybrid block's, or null. */
    static HybridBlock1122 ofModern(net.minecraft.world.level.block.Block block) {
        synchronized (BY_MODERN) {
            return BY_MODERN.isEmpty() ? null : BY_MODERN.get(block);
        }
    }

    @Override
    public String toString() {
        return "1.12.2 view of " + hybrid;
    }
}
