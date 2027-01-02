package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/** Client-side signature changes (kept apart from {@link MiscCompat}: this class links client classes). */
public final class ClientCompat {
    private ClientCompat() {}

    /**
     * 1.20.1's renderer ignored the alpha of item tints; wrap only handlers registered by translated code. A null handler stays null: both
     * versions store it and answer "no tint" (-1) for the item, where a wrapper around it would throw while the item is drawn.
     */
    public static void registerItemColor(net.minecraft.client.color.item.ItemColors colors, net.minecraft.client.color.item.ItemColor handler,
                                         net.minecraft.world.level.ItemLike... items) {
        colors.register(ClientItemTints1201.opaque(handler), items);
    }

    public static void registerItemColor(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event,
                                         net.minecraft.client.color.item.ItemColor handler, net.minecraft.world.level.ItemLike... items) {
        registerItemColor(event.getItemColors(), handler, items);
    }

    /** The profile name of a listed player (the score holder name 1.20.1's {@code PlayerTabOverlay.renderTablistScore} took); "" when not listed. */
    public static String listedPlayerName(java.util.UUID player) {
        net.minecraft.client.multiplayer.PlayerInfo info = listedPlayer(player);
        return info == null ? "" : info.getProfile().getName();
    }

    /** The tab list entry of a player (1.19.2's {@code renderTablistScore} took it; 1.20.1 passes the id); null when not listed. */
    public static net.minecraft.client.multiplayer.PlayerInfo listedPlayer(java.util.UUID player) {
        net.minecraft.client.multiplayer.ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.getPlayerInfo(player);
    }

    private static volatile java.lang.reflect.Field blockColorsField;
    private static volatile java.lang.reflect.Field itemColorsField;

    /**
     * {@code BlockColors.blockColors} as Forge 1.20.1 had it: keyed by the block's delegate ({@code Holder.Reference<Block>}); 1.21.1 keys it by the block.
     * A mod that reads it (through an accessor mixin) to wrap vanilla's grass colours looked up the delegate and got null, and its handler threw while
     * chunks were meshed.
     */
    @SuppressWarnings("unchecked")
    public static java.util.Map<Object, net.minecraft.client.color.block.BlockColor> blockColorsByHolder(net.minecraft.client.color.block.BlockColors colors) {
        try {
            java.lang.reflect.Field f = blockColorsField;
            if (f == null) {
                f = net.minecraft.client.color.block.BlockColors.class.getDeclaredField("blockColors");
                f.setAccessible(true);
                blockColorsField = f;
            }
            return new HolderKeyedMap<>((java.util.Map<net.minecraft.world.level.block.Block, net.minecraft.client.color.block.BlockColor>) f.get(colors),
                    net.minecraft.world.level.block.Block::builtInRegistryHolder);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BlockColors.blockColors", e);
        }
    }

    /** {@code ItemColors.itemColors} as Forge 1.20.1 had it, keyed by the item's delegate (see {@link #blockColorsByHolder}). */
    public static java.util.Map<Object, net.minecraft.client.color.item.ItemColor> itemColorsByHolder(net.minecraft.client.color.item.ItemColors colors) {
        return new HolderKeyedMap<>(ClientItemTints1201.asWritten(itemColors(colors)), net.minecraft.world.item.Item::builtInRegistryHolder);
    }

    /** The game's own map. */
    @SuppressWarnings("unchecked")
    static java.util.Map<net.minecraft.world.item.Item, net.minecraft.client.color.item.ItemColor> itemColors(net.minecraft.client.color.item.ItemColors colors) {
        try {
            java.lang.reflect.Field f = itemColorsField;
            if (f == null) {
                f = net.minecraft.client.color.item.ItemColors.class.getDeclaredField("itemColors");
                f.setAccessible(true);
                itemColorsField = f;
            }
            return (java.util.Map<net.minecraft.world.item.Item, net.minecraft.client.color.item.ItemColor>) f.get(colors);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("ItemColors.itemColors", e);
        }
    }

    /**
     * The static {@code HttpTexture.processLegacySkin(NativeImage)} of 1.16 (a 64x32 or 64x64 skin image to the 64x64 layout, or null and closed when the
     * size is wrong), an instance method in 1.21.1 that reads its texture only for the warning's address: a mod's static invoker of it calls this,
     * which runs 1.21.1's own method on a texture that is never loaded.
     */
    public static com.mojang.blaze3d.platform.NativeImage processLegacySkin(com.mojang.blaze3d.platform.NativeImage image) {
        var texture = new net.minecraft.client.renderer.texture.HttpTexture(null, "a legacy mod's skin image",
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("missingno"), true, null);
        return ((org.kylebeep.legacyconnector.mixin.HttpTextureLegacySkinAccess) texture).legacyconnector$processLegacySkin(image);
    }

    /**
     * 1.20.1's {@code PoseStack.scale} with unequal factors also multiplied the normal matrix by the cube root of their product; 1.21.1 only divides by them
     * and normalises in its own vertex code. A mod that transforms normals with {@code pose.normal()} itself got them short by that root: dimmed.
     */
    public static void scale(PoseStack stack, float x, float y, float z) {
        stack.scale(x, y, z);
        if (Math.abs(x) == Math.abs(y) && Math.abs(y) == Math.abs(z)) return; // equal sizes: 1.21.1 keeps the length (1.20.1 too, unless one was negative)
        float root = (float) Math.cbrt(Math.abs(x * y * z)); // of the size: 1.20.1's figure for a negative product was garbage that clamped
        if (root > 0.0F && Float.isFinite(root)) stack.last().normal().scale(root);
    }

    /** {@code Minecraft.getFrameTime()}: the partial tick of this frame. */
    public static float getFrameTime(Minecraft mc) {
        return mc.getTimer().getGameTimeDeltaPartialTick(false);
    }

    public static float getDeltaFrameTime(Minecraft mc) {
        return mc.getTimer().getRealtimeDeltaTicks();
    }

    public static float getPartialTick(Minecraft mc) {
        return mc.getTimer().getGameTimeDeltaPartialTick(false);
    }

    /** 1.20.1 color arguments (floats) to the packed ARGB int of 1.21.1. */
    public static int packColor(float r, float g, float b, float a) {
        return net.minecraft.util.FastColor.ARGB32.colorFromFloat(a, r, g, b);
    }

    public static float colorR(int argb) {
        return net.minecraft.util.FastColor.ARGB32.red(argb) / 255.0F;
    }

    public static float colorG(int argb) {
        return net.minecraft.util.FastColor.ARGB32.green(argb) / 255.0F;
    }

    public static float colorB(int argb) {
        return net.minecraft.util.FastColor.ARGB32.blue(argb) / 255.0F;
    }

    public static float colorA(int argb) {
        return net.minecraft.util.FastColor.ARGB32.alpha(argb) / 255.0F;
    }

    public static void renderPart(net.minecraft.client.model.geom.ModelPart part, PoseStack ps, com.mojang.blaze3d.vertex.VertexConsumer vc, int light, int overlay,
                                  float r, float g, float b, float a) {
        part.render(ps, vc, light, overlay, packColor(r, g, b, a));
    }

    public static void renderToBuffer(net.minecraft.client.model.Model model, PoseStack ps, com.mojang.blaze3d.vertex.VertexConsumer vc, int light, int overlay,
                                      float r, float g, float b, float a) {
        model.renderToBuffer(ps, vc, light, overlay, packColor(r, g, b, a));
    }

    /**
     * {@code EditBox.tick()}: the cursor blink uses the clock now, so a plain edit box has nothing to do; a mod's box that overrides it (suggestions,
     * its own counters) ticks as its screen asks. The override's own {@code super.tick()} lands here too and is answered as the base class: nothing.
     */
    public static void editBoxTick(net.minecraft.client.gui.components.EditBox box) {
        if (box instanceof LegacyTickingEditBox ticking && !SuperCalls.pending(box, "tick()V")) ticking.tick();
    }

    /**
     * {@code ChatScreen.handleChatInput(message, addToRecentChat)}: 1.21.1's sends the message the same way and returns nothing; Forge 1.20.1's answered
     * whether the chat screen was still open afterwards (a command that opened another screen keeps it).
     */
    public static boolean handleChatInput(net.minecraft.client.gui.screens.ChatScreen screen, String message, boolean addToRecentChat) {
        screen.handleChatInput(message, addToRecentChat);
        return net.minecraft.client.Minecraft.getInstance().screen == screen;
    }

    /** {@code ColorableAgeableListModel.setColor(r, g, b)} (a wolf model's tint, darker while wet): 1.21.1 takes one packed opaque colour. */
    public static void modelColor(net.minecraft.client.model.ColorableAgeableListModel<?> model, float r, float g, float b) {
        model.setColor(net.minecraft.util.FastColor.ARGB32.colorFromFloat(1.0F, r, g, b));
    }

    /** {@code ColorableHierarchicalModel.setColor(r, g, b)} (the tadpole's and tropical fish's kind of model), as {@link #modelColor}. */
    public static void hierarchicalModelColor(net.minecraft.client.model.ColorableHierarchicalModel<?> model, float r, float g, float b) {
        model.setColor(net.minecraft.util.FastColor.ARGB32.colorFromFloat(1.0F, r, g, b));
    }

    private static java.lang.reflect.Method pingInfo;
    private static boolean pingInfoFailed;

    /**
     * A mod's own call of Forge 1.20.1's {@code ForgeHooksClient.drawForgePingInfo} (its own server list): the put-back method
     * ({@code ClientHooksPingInfoLegacy1201Mixin}, private static), so other mods' hooks of it draw; NeoForge itself draws nothing there.
     */
    public static void drawForgePingInfo(net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen screen, net.minecraft.client.multiplayer.ServerData server,
            net.minecraft.client.gui.GuiGraphics graphics, int x, int y, int width, int relativeMouseX, int relativeMouseY) {
        if (pingInfoFailed) return;
        try {
            java.lang.reflect.Method m = pingInfo;
            if (m == null) {
                m = net.neoforged.neoforge.client.ClientHooks.class.getDeclaredMethod("drawForgePingInfo", net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class,
                        net.minecraft.client.multiplayer.ServerData.class, net.minecraft.client.gui.GuiGraphics.class, int.class, int.class, int.class, int.class, int.class);
                m.setAccessible(true);
                pingInfo = m;
            }
            m.invoke(null, screen, server, graphics, x, y, width, relativeMouseX, relativeMouseY);
        } catch (ReflectiveOperationException | RuntimeException e) {
            pingInfoFailed = true;
        }
    }

    /** The same call made on a {@code WolfModel} (the helper's receiver is the call's owner). */
    public static void wolfModelColor(net.minecraft.client.model.WolfModel<?> model, float r, float g, float b) {
        modelColor(model, r, g, b);
    }

    /**
     * {@code DownloadedPackSource.getDownloadHeaders()} (static in 1.20.1): the headers a server resource pack download is made with. 1.21.1 builds
     * the same map inside its downloader (private); this is that map for the signed-in user and the running version.
     */
    public static java.util.Map<String, String> downloadHeaders() {
        net.minecraft.WorldVersion version = net.minecraft.SharedConstants.getCurrentVersion();
        net.minecraft.client.User user = net.minecraft.client.Minecraft.getInstance().getUser();
        return java.util.Map.of(
                "X-Minecraft-Username", user.getName(),
                "X-Minecraft-UUID", com.mojang.util.UndashedUuid.toString(user.getProfileId()),
                "X-Minecraft-Version", version.getName(),
                "X-Minecraft-Version-ID", version.getId(),
                "X-Minecraft-Pack-Format", String.valueOf(version.getPackVersion(net.minecraft.server.packs.PackType.CLIENT_RESOURCES)),
                "User-Agent", "Minecraft Java/" + version.getName());
    }

    public static float getU(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, double u) {
        return sprite.getU((float) (u / 16.0));
    }

    public static float getV(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, double v) {
        return sprite.getV((float) (v / 16.0));
    }

    /** {@code TextureAtlasSprite.getUOffset(float)}: the counterpart of {@link #getU}; 1.20.1 answered in sprite pixels (0..16), 1.21.1 in 0..1. */
    public static float getUOffset(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, float u) {
        return sprite.getUOffset(u) * 16.0f;
    }

    /** {@code TextureAtlasSprite.getVOffset(float)}: see {@link #getUOffset}. */
    public static float getVOffset(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, float v) {
        return sprite.getVOffset(v) * 16.0f;
    }

    /** {@code MultiBufferSource.immediate(BufferBuilder)}: the fixed builder is a byte buffer now (the old builder object only supplied memory). */
    public static net.minecraft.client.renderer.MultiBufferSource.BufferSource immediate(CompatBufferBuilder ignored) {
        return net.minecraft.client.renderer.MultiBufferSource.immediate(new CollectedBuffer(256));
    }

    /**
     * {@code MultiBufferSource.immediateWithBuffers(Map, BufferBuilder)}: each render type of the map keeps a buffer of its own, in the map's order, as in
     * 1.20.1. A mod may hold the consumer of such a type while it asks for others (a label's background, then its text, then the next background), and the
     * batches are drawn in that order. The builders' own memory is used, as it was then.
     */
    public static net.minecraft.client.renderer.MultiBufferSource.BufferSource immediateWithBuffers(
            java.util.Map<net.minecraft.client.renderer.RenderType, CompatBufferBuilder> layers, CompatBufferBuilder fallback) {
        java.util.SequencedMap<net.minecraft.client.renderer.RenderType, com.mojang.blaze3d.vertex.ByteBufferBuilder> fixed = new java.util.LinkedHashMap<>();
        layers.forEach((type, builder) -> fixed.put(type, memory(builder, type.bufferSize())));
        return net.minecraft.client.renderer.MultiBufferSource.immediateWithBuffers(fixed, memory(fallback, 256));
    }

    /** The builder's own memory; new memory for one that has none (the tesselator's). */
    private static com.mojang.blaze3d.vertex.ByteBufferBuilder memory(CompatBufferBuilder builder, int size) {
        com.mojang.blaze3d.vertex.ByteBufferBuilder own = builder == null ? null : builder.memory();
        return own != null ? own : new CollectedBuffer(size);
    }

    /** {@code DefaultPlayerSkin.getDefaultSkin(UUID)}: the skin texture of the default skin for that id. */
    public static net.minecraft.resources.ResourceLocation getDefaultSkin(java.util.UUID id) {
        return net.minecraft.client.resources.DefaultPlayerSkin.get(id).texture();
    }

    /** {@code new DefaultPlayerSkin.SkinType(texture, model)}: the record is {@code PlayerSkin} now; the default skins have no url, cape or elytra and count as secure. */
    public static net.minecraft.client.resources.PlayerSkin newDefaultSkin(net.minecraft.resources.ResourceLocation texture,
            net.minecraft.client.resources.PlayerSkin.Model model) {
        return new net.minecraft.client.resources.PlayerSkin(texture, null, null, null, model, true);
    }

    private static volatile ModelViewStack modelView;

    /**
     * {@code RenderSystem.getModelViewStack()} returned a {@code PoseStack}; 1.21.1 has a JOML {@code Matrix4fStack}. The returned PoseStack mirrors push, pop and
     * transforms onto it (the stack itself stays the single source of the shader's model-view matrix).
     */
    public static PoseStack getModelViewStack() {
        ModelViewStack s = modelView;
        if (s == null) modelView = s = new ModelViewStack(com.mojang.blaze3d.systems.RenderSystem.getModelViewStack());
        s.sync();
        return s;
    }

    /** A pose stack class that answers {@code mulPose(Matrix4f)} itself: a mod's override of {@code mulPoseMatrix} has that name now ({@code mc-overrides.tsv}). */
    private static final ClassValue<Boolean> OWN_MATRIX = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("mulPose", Matrix4f.class).getDeclaringClass() != PoseStack.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };

    /**
     * 1.20.1 {@code PoseStack.mulPoseMatrix(matrix)}, answered by the stack itself where it is a mod's own or the view of the model view stack; else
     * {@link #superMulPoseMatrix}.
     */
    public static void mulPoseMatrix(PoseStack stack, Matrix4f matrix) {
        if (stack instanceof ModelViewStack view) view.mulPoseMatrix(matrix);
        else if (stack.getClass() != PoseStack.class && OWN_MATRIX.get(stack.getClass())) stack.mulPose(matrix);
        else superMulPoseMatrix(stack, matrix);
    }

    /**
     * What the call did, also as {@code super.mulPoseMatrix(matrix)} in a mod's own pose stack. 1.20.1 multiplied the pose and left the normal matrix alone.
     * 1.21.1's {@code mulPose(Matrix4f)} rebuilds it, and for a scaling one over 30 the normals of a mod that multiplies {@code pose.normal()} itself came
     * out a thirtieth long: unlit. The new direction stays (the 1.21.1 inventory lights are mirrored to match it): what the matrix turns and mirrors is put
     * on the normal matrix there was, its sizes are not. A size for each axis, so unequal ones count too; a matrix that turns first and then scales
     * unequally keeps the length along the axes only. A flattening one has no direction to give and leaves the normals alone.
     */
    public static void superMulPoseMatrix(PoseStack stack, Matrix4f matrix) {
        PoseStack.Pose top = stack.last(); // once: the model view stack takes an edit of its top matrix in when asked again
        org.joml.Matrix3f before = new org.joml.Matrix3f(top.normal());
        if (stack.getClass() == PoseStack.class) stack.mulPose(matrix); // the game's own, which also notes that normals want measuring
        else top.pose().mul(matrix);
        org.joml.Matrix3f turn = new org.joml.Matrix3f(matrix).invert().transpose();
        org.joml.Vector3f column = new org.joml.Vector3f();
        float x = turn.getColumn(0, column).length();
        float y = turn.getColumn(1, column).length();
        float z = turn.getColumn(2, column).length();
        boolean usable = x > 0.0F && y > 0.0F && z > 0.0F && Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z);
        top.normal().set(usable ? before.mul(turn.scale(1.0F / x, 1.0F / y, 1.0F / z)) : before);
    }

    /** {@code RenderSystem.applyModelViewMatrix()}: first what a mod wrote into the returned stack's top matrix itself (1.20.1's was the real one). */
    public static void applyModelViewMatrix() {
        ModelViewStack s = modelView;
        if (s != null) s.flush();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
    }

    /**
     * Before the game takes the model view ({@code GuiHoldRenderSystemMixin}): 1.20.1 had one stack for it and the mods, so an edit a mod left in the matrix
     * counts for the game's own drawing too, and a stack a mod keeps shows where the game is now. Nothing is done until a mod has asked for the stack.
     */
    public static void settleModelView() {
        ModelViewStack s = modelView;
        if (s != null && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) s.settle();
    }

    private static final class ModelViewStack extends PoseStack {
        private final org.joml.Matrix4fStack target;
        private int depth;
        /** The real matrix and the top one as this class last left them: a different top was written by the mod ({@code last().pose().identity()}). */
        private final Matrix4f seen = new Matrix4f();

        ModelViewStack(org.joml.Matrix4fStack target) {
            this.target = target;
        }

        /**
         * Writes the mod's own edit of the top matrix through; true when there was one. Only while the real matrix is still the one the mod was given: once
         * the game has moved or popped it, the edit belongs to a level that is gone and is forgotten.
         */
        private boolean flush() {
            Matrix4f top = top();
            if (top.equals(seen)) return false;
            if (!seen.equals(target)) {
                mark();
                return false;
            }
            target.set(top);
            seen.set(top);
            return true;
        }

        /** The top matrix becomes the real one, which game code may have moved since. */
        private void mark() {
            seen.set(top().set(target));
        }

        private void sync() {
            if (!flush()) mark();
        }

        void settle() {
            sync();
        }

        private Matrix4f top() {
            return super.last().pose();
        }

        /** Asked of a stack the mod kept while the game went on (from the level to the interface): its top is the game's now, as when both had one stack. */
        @Override
        public Pose last() {
            sync();
            return super.last();
        }

        @Override
        public void pushPose() {
            flush();
            super.pushPose();
            target.pushMatrix();
            depth++;
            mark();
        }

        @Override
        public void popPose() {
            if (depth <= 0) return;
            depth--;
            super.popPose();
            target.popMatrix();
            mark();
        }

        @Override
        public void translate(double x, double y, double z) {
            // 1.21.1's PoseStack.translate(double...) calls translate(float...), whose override below mirrors it: mirroring here too moved the
            // model-view matrix twice (a screen centred through the model-view stack drew at twice its offset)
            translate((float) x, (float) y, (float) z);
        }

        @Override
        public void translate(float x, float y, float z) {
            flush();
            super.translate(x, y, z);
            target.translate(x, y, z);
            mark();
        }

        @Override
        public void scale(float x, float y, float z) {
            flush();
            super.scale(x, y, z);
            target.scale(x, y, z);
            mark();
        }

        @Override
        public void mulPose(org.joml.Quaternionf q) {
            flush();
            super.mulPose(q);
            target.rotate(q);
            mark();
        }

        @Override
        public void mulPose(Matrix4f m) {
            flush();
            super.mulPose(m);
            target.mul(m);
            mark();
        }

        void mulPoseMatrix(Matrix4f m) {
            flush();
            superMulPoseMatrix(this, m);
            target.mul(m);
            mark();
        }

        @Override
        public void rotateAround(org.joml.Quaternionf q, float x, float y, float z) {
            flush();
            super.rotateAround(q, x, y, z);
            target.rotateAround(q, x, y, z);
            mark();
        }

        @Override
        public void setIdentity() {
            flush();
            super.setIdentity();
            target.identity();
            mark();
        }
    }

    /** The pose 1.20.1 handed a dimension's sky and cloud drawing, without the part RenderSystem holds (the clouds: {@link LevelPose1201}). */
    public static PoseStack poseFromModelView(Matrix4f modelView) {
        return LevelPose1201.pose(modelView);
    }

    /** 1.20.1 {@code LevelRenderer.renderChunkLayer}: it gave the shader the top pose of the stack as model view matrix, which 1.21.1 takes itself. */
    public static void renderChunkLayer(net.minecraft.client.renderer.LevelRenderer renderer, net.minecraft.client.renderer.RenderType type, PoseStack pose,
            double x, double y, double z, Matrix4f projection) {
        renderer.renderSectionLayer(type, x, y, z, pose.last().pose(), projection);
    }

    /** Per class: the {@code renderBackground(GuiGraphics)} a mod's screen class declares (a menu that fades its background in), or empty. */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_BACKGROUND = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            var own = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "renderBackground", void.class, net.minecraft.client.gui.GuiGraphics.class);
            return own == null ? java.util.Optional.empty() : java.util.Optional.of(own.handle());
        }
    };

    /** {@code screen.renderBackground(GuiGraphics)}, called on a type above the screen's own class: the screen's own method, else the game's. */
    public static void renderBackground(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.gui.GuiGraphics graphics) {
        var own = OWN_BACKGROUND.get(screen.getClass());
        if (own.isEmpty()) background(screen, graphics);
        else OwnMethods1201.invoke(own.get(), screen, graphics);
    }

    /**
     * Where one of 1.20.1's own screens (a confirm screen, a container window...) called {@code renderBackground(graphics)} from its render, so that
     * a subclass's override ran: runs the screen's own method and answers true. False when there is none, and while the background is drawn because
     * that method asked the game for it (its super call).
     */
    public static boolean ownOldBackground(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.gui.GuiGraphics graphics) {
        if (DRAWING_NOW.get()) return false;
        // the pause screen without its menu (F3+Esc) did not ask
        if (screen instanceof net.minecraft.client.gui.screens.PauseScreen pause && !pause.showsPauseMenu()) return false;
        var own = OWN_BACKGROUND.get(screen.getClass());
        // a screen of 1.19.2 or older overrides the PoseStack shapes
        if (own.isEmpty()) {
            if (!org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.ownOldBackground(screen, graphics)) return false;
        } else {
            OwnMethods1201.invoke(own.get(), screen, graphics);
        }
        if (book(screen)) {
            graphics.blit(net.minecraft.client.gui.screens.inventory.BookViewScreen.BOOK_LOCATION, (screen.width - 192) / 2, 2, 0, 0, 192, 192);
        }
        return true;
    }

    /** The two book screens draw their page as part of 1.21.1's background; 1.20.1's render drew it after the background. */
    private static boolean book(net.minecraft.client.gui.screens.Screen screen) {
        return screen instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen || screen instanceof net.minecraft.client.gui.screens.inventory.BookEditScreen;
    }

    /** {@code super.renderBackground(GuiGraphics)}: 1.21.1's screens draw their background themselves before {@code render}. */
    public static void background(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.gui.GuiGraphics graphics) {
        if (book(screen)) {
            screen.renderTransparentBackground(graphics);
            return;
        }
        if (gated(screen.getClass())) {
            // 1.20.1 drew the background right here: a mod that draws its panel after this call and then calls super.render (which only drew the widgets)
            // would get 1.21.1's blur laid over its own panel if the background came at the start of Screen.render instead
            Minecraft mc = Minecraft.getInstance();
            DRAWING_NOW.set(Boolean.TRUE);
            try {
                screen.renderBackground(graphics, 0, 0, mc.getTimer().getGameTimeDeltaPartialTick(false));
            } finally {
                DRAWING_NOW.set(Boolean.FALSE);
            }
            return;
        }
        BACKGROUND_REQUESTED.put(screen, Boolean.TRUE);
    }

    private static final ThreadLocal<Boolean> DRAWING_NOW = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Whether the screen's background is drawn now because the screen asked for it (the container screens' gate, {@code addContainerBackgroundGate}). */
    public static boolean backgroundDrawingNow() {
        return DRAWING_NOW.get();
    }

    /** Whether a mod class between the screen and {@code Screen} carries the background gate (a direct Screen subclass, see {@code addScreenBackgroundGate}). */
    private static boolean gated(Class<?> type) {
        return GATED.computeIfAbsent(type, t -> {
            for (Class<?> k = t; k != null && k != net.minecraft.client.gui.screens.Screen.class; k = k.getSuperclass()) {
                if (k.getName().startsWith("net.minecraft.")) return false;
                try {
                    k.getDeclaredMethod("renderBackground", net.minecraft.client.gui.GuiGraphics.class, int.class, int.class, float.class);
                    return true;
                } catch (NoSuchMethodException e) {
                    // keep walking up
                }
            }
            return false;
        });
    }

    private static final java.util.Map<Class<?>, Boolean> GATED = new java.util.concurrent.ConcurrentHashMap<>();

    private static final java.util.Map<net.minecraft.client.gui.screens.Screen, Boolean> BACKGROUND_REQUESTED =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Whether the screen asked for its background this frame (see {@code Mc1201Migration.addScreenBackgroundGate}); the request is used up. */
    public static boolean backgroundRequested(net.minecraft.client.gui.screens.Screen screen) {
        return DRAWING_NOW.get() || BACKGROUND_REQUESTED.remove(screen) != null;
    }

    public static net.minecraft.resources.ResourceLocation skinTexture(net.minecraft.client.player.AbstractClientPlayer player) {
        return player.getSkin().texture();
    }

    /** {@code ItemProperties.register} with a clamped function, closed in 1.21.1: the open form takes it as it is. */
    public static void registerItemProperty(net.minecraft.world.item.Item item, net.minecraft.resources.ResourceLocation id,
            net.minecraft.client.renderer.item.ClampedItemPropertyFunction function) {
        net.minecraft.client.renderer.item.ItemProperties.register(item, id, (net.minecraft.client.renderer.item.ItemPropertyFunction) function);
    }

    public static net.minecraft.client.renderer.item.ItemPropertyFunction itemProperty(net.minecraft.world.item.Item item, net.minecraft.resources.ResourceLocation name) {
        return net.minecraft.client.renderer.item.ItemProperties.getProperty(item.getDefaultInstance(), name);
    }

    /** {@code ArmPose.create(name, twoHanded, transformer)}: the declared arm pose with the mod's transformer (see {@link EnumBind}). */
    public static net.minecraft.client.model.HumanoidModel.ArmPose createArmPose(String name, boolean twoHanded, net.neoforged.neoforge.client.IArmPoseTransformer transformer) {
        net.minecraft.client.model.HumanoidModel.ArmPose declared = EnumBind.declared(net.minecraft.client.model.HumanoidModel.ArmPose.class, name);
        if (declared != null) {
            EnumBind.set(declared, "twoHanded", twoHanded);
            EnumBind.set(declared, "forgeArmPose", transformer);
            return declared;
        }
        return EnumBind.undeclared(net.minecraft.client.model.HumanoidModel.ArmPose.class, name,
                twoHanded ? net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD : net.minecraft.client.model.HumanoidModel.ArmPose.ITEM);
    }

    public static com.mojang.blaze3d.platform.Window guiEventWindow(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre event) {
        return Minecraft.getInstance().getWindow();
    }

    /** {@code ParticleEngine.register(type, provider)}: left out for a side-by-side copy beside its native build ({@code ForgeApiTailClient1201.copyFactory}). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerParticle(net.minecraft.client.particle.ParticleEngine engine, net.minecraft.core.particles.ParticleType type,
            net.minecraft.client.particle.ParticleProvider provider) {
        if (!legacyconnector.v1_20_1.ForgeApiTailClient1201.copyFactory(provider, "particle provider")) engine.register(type, provider);
    }

    /** {@code ParticleEngine.register(type, sprite)}, as above. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerParticle(net.minecraft.client.particle.ParticleEngine engine, net.minecraft.core.particles.ParticleType type,
            net.minecraft.client.particle.ParticleProvider.Sprite sprite) {
        if (!legacyconnector.v1_20_1.ForgeApiTailClient1201.copyFactory(sprite, "particle provider")) engine.register(type, sprite);
    }

    /** {@code ParticleEngine.register(type, registration)}, as above. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerParticle(net.minecraft.client.particle.ParticleEngine engine, net.minecraft.core.particles.ParticleType type,
            net.minecraft.client.particle.ParticleEngine.SpriteParticleRegistration registration) {
        if (!legacyconnector.v1_20_1.ForgeApiTailClient1201.copyFactory(registration, "particle provider")) engine.register(type, registration);
    }

    private static java.lang.reflect.Method menuRegister;

    /** {@code MenuScreens.register(type, constructor)}: private in 1.21.1 (NeoForge's {@code RegisterMenuScreensEvent} is the public way); called through reflection. */
    @SuppressWarnings("rawtypes")
    public static void registerMenuScreen(net.minecraft.world.inventory.MenuType type, net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor constructor) {
        if (legacyconnector.v1_20_1.ForgeApiTailClient1201.copyFactory(constructor, "menu screen")) return;   // the native build's screen stays
        try {
            if (menuRegister == null) {
                menuRegister = net.minecraft.client.gui.screens.MenuScreens.class.getDeclaredMethod("register", net.minecraft.world.inventory.MenuType.class,
                        net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor.class);
                menuRegister.setAccessible(true);
            }
            menuRegister.invoke(null, type, constructor);
        } catch (java.lang.reflect.InvocationTargetException e) {
            // a mod's client setup that runs twice (its handler reached through two mod containers) registers the same screen again: the first one stays
            if (e.getCause() instanceof IllegalStateException dup && String.valueOf(dup.getMessage()).startsWith("Duplicate registration")) return;
            throw new IllegalStateException("MenuScreens.register failed", e);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("MenuScreens.register failed", e);
        }
    }

    /** {@code EntityRenderersEvent.AddLayers.getSkin(String)} named the player model "default" or "slim"; 1.21.1 takes {@code PlayerSkin.Model}. */
    public static net.minecraft.client.resources.PlayerSkin.Model skinModel(String name) {
        return "slim".equals(name) ? net.minecraft.client.resources.PlayerSkin.Model.SLIM : net.minecraft.client.resources.PlayerSkin.Model.WIDE;
    }

    /** {@code EntityRenderersEvent.AddLayers.getSkin("default" | "slim")}: the player renderer of that model. */
    @SuppressWarnings("unchecked")
    public static net.minecraft.client.renderer.entity.LivingEntityRenderer getSkin(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event, String name) {
        if (!"default".equals(name) && !"slim".equals(name)) {
            // a name a 1.20.1 mod's own mixin added to the player renderers (createPlayerRenderers was keyed by name): that renderer
            Object r = NamedPlayerRenderers.all().get(name);
            if (r instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> living) return living;
        }
        return (net.minecraft.client.renderer.entity.LivingEntityRenderer) event.getSkin(skinModel(name));
    }

    /** A player renderer key in 1.20.1's terms: the model's name, or the name itself when a mod added it by name. */
    static String skinName(Object key) {
        if (key instanceof String name) return name;
        return key == net.minecraft.client.resources.PlayerSkin.Model.SLIM ? "slim" : "default";
    }

    /** {@code EntityRenderDispatcher.getSkinMap()}: keyed by the model names "default" and "slim" in 1.20.1, by {@code PlayerSkin.Model} in 1.21.1 (a mod's lambda cast the key to String, #320). */
    @SuppressWarnings("unchecked")
    public static java.util.Map<String, net.minecraft.client.renderer.entity.EntityRenderer<? extends net.minecraft.world.entity.player.Player>> getSkinMap(net.minecraft.client.renderer.entity.EntityRenderDispatcher dispatcher) {
        // before the first resource reload built the player renderers (a 1.16 mod adding its layers in a setup event): stand-ins that keep them
        if (dispatcher.getSkinMap().isEmpty()) return PendingSkinRenderersClient.skinMap();
        java.util.Map<String, net.minecraft.client.renderer.entity.EntityRenderer<? extends net.minecraft.world.entity.player.Player>> out = new java.util.LinkedHashMap<>();
        for (var e : dispatcher.getSkinMap().entrySet()) out.put(skinName(e.getKey()), e.getValue());
        NamedPlayerRenderers.all().forEach((name, r) -> out.put(name, (net.minecraft.client.renderer.entity.EntityRenderer<? extends net.minecraft.world.entity.player.Player>) r));
        return out;
    }

    /** {@code AddLayers.getSkins()} as it is in 1.21.1 (the models), for code that was adapted to read them. */
    public static java.util.Set<net.minecraft.client.resources.PlayerSkin.Model> getSkinModels(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
        return event.getSkins();
    }

    /**
     * {@code EntityRenderersEvent.AddLayers.getSkins()}: the skin names ("default", "slim") of 1.20.1 are {@code PlayerSkin.Model} values now. Names
     * a translated mod's own mixin added to the player renderers stay names (the cast to Model threw for them, and the mod's AddLayers handler stopped).
     */
    public static java.util.Set<String> getSkins(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
        return skinNames(event.getSkins());
    }

    static java.util.Set<String> skinNames(java.util.Set<?> models) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (Object key : models) out.add(skinName(key));
        out.addAll(NamedPlayerRenderers.all().keySet());
        return out;
    }

    /** {@code Options.renderDebug} (F3 overlay shown): the debug overlay keeps the flag now. */
    public static boolean getRenderDebug(net.minecraft.client.Options options) {
        return org.kylebeep.legacyconnector.core.client.DebugScreen.shown();
    }

    public static void setRenderDebug(net.minecraft.client.Options options, boolean show) {
        org.kylebeep.legacyconnector.core.client.DebugScreen.show(show);
    }

    // ---- AbstractSelectionList: the x0/x1/y0/y1 bounds are the widget's position and size now (ListEdges1201)

    public static int listX0(net.minecraft.client.gui.components.AbstractSelectionList<?> list) { return ListEdges1201.left((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list); }

    public static int listX1(net.minecraft.client.gui.components.AbstractSelectionList<?> list) { return ListEdges1201.right((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list); }

    public static int listY0(net.minecraft.client.gui.components.AbstractSelectionList<?> list) { return ListEdges1201.top((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list); }

    public static int listY1(net.minecraft.client.gui.components.AbstractSelectionList<?> list) { return ListEdges1201.bottom((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list); }

    /**
     * {@code AbstractSelectionList.width} and {@code height} (1.14.4 to 1.20.1): what the constructor or {@code updateSize} was given, the screen's height
     * included; x0, x1, y0 and y1 bounded the list. 1.21.1's fields of these names are the list's own size.
     */
    public static int listWidth(net.minecraft.client.gui.components.AbstractSelectionList<?> list) { return ((LegacyListLook) list).legacyconnector$oldWidth(); }

    public static int listScreenHeight(net.minecraft.client.gui.components.AbstractSelectionList<?> list) { return ((LegacyListLook) list).legacyconnector$oldHeight(); }

    /** Written: the edges stayed where they were. A list no old code sized takes it as its own width. */
    public static void setListWidth(net.minecraft.client.gui.components.AbstractSelectionList<?> list, int width) {
        LegacyListLook look = (LegacyListLook) list;
        if (look.legacyconnector$hasOldSize()) look.legacyconnector$size(width, look.legacyconnector$oldHeight());
        else ((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list).legacyconnector$placeWidth(width);
    }

    public static void setListScreenHeight(net.minecraft.client.gui.components.AbstractSelectionList<?> list, int height) {
        LegacyListLook look = (LegacyListLook) list;
        if (look.legacyconnector$hasOldSize()) look.legacyconnector$size(look.legacyconnector$oldWidth(), height);
        else ((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list).legacyconnector$placeHeight(height);
    }

    public static void setListX0(net.minecraft.client.gui.components.AbstractSelectionList<?> list, int x0) { ListEdges1201.left((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list, x0); }

    public static void setListX1(net.minecraft.client.gui.components.AbstractSelectionList<?> list, int x1) { ListEdges1201.right((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list, x1); }

    public static void setListY0(net.minecraft.client.gui.components.AbstractSelectionList<?> list, int y0) { ListEdges1201.top((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list, y0); }

    public static void setListY1(net.minecraft.client.gui.components.AbstractSelectionList<?> list, int y1) { ListEdges1201.bottom((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list, y1); }

    /** {@code SpriteSources.register(String, Codec)} accepted namespaced IDs in 1.20.1. */
    public static <S extends net.minecraft.client.renderer.texture.atlas.SpriteSource>
            net.minecraft.client.renderer.texture.atlas.SpriteSourceType registerSpriteSource(
                    String id, com.mojang.serialization.Codec<S> codec) {
        var location = net.minecraft.resources.ResourceLocation.parse(id);
        // The old dispatch flattened MapCodec wrappers and stored other codecs under "value".
        var mapCodec = codec instanceof com.mojang.serialization.MapCodec.MapCodecCodec<S> m
                ? m.codec() : codec.fieldOf("value");
        // The vanilla String overload forces the minecraft namespace. Use NeoForge's
        // registration API on the shared map at the original call site, without reposting the event.
        return new net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent(
                net.neoforged.neoforge.client.ClientHooks.makeSpriteSourceTypesMap()).register(location, mapCodec);
    }

    /** WolfModel.createBodyLayer() of 1.20.1: 1.21.1 builds the wolf layer from createMeshDefinition(CubeDeformation.NONE), 64x32, as LayerDefinitions does. */
    /** 1.20.1's {@code TitleScreen.warningLabel}: 1.21.1 shows no warning label under the title buttons (1.20.1 made one only on 32-bit Java). */
    public static LegacyWarningLabel1201 titleWarningLabel(net.minecraft.client.gui.screens.TitleScreen screen) {
        return null;
    }

    public static net.minecraft.client.model.geom.builders.LayerDefinition wolfBodyLayer() {
        return net.minecraft.client.model.geom.builders.LayerDefinition.create(
                net.minecraft.client.model.WolfModel.createMeshDefinition(net.minecraft.client.model.geom.builders.CubeDeformation.NONE), 64, 32);
    }

    /**
     * 1.20.1's {@code Minecraft.addCustomNbtData(stack, blockEntity)} (a block-picking tooltip mod copies a block entity's data onto the picked stack): 1.21.1
     * keeps it private with the registries as a third argument; the same steps with the client level's registries.
     */
    public static void addCustomNbtData(net.minecraft.client.Minecraft mc, net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        net.minecraft.core.HolderLookup.Provider registries = mc.level != null ? mc.level.registryAccess() : blockEntity.getLevel() != null ? blockEntity.getLevel().registryAccess() : null;
        if (registries == null) return;
        net.minecraft.nbt.CompoundTag tag = blockEntity.saveCustomAndMetadata(registries);
        blockEntity.removeComponentsFromTag(tag);
        net.minecraft.world.item.BlockItem.setBlockEntityData(stack, blockEntity.getType(), tag);
        stack.applyComponents(blockEntity.collectComponents());
    }

    private static volatile java.lang.reflect.Field realmsServerList;

    /**
     * 1.20.1's {@code RealmsMainScreen.realmsServers} list (a map mod names its folder after the realm the player joined): 1.21.1 keeps the realms in the
     * private {@code serverList}, a {@code RealmsServerList}; its servers as a list. Empty when the field cannot be read (the mod then names the world
     * by the server data, as for any other server).
     */
    public static java.util.List<com.mojang.realmsclient.dto.RealmsServer> realmsServers(com.mojang.realmsclient.RealmsMainScreen screen) {
        java.util.List<com.mojang.realmsclient.dto.RealmsServer> out = new java.util.ArrayList<>();
        try {
            java.lang.reflect.Field f = realmsServerList;
            if (f == null) {
                f = com.mojang.realmsclient.RealmsMainScreen.class.getDeclaredField("serverList");
                f.setAccessible(true);
                realmsServerList = f;
            }
            Object list = f.get(screen);
            if (list instanceof Iterable<?> servers) {
                for (Object s : servers) if (s instanceof com.mojang.realmsclient.dto.RealmsServer server) out.add(server);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            return out;
        }
        return out;
    }

    /**
     * {@code Screen.width} as a tooltip hook of up to 1.19.2 reads it, whose method moved to {@code GuiGraphics}: the game gave each screen the window's
     * scaled size when it was opened and resized.
     */
    public static int guiWidth(net.minecraft.client.gui.GuiGraphics graphics) {
        return graphics.guiWidth();
    }

    /** {@code Screen.height}, see {@link #guiWidth}. */
    public static int guiHeight(net.minecraft.client.gui.GuiGraphics graphics) {
        return graphics.guiHeight();
    }

    /**
     * 1.20.1's {@code new ClientPacketListener(minecraft, screen, connection, server, profile, telemetry)}: mods make one for a player that is only drawn.
     * What 1.21.1 got from the configuration phase (registries, feature flags) is taken from the running connection.
     */
    public static net.minecraft.client.multiplayer.ClientPacketListener packetListener(net.minecraft.client.Minecraft minecraft, net.minecraft.client.gui.screens.Screen screen,
            net.minecraft.network.Connection connection, net.minecraft.client.multiplayer.ServerData server, com.mojang.authlib.GameProfile profile,
            net.minecraft.client.telemetry.WorldSessionTelemetryManager telemetry) {
        var current = minecraft.getConnection();
        var registries = current != null ? current.registryAccess()
                : net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        var features = current != null ? current.enabledFeatures() : net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS;
        return new net.minecraft.client.multiplayer.ClientPacketListener(minecraft, connection, new net.minecraft.client.multiplayer.CommonListenerCookie(
                profile, telemetry, registries, features, null, server, screen, java.util.Map.of(), null, false, java.util.Map.of(),
                net.minecraft.server.ServerLinks.EMPTY));
    }
}
