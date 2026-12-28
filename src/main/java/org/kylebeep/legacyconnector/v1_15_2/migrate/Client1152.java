package org.kylebeep.legacyconnector.v1_15_2.migrate;

/** Forward stage A0 (1.15.2), small client helpers for =args rows (client classes only; never loaded on a dedicated server). */
public final class Client1152 {
    private Client1152() {}

    /** A 1.15 call passed the level; 1.16 takes the client level (the only level a client model or screen has). */
    public static net.minecraft.client.multiplayer.ClientLevel clientLevel(net.minecraft.world.level.Level level) {
        return level instanceof net.minecraft.client.multiplayer.ClientLevel c ? c : null;
    }

    /** The seed 1.17 added to model override resolution (1.15 had none: the item's own state decided). */
    public static int noSeed() {
        return 0;
    }

    /** 1.15's {@code editBox.getNarrationMessage()}: its message as text. */
    public static String narrationMessage(net.minecraft.client.gui.components.EditBox box) {
        return box.getMessage().getString();
    }

    /** The 1.21.1 model property of a 1.15 getter ({@link Items1152#addProperty}). */
    static synchronized void addProperty(net.minecraft.world.item.Item item, net.minecraft.resources.Identifier id, LegacyItemProperty1152 getter) {
        legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemProperties.register(item, id,
                (legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemPropertyFunction) (stack, level, holder, seed) -> getter.call(stack, level, holder));
    }

    /** The game's model property of an item, as a 1.15 getter ({@link Items1152#getProperty}). */
    static LegacyItemProperty1152 getProperty(net.minecraft.world.item.Item item, net.minecraft.resources.Identifier id) {
        var property = legacyconnector.v1_21_1.net.minecraft.client.renderer.item.ItemProperties.getProperty(new net.minecraft.world.item.ItemStack(item), id);
        if (property == null) return null;
        return (stack, level, holder) -> property.call(stack, level instanceof net.minecraft.client.multiplayer.ClientLevel client ? client : null, holder, 0);
    }

    /** 1.15's {@code widget.getNarrationMessage()}: its message as text. */
    public static String widgetNarration(net.minecraft.client.gui.components.AbstractWidget widget) {
        return widget.getMessage().getString();
    }

    private static final ClassValue<java.util.Map<String, java.util.Optional<java.lang.reflect.Method>>> HOOKS = new ClassValue<>() {
        @Override
        protected java.util.Map<String, java.util.Optional<java.lang.reflect.Method>> computeValue(Class<?> type) {
            return new java.util.concurrent.ConcurrentHashMap<>();
        }
    };

    /** Calls a 1.15-shaped hook a mod's widget overrides (the empty one of the game class is gone); nothing when the class has none. */
    private static void hook(net.minecraft.client.gui.components.AbstractWidget widget, String name, Class<?>[] types, Object... args) {
        java.lang.reflect.Method m = HOOKS.get(widget.getClass()).computeIfAbsent(name, n -> {
            for (Class<?> c = widget.getClass(); c != null && c != net.minecraft.client.gui.components.AbstractWidget.class; c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Method found = c.getDeclaredMethod(n, types);
                    if (found.trySetAccessible()) return java.util.Optional.of(found);
                } catch (NoSuchMethodException e) {
                    // the next class up
                }
            }
            return java.util.Optional.empty();
        }).orElse(null);
        if (m == null) return;
        try {
            m.invoke(widget, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 1.15's {@code widget.renderBg(minecraft, mouseX, mouseY)}, an empty hook of the button class: an override of the mod runs. */
    public static void renderBg(net.minecraft.client.gui.components.AbstractWidget widget, net.minecraft.client.Minecraft minecraft, int mouseX, int mouseY) {
        hook(widget, "renderBg", new Class<?>[] {net.minecraft.client.Minecraft.class, int.class, int.class}, minecraft, mouseX, mouseY);
    }

    /** 1.15's {@code widget.renderToolTip(mouseX, mouseY)}, the other empty hook. */
    public static void renderToolTip(net.minecraft.client.gui.components.AbstractWidget widget, int mouseX, int mouseY) {
        hook(widget, "renderToolTip", new Class<?>[] {int.class, int.class}, mouseX, mouseY);
    }

    /** {@code super.renderBg(...)}: empty in 1.15. */
    public static void noBg(Object widget, net.minecraft.client.Minecraft minecraft, int mouseX, int mouseY) {}

    /** {@code super.renderToolTip(...)}: empty in 1.15. */
    public static void noToolTip(Object widget, int mouseX, int mouseY) {}

    /** 1.15's {@code ComponentRenderUtils.wrapComponents(text, width, font, trimSpace, forceColor)}: the text broken into component lines. */
    public static java.util.List<net.minecraft.network.chat.Component> wrapComponents(net.minecraft.network.chat.Component text, int width,
                                                                                     net.minecraft.client.gui.Font font, boolean trimSpace, boolean forceColor) {
        boolean strip = !forceColor && !net.minecraft.client.Minecraft.getInstance().options.chatColors().get();
        return Wrap1152.wrapComponents(c -> Gui1152.charWidth(font, c), font::width, text, width, trimSpace, strip);
    }

    // ------------------------------------------------------------------ sounds: positions were floats in 1.15

    public static float soundX(net.minecraft.client.resources.sounds.SoundInstance sound) {
        return (float) sound.getX();
    }

    public static float soundY(net.minecraft.client.resources.sounds.SoundInstance sound) {
        return (float) sound.getY();
    }

    public static float soundZ(net.minecraft.client.resources.sounds.SoundInstance sound) {
        return (float) sound.getZ();
    }

    public static float fieldX(net.minecraft.client.resources.sounds.AbstractSoundInstance sound) {
        return (float) sound.x;
    }

    public static float fieldY(net.minecraft.client.resources.sounds.AbstractSoundInstance sound) {
        return (float) sound.y;
    }

    public static float fieldZ(net.minecraft.client.resources.sounds.AbstractSoundInstance sound) {
        return (float) sound.z;
    }

    public static void setFieldX(net.minecraft.client.resources.sounds.AbstractSoundInstance sound, float x) {
        sound.x = x;
    }

    public static void setFieldY(net.minecraft.client.resources.sounds.AbstractSoundInstance sound, float y) {
        sound.y = y;
    }

    public static void setFieldZ(net.minecraft.client.resources.sounds.AbstractSoundInstance sound, float z) {
        sound.z = z;
    }

    /** Bridge result of a 1.15 {@code getX()} override. */
    public static double wide(float value) {
        return value;
    }

    /** {@code new SimpleSoundInstance(sound, source, volume, pitch, x, y, z)} with 1.15's float position. */
    public static net.minecraft.client.resources.sounds.SimpleSoundInstance sound(net.minecraft.sounds.SoundEvent sound, net.minecraft.sounds.SoundSource source,
                                                                                 float volume, float pitch, float x, float y, float z) {
        return new net.minecraft.client.resources.sounds.SimpleSoundInstance(sound, source, volume, pitch, net.minecraft.util.RandomSource.create(), x, y, z);
    }

    public static net.minecraft.client.resources.sounds.SimpleSoundInstance fullSound(net.minecraft.resources.Identifier sound,
            net.minecraft.sounds.SoundSource source, float volume, float pitch, boolean looping, int delay,
            net.minecraft.client.resources.sounds.SoundInstance.Attenuation attenuation, float x, float y, float z, boolean relative) {
        return new net.minecraft.client.resources.sounds.SimpleSoundInstance(sound, source, volume, pitch, net.minecraft.util.RandomSource.create(), looping, delay,
                attenuation, x, y, z, relative);
    }

    // ------------------------------------------------------------------ particles, entity light, name tags, server list

    /** The level of a particle, typed as the common class in 1.15. */
    public static net.minecraft.world.level.Level particleLevel(net.minecraft.client.particle.Particle particle) {
        return particle.level;
    }

    /** Bridge argument: 1.15's {@code getBlockLightLevel(entity, partialTick)} took the frame time where 1.16 takes the position. */
    public static float partialTick(net.minecraft.core.BlockPos pos) {
        return frame();
    }

    /** The position 1.16 reads an entity's light at, for a 1.15 call that gave the frame time. */
    public static net.minecraft.core.BlockPos lightPos(net.minecraft.world.entity.Entity entity, float partialTick) {
        return net.minecraft.core.BlockPos.containing(entity.getLightProbePosition(partialTick));
    }

    /** Bridge argument: the name a 1.15 {@code renderNameTag(entity, name, ...)} override takes, with its colour codes. */
    public static String nameText(net.minecraft.network.chat.Component name) {
        return Text1152.getColoredString(name);
    }

    public static String nameTagContent(net.neoforged.neoforge.client.event.RenderNameTagEvent event) {
        return Text1152.getColoredString(event.getContent());
    }

    public static String nameTagOriginalContent(net.neoforged.neoforge.client.event.RenderNameTagEvent event) {
        return Text1152.getColoredString(event.getOriginalContent());
    }

    public static void setNameTagContent(net.neoforged.neoforge.client.event.RenderNameTagEvent event, String content) {
        event.setContent(Gui1152.literal(content));
    }

    public static String motd(net.minecraft.client.multiplayer.ServerData server) {
        return server.motd == null ? null : Text1152.getColoredString(server.motd);
    }

    public static void setMotd(net.minecraft.client.multiplayer.ServerData server, String motd) {
        server.motd = Gui1152.literal(motd);
    }

    /** The name 1.16 gave each depth test state. */
    public static String depthName(int function) {
        return switch (function) {
            case org.lwjgl.opengl.GL11.GL_ALWAYS -> "always";
            case org.lwjgl.opengl.GL11.GL_EQUAL -> "==";
            case org.lwjgl.opengl.GL11.GL_LEQUAL -> "<=";
            default -> "depth_" + function;
        };
    }

    /** The partial tick 1.21 added to calls such as {@code renderNameTag}. */
    public static float frame() {
        return net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    /** 1.15's {@code gui.setTitles(title, subtitle, fadeIn, stay, fadeOut)} with texts. */
    public static void setTitles(net.minecraft.client.gui.Gui gui, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        org.kylebeep.legacyconnector.v1_16_5.client.gui.GuiCalls1165.setTitles(gui, title == null ? null : Gui1152.literal(title),
                subtitle == null ? null : Gui1152.literal(subtitle), fadeIn, stay, fadeOut);
    }

    public static void handleChat(net.minecraft.client.gui.Gui gui, org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182 type,
                                  net.minecraft.network.chat.Component message) {
        org.kylebeep.legacyconnector.v1_18_2.migrate.ChatHud1182.handleChat(gui, type, message, net.minecraft.util.Util.NIL_UUID);
    }

    /** 1.15's item renderer call named no display context. */
    public static net.minecraft.world.item.ItemDisplayContext noContext() {
        return net.minecraft.world.item.ItemDisplayContext.NONE;
    }

    /** 1.15's {@code ItemStackTileEntityRenderer.instance}: the game's own renderer of items with block entities. */
    public static net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer itemStackRenderer() {
        return net.minecraft.client.Minecraft.getInstance().getItemRenderer().getBlockEntityRenderer();
    }

    /** 1.15's {@code new TextFieldHelper(minecraft, getter, setter, maxWidth)}: 1.16 took the clipboard and the length check as functions. */
    public static net.minecraft.client.gui.font.TextFieldHelper textFieldHelper(net.minecraft.client.Minecraft minecraft, java.util.function.Supplier<String> getter,
                                                                                java.util.function.Consumer<String> setter, int maxWidth) {
        return new net.minecraft.client.gui.font.TextFieldHelper(getter, setter, net.minecraft.client.gui.font.TextFieldHelper.createClipboardGetter(minecraft),
                net.minecraft.client.gui.font.TextFieldHelper.createClipboardSetter(minecraft), s -> minecraft.font.width(s) <= maxWidth);
    }

    private static String text(net.minecraft.network.chat.Component c) {
        return c == null ? null : c.getString();
    }

    private static net.minecraft.network.chat.Component component(String s) {
        return s == null ? null : net.minecraft.network.chat.Component.literal(s);
    }

    /** 1.15's server list entry held its texts as strings. */
    public static String serverStatus(net.minecraft.client.multiplayer.ServerData data) {
        return text(data.status);
    }

    public static void setServerStatus(net.minecraft.client.multiplayer.ServerData data, String value) {
        data.status = component(value);
    }

    public static String serverVersion(net.minecraft.client.multiplayer.ServerData data) {
        return text(data.version);
    }

    public static void setServerVersion(net.minecraft.client.multiplayer.ServerData data, String value) {
        data.version = component(value);
    }

    /** The hover text of the player count: one line per player (null before the first ping). */
    public static String serverPlayerList(net.minecraft.client.multiplayer.ServerData data) {
        if (data.playerList == null) return null;
        StringBuilder out = new StringBuilder();
        for (net.minecraft.network.chat.Component line : data.playerList) {
            if (out.length() > 0) out.append('\n');
            out.append(line.getString());
        }
        return out.toString();
    }

    /** 1.15's {@code pinger.pingServer(data)}: later versions report the end of the ping to callbacks. */
    public static void pingServer(net.minecraft.client.multiplayer.ServerStatusPinger pinger, net.minecraft.client.multiplayer.ServerData data)
            throws java.net.UnknownHostException {
        pinger.pingServer(data, () -> {}, () -> {});
    }

    public static void setNowPlaying(net.minecraft.client.gui.Gui gui, String record) {
        gui.setNowPlaying(net.minecraft.network.chat.Component.literal(record));
    }

    /** The flag 1.16 added to {@code LivingEntityRenderer.getRenderType(entity, visible, ghost)}: whether the entity is drawn with an outline. */
    public static boolean glows(net.minecraft.world.entity.LivingEntity entity) {
        return net.minecraft.client.Minecraft.getInstance().shouldEntityAppearGlowing(entity);
    }

    /** Forge 28 and 31's {@code IForgeVertexBuilder.getVertexBuilder()}: the vertex consumer itself. */
    public static com.mojang.blaze3d.vertex.VertexConsumer vertexBuilder(com.mojang.blaze3d.vertex.VertexConsumer consumer) {
        return consumer;
    }
}
