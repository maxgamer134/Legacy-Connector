package legacyconnector.v1_21_1.net.neoforged.neoforge.client;

import net.minecraft.client.renderer.rendertype.RenderType;

/** NeoForge's group of render types for one model, as in Minecraft 1.21.1. */
public record RenderTypeGroup(RenderType block, RenderType entity, RenderType entityFabulous) {
    public static final RenderTypeGroup EMPTY = new RenderTypeGroup(null, null, null);

    public RenderTypeGroup {
        if ((block == null) != (entity == null) || (block == null) != (entityFabulous == null)) {
            throw new IllegalArgumentException("The render types of a group are either all null or all set");
        }
    }

    public RenderTypeGroup(RenderType block, RenderType entity) {
        this(block, entity, entity);
    }

    public boolean isEmpty() {
        return block == null;
    }
}
