package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.shaders.Uniform;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.client.settings.KeyMappingLookup;

/** The client half of {@link MemberGaps1201} (forward/1.20.1/mc-calls.tsv, forward/1.18.2/mc-calls.tsv). */
public final class MemberGapsClient1201 {
    private MemberGapsClient1201() {
    }

    /** {@code Tab.tick()}: gone in 1.20.2 (an empty default before). A tab of a legacy mod may still have its own. */
    private static final ClassValue<Optional<Method>> TICK = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            try {
                return Optional.of(type.getMethod("tick"));
            } catch (NoSuchMethodException e) {
                return Optional.empty();
            }
        }
    };

    public static void tabTick(Tab tab) {
        Method tick = TICK.get(tab.getClass()).orElse(null);
        if (tick == null) return;
        try {
            tick.setAccessible(true);
            tick.invoke(tab);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (ReflectiveOperationException | RuntimeException e) {
            // not callable: as a tab without one
        }
    }

    /** {@code TabManager.tickCurrent()}. */
    public static void tickCurrent(TabManager tabs) {
        if (tabs.getCurrentTab() != null) tabTick(tabs.getCurrentTab());
    }

    /** {@code AbstractSelectionList.setLeftPos(x)}: the right edge followed at the width the list was built with. */
    public static void setLeftPos(AbstractSelectionList<?> list, int x) {
        ListEdges1201.moveTo((org.kylebeep.legacyconnector.mixin.WidgetPlaceAccess) list, x, ((LegacyListLook) list).legacyconnector$oldWidth());
    }

    /** {@code ShaderInstance.INVERSE_VIEW_ROTATION_MATRIX}: the uniform a mod's own shader may still declare; null when it does not, as before. */
    public static Uniform inverseViewRotation(ShaderInstance shader) {
        return shader.getUniform("IViewRotMat");
    }

    /** {@code FolderRepositorySource.detectPackResources(path, builtin)}: a folder with a pack.mcmeta or a zip file is a pack; null for anything else. */
    public static LegacyResourcesSupplier detectPack(Path path, boolean builtin) {
        Pack.ResourcesSupplier pack;
        if (Files.isDirectory(path)) {
            if (!Files.isRegularFile(path.resolve("pack.mcmeta"))) return null;
            pack = new PathPackResources.PathResourcesSupplier(path);
        } else if (Files.isRegularFile(path) && path.getFileName().toString().endsWith(".zip")) {
            pack = new FilePackResources.FileResourcesSupplier(path);
        } else {
            return null;
        }
        return id -> pack.openPrimary(new PackLocationInfo(id, Component.literal(id), builtin ? PackSource.BUILT_IN : PackSource.DEFAULT, Optional.empty()));
    }

    /** Forge 36 to 40 {@code KeyBindingMap.lookupAll(key)}: every binding on the key, whatever its modifier and context. */
    public static List<KeyMapping> keysOn(KeyMappingLookup lookup, InputConstants.Key key) {
        List<KeyMapping> out = new ArrayList<>();
        for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            if (mapping.getKey().equals(key)) out.add(mapping);
        }
        return out;
    }

    /** {@code ForgeEventFactory.renderFireOverlay(player, pose)}: with the client hooks since. */
    public static boolean renderFireOverlay(net.minecraft.world.entity.player.Player player, com.mojang.blaze3d.vertex.PoseStack pose) {
        return net.neoforged.neoforge.client.ClientHooks.renderFireOverlay(player, pose);
    }

    public static boolean renderWaterOverlay(net.minecraft.world.entity.player.Player player, com.mojang.blaze3d.vertex.PoseStack pose) {
        return net.neoforged.neoforge.client.ClientHooks.renderWaterOverlay(player, pose);
    }

    public static boolean renderBlockOverlay(net.minecraft.world.entity.player.Player player, com.mojang.blaze3d.vertex.PoseStack pose,
            net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent.OverlayType type, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.core.BlockPos pos) {
        return net.neoforged.neoforge.client.ClientHooks.renderBlockOverlay(player, pose, type, state, pos);
    }
}
