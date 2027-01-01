var paintRegistry = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var paintLocation = Java.type("net.minecraft.resources.ResourceLocation");
var paintContext = Java.type("org.kylebeep.legacyconnector.v1_7_10.client.RenderContext");
var paintStack = Java.type("legacyconnector.v1_7_10.net.minecraft.item.ItemStack");
var paintForge = Java.type("legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient");
var paintType = Java.type("legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType").INVENTORY;

function paintCheck() {
    var atlas = mc.getModelManager().getAtlas(Java.type("net.minecraft.client.renderer.texture.TextureAtlas").LOCATION_BLOCKS);
    var missing = atlas.getSprite(Java.type("net.minecraft.client.renderer.texture.MissingTextureAtlasSprite").getLocation());
    // the quads of each shape, drawn twice (the block, then Ender IO's pattern over it): bar and post, two posts and a board, two posts and two rails, two halves
    var ids = [["blockpaintedwall", 0, 24], ["blockpaintedwall", 3, 24], ["blockpaintedfencegate", 0, 36], ["blockpaintedfencegate", 7, 36],
        ["blockpaintedfence", 0, 48], ["blockpaintedstair", 0, 24]];
    for (var i = 0; i < ids.length; i++) {
        var id = paintLocation.parse("enderio:" + ids[i][0]);
        if (!paintRegistry.ITEM.containsKey(id)) throw new Error("Missing item " + id);
        var modern = new (Java.type("net.minecraft.world.item.ItemStack"))(paintRegistry.ITEM.get(id));
        modern.set(Java.type("org.kylebeep.legacyconnector.core.data.CompatComponents").legacyMeta(), java.lang.Integer.valueOf(ids[i][1]));
        var legacy = paintStack.mcc$wrap(modern);
        var renderer = paintForge.getItemRenderer(legacy, paintType);
        if (renderer === null) throw new Error("Original item renderer missing for " + id);
        var capture = paintContext.beginCapture();
        try {
            renderer.renderItem(paintType, legacy, Java.to([new (Java.type("legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks"))()], "java.lang.Object[]"));
            if (capture.size() !== ids[i][2]) throw new Error("Quads of " + id + ": " + capture.size() + ", not " + ids[i][2]);
            for (var q = 0; q < capture.size(); q++) {
                var absent = true;
                for (var v = 0; v < 4; v++) {
                    var u = capture.get(q, v, 3), t = capture.get(q, v, 4);
                    if (u < missing.getU0() - 0.000001 || u > missing.getU1() + 0.000001 || t < missing.getV0() - 0.000001 || t > missing.getV1() + 0.000001) absent = false;
                }
                if (absent) throw new Error("Missing-texture quad " + q + " in original item renderer " + id);
            }
            log.info("PAINT168 " + id + " meta=" + legacy.getItemDamage() + " original=" + renderer.getClass().getName() + " quads=" + capture.size());
        } finally {
            Java.type("legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator").mcc$get$instance().mcc$reset();
            paintContext.endCapture();
        }
    }
    return "six original item renderers verified";
}
