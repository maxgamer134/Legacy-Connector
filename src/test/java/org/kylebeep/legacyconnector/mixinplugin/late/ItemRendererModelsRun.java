package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.Map;
import java.util.StringJoiner;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ItemRenderers1165;

/** Makes item renderers as a mod of 1.16.5 and as the game do, and prints which models they have. */
public final class ItemRendererModelsRun {
    private ItemRendererModelsRun() {}

    /** A mod's class whose own fields are not there while the game's constructor runs. */
    private static final class Own extends BlockEntityWithoutLevelRenderer {
        private final String name;

        Own(EntityModelSet models) {
            super(null, models);
            name = "own";
        }

        @Override
        public int hashCode() {
            return name.hashCode();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Own own && name.equals(own.name);
        }
    }

    private static Object field(BlockEntityWithoutLevelRenderer renderer, String name) throws Exception {
        var field = BlockEntityWithoutLevelRenderer.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(renderer);
    }

    private static String models(BlockEntityWithoutLevelRenderer renderer) throws Exception {
        StringJoiner out = new StringJoiner(" ").setEmptyValue("none");
        if (field(renderer, "shieldModel") != null) out.add("shield");
        if (field(renderer, "tridentModel") != null) out.add("trident");
        if (field(renderer, "skullModels") != null) out.add("heads");
        return out.toString();
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        EntityModelSet set = new EntityModelSet();
        set.onResourceManagerReload(null);
        BlockEntityWithoutLevelRenderer old = new Own(new ItemRenderers1165.Models(() -> set)), game = new BlockEntityWithoutLevelRenderer(null, set);
        System.out.println("RENDERER old: " + models(old));
        System.out.println("RENDERER game: " + models(game));
        Object shield = field(old, "shieldModel"), trident = field(old, "tridentModel");
        Map<Object, Object> heads = Map.of();
        ItemRenderers1165.reloaded(set, heads);
        System.out.println("RENDERER old after a load: " + (field(old, "shieldModel") == shield ? "old" : "new") + " shield, "
                + (field(old, "tridentModel") == trident ? "old" : "new") + " trident, " + (field(old, "skullModels") == heads ? "the load's" : "no") + " heads");
        System.out.println("RENDERER game after a load: " + models(game));
        System.out.println("RENDERER old made after a load: " + models(new Own(new ItemRenderers1165.Models(() -> set))));
        System.out.flush();
        System.exit(0);
    }
}
