package org.kylebeep.legacyconnector.mixinplugin;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * Keeps unrelated mixins away from classes that come from translated legacy jars. A legacy mod and its modern port can
 * share binary class names, so an unrelated modern mixin must not be applied to a translated class. Mixins belonging to
 * another translated mod are also isolated unless that mod explicitly declares the target mod as a dependency. A native
 * mod written for a hosted mod says so by depending on both the layer and that mod ({@link #writtenForHosted}).
 */
public final class LegacyMixinPlugin implements IMixinConfigPlugin {
    private static final String LEGACY_PREFIX = "legacyconnector.legacy.";
    private static final String ADDITIONS_SUFFIX = ".coremod-additions.json";
    private static final String PROVENANCE = "META-INF/legacyconnector/provenance.json";
    /** The layer's description of a translated jar's mods ({@code ModMetadataGenerator.LEGACY_JSON}). */
    static final String LEGACY_MODS = "META-INF/legacyconnector/legacy-mods.json";
    private static final String MIXIN_DROPPED = "META-INF/legacyconnector/mixin-dropped.txt";
    private static final String NEOFORGE_MODS = "META-INF/neoforge.mods.toml";
    private static final Pattern PROVENANCE_MODS = Pattern.compile("\"mods\"\\s*:\\s*\\[(.*?)]", Pattern.DOTALL);
    private static final Pattern PROVENANCE_MOD_ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");
    private static volatile boolean installed;
    /** One plugin instance exists per config (legacyconnector.mixins.json and legacyconnector.compat.mixins.json share this class). */
    private String mixinPackage = "";

    /** A mixin of a translated mod (config in a legacy jar) on a class of a translated jar that declares no mod (a library): allowed. */
    static boolean libraryMixinAllowed(boolean mixinJarLegacy, boolean targetJarLegacy, boolean targetJarDeclaresMods) {
        return mixinJarLegacy && targetJarLegacy && !targetJarDeclaresMods;
    }

    @Override
    public void onLoad(String mixinPackage) {
        this.mixinPackage = mixinPackage;
        LambdaSelector.register();
        org.spongepowered.asm.mixin.Mixins.registerErrorHandlerClass(SugarRepair.class.getName());
        install();
        // once: the main config's instance (the compat configs share this class)
        if (mixinPackage != null && mixinPackage.endsWith(".mixin")) org.kylebeep.legacyconnector.compat.generatoraccelerator.AcceleratorHooks.knownMixins();
        if (!System.getProperty(IN_PLACE_MODS_PROPERTY, "").isEmpty()) {
            org.kylebeep.legacyconnector.compat.kotlin.KotlinPackages.show(LegacyMixinPlugin.class);
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        install();
        String simple = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        for (String[] r : UNLESS_DECLARED) {
            if (r[0].equals(simple) && targetDeclares(targetClassName, r[1], r[2])) {
                System.err.println("[LegacyConnector] mixin " + simple + " not applied: " + targetClassName + " declares " + r[1] + r[2] + " itself (the older API it restores is installed)");
                return false;
            }
        }
        if (addsWhatTargetHas(mixinClassName, targetClassName)) return false; // an original build of the mod, whose class has the method itself
        for (String[] r : REQUIRES_FIELD) {
            if (r[0].equals(simple) && !targetHasField(targetClassName, r[1])) {
                System.err.println("[LegacyConnector] mixin " + simple + " not applied: " + targetClassName + " has no field " + r[1] + " (another version of the target)");
                return false;
            }
        }
        if (simple.startsWith(NATIVE_KUBEJS_ONLY) && !classExists("dev.latvian.mods.kubejs.script.KubeJSContext")) return false; // the hosted old KubeJS runs its scripts itself
        if (sourceMissing(simple)) return false; // no mod of the versions it serves
        if (hookMissing(simple)) return false; // no coremod hooks that place: its per-face method is not wrapped for nothing
        String[] mods = onlyWithMod(mixinClassName);
        if (mods != null && !anyModPresent(mods, System.getProperty(PRESENT_LEGACY_MODS_PROPERTY, ""), LegacyMixinPlugin::nativeModLoaded)) {
            return false; // its mod is not installed: a compat mixin on a game class must not touch the game for everyone else (#701)
        }
        return true;
    }

    private static final java.util.Map<String, java.util.Optional<String[]>> ONLY_WITH_MOD = new java.util.concurrent.ConcurrentHashMap<>();
    private static final String ONLY_WITH_MOD_DESC = "Lorg/kylebeep/legacyconnector/mixinplugin/OnlyWithMod;";

    /** The mods of the mixin's {@link OnlyWithMod}, read from its class file; null when it has none (or the class cannot be read). */
    static String[] onlyWithMod(String mixinClassName) {
        return ONLY_WITH_MOD.computeIfAbsent(mixinClassName, n -> {
            try {
                return java.util.Optional.ofNullable(onlyWithMod(org.spongepowered.asm.service.MixinService.getService().getBytecodeProvider()
                        .getClassNode(n.replace('.', '/'))));
            } catch (Throwable t) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    /**
     * {mixin simple name, start of a 1.7.10 coremod hook site}: mixins of a very hot method (asked for every block face a chunk mesh looks at) apply only
     * when a coremod hooks that site, by its key or its earlier key ({@code CoremodHookIndex}); with several rows, when it hooks one of them. The 1.7.10
     * places for what few coremods edit ({@code CoremodSitesEdits}) are here too: a game without such a coremod runs its own methods untouched.
     */
    static final String[][] ONLY_WITH_HOOK = {
        {"BlockFaceCoremodHookMixin", "net/minecraft/block/Block.func_149646_a("},
        {"SodiumOcclusionSideMixin", "net/minecraft/block/Block.func_149646_a("},
        {"BiomeTemperatureHook1122Mixin", "net/minecraft/world/biome/Biome.func_180626_a("},
        {"BiomeRainHook1122Mixin", "net/minecraft/world/biome/Biome.func_76738_d()Z"},
        {"KeyMappingDownHook1122Mixin", "net/minecraft/client/settings/KeyBinding.func_151470_d()Z"},
        {"LoomScreenLayersHookMixin", "net/minecraft/item/crafting/RecipesBanners$RecipeAddPattern.func_77569_a("},
        {"FunctionManagerTickHook1122Mixin", "net/minecraft/advancements/FunctionManager.func_73660_a()V"},
        {"EntityTextureHook1122Mixin", ".func_110775_a("},
        {"EntityEyeHeightHook1122Mixin", "net/minecraft/entity/player/EntityPlayer.func_70047_e()F"},
        {"MenuClickCoremodHookMixin", "net/minecraft/inventory/Container.func_184996_a(", "net/minecraft/inventory/Container.func_75144_a("},
        {"DropHeldCoremodHookMixin", "net/minecraft/entity/player/EntityPlayer.func_71040_bB("},
        {"PlayerDataHook1710Mixin", "net/minecraft/entity/player/EntityPlayer.func_70014_b("},
        {"PlayerDataHook1710Mixin", "net/minecraft/entity/player/EntityPlayer.func_70037_a("},
        {"ExplosionStartHook1710Mixin", "net/minecraft/world/Explosion.func_77278_a("},
        {"AnvilResultHook1710Mixin", "net/minecraft/inventory/ContainerRepair.func_82848_d("},
        {"EnchantingLevelsHook1710Mixin", "net/minecraft/inventory/ContainerEnchantment.func_75130_a("},
        {"CraftingLookupHook1710Mixin", "net/minecraft/item/crafting/CraftingManager.func_82787_a("},
        // only a hook at the head wants every leaf block ticked
        {"LeavesTickHook1710Mixin", "net/minecraft/block/BlockLeaves.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#head"},
        {"LeavesTickHook1710Mixin", "net/minecraft/block/BlockLeaves.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#after:aload 1"},
        {"LeavesTickHook1710Mixin", "net/minecraft/block/BlockLeaves.func_149674_a(Lnet/minecraft/world/World;IIILjava/util/Random;)V#cancel-after:aload 1"},
        {"TrapDoorNeighborHook1710Mixin", "net/minecraft/block/BlockTrapDoor.func_149695_a("},
        {"BlockRemovalHook1710Mixin", "net/minecraft/server/management/ItemInWorldManager.removeBlock("},
        {"BlockRemovalHook1710Mixin", "net/minecraft/server/management/ItemInWorldManager.func_73084_b(III)Z#after:iload 7"},
        {"BlockRemovalHook1710Mixin", "net/minecraft/server/management/ItemInWorldManager.func_73084_b(III)Z#after:invokevirtual net/minecraft/block/Block.func_149636_a("},
        {"BlockBreakHookClient1710Mixin", "net/minecraft/client/multiplayer/PlayerControllerMP.func_78743_b("},
        {"BlockBreakHookClient1710Mixin", "net/minecraft/client/multiplayer/PlayerControllerMP.func_78751_a(IIII)Z#after:iload 3"},
        {"SlabBoundsHook1710Mixin", "net/minecraft/block/BlockSlab.func_149719_a("},
        {"BiomeTemperatureHook1710Mixin", "net/minecraft/world/biome/BiomeGenBase.func_150564_a("},
        {"EntityTrackedHook1710Mixin", "net/minecraft/entity/EntityTracker.func_72786_a("},
        {"LiquidMixHook1710Mixin", "net/minecraft/block/BlockLiquid.func_149805_n("},
        {"LocalPlayerStepHook1710Mixin", "net/minecraft/client/entity/EntityPlayerSP.func_70636_d("},
        {"ParticleAddedHookMixin", "net/minecraft/client/particle/EffectRenderer.func_78873_a("},
        {"ParticleAddedHookMixin", "net/minecraft/client/particle/ParticleManager.func_78873_a("},
        {"ParticleFieldsAccess", "net/minecraft/client/particle/EffectRenderer.func_78873_a("},
        {"ParticleFieldsAccess", "net/minecraft/client/particle/ParticleManager.func_78873_a("},
        {"ParticleSizeAccess", "net/minecraft/client/particle/EffectRenderer.func_78873_a("},
        {"ParticleSizeAccess", "net/minecraft/client/particle/ParticleManager.func_78873_a("},
        {"EmbeddiumOcclusionSideMixin", "net/minecraft/block/Block.func_149646_a("},
    };

    /** The ids of the translated Forge mods ({@code Flags.FORGE1201_MODS}; a plain property for the same reason as the next one). */
    static final String IN_PLACE_MODS_PROPERTY = "legacyconnector.forge1201.mods";

    /** The loader's hook lists ({@code Flags.COREMOD_HOOKS}; read here as a plain property, no layer class may load this early). */
    static final String COREMOD_HOOKS_PROPERTY = "legacyconnector.coremodHooks";

    /** Whether the mixin is one of {@link #ONLY_WITH_HOOK} and no coremod hooks its site. */
    static boolean hookMissing(String simpleMixinName) {
        boolean gated = false;
        for (String[] r : ONLY_WITH_HOOK) {
            if (!r[0].equals(simpleMixinName)) continue;
            for (int i = 1; i < r.length; i++) if (hooked(System.getProperty(COREMOD_HOOKS_PROPERTY), r[i])) return false;
            gated = true;
        }
        return gated;
    }

    /** Whether one of the hook lists {@code files} names {@code site}; a list that cannot be read counts as naming it. */
    static boolean hooked(String files, String site) {
        if (files == null) return false;
        for (String file : files.split(Pattern.quote(java.io.File.pathSeparator))) {
            try {
                java.nio.file.Path path = java.nio.file.Path.of(file);
                if (java.nio.file.Files.isRegularFile(path) && java.nio.file.Files.readString(path, StandardCharsets.UTF_8).contains(site)) return true;
            } catch (IOException | RuntimeException e) {
                return true;
            }
        }
        return false;
    }

    /** The loader's list of the in-place mods of older versions ({@code id=version,...}), set before any mixin config is read. */
    static final String SOURCES_PROPERTY = "legacyconnector.forge1201.sources";

    /** {mixin simple name, versions...}: mixins that serve only mods of these source versions. */
    static final String[][] ONLY_WITH_SOURCE = {
        {"LivingRenderParts1144Mixin", "1.14.4", "1.13.2"},
        {"EntityNameParts1144Mixin", "1.14.4", "1.13.2"},
        {"EntityLight1144Mixin", "1.14.4", "1.13.2"},
        {"ClientLevelDimensionSky1144Mixin", "1.14.4", "1.13.2"},
        {"TagLoaderSources1152Mixin", "1.15.2", "1.14.4", "1.13.2"},
        {"ClientLevelDimensionEffects1152Mixin", "1.15.2", "1.14.4", "1.13.2"},
        {"OldLadderBlocks1152Mixin", "1.15.2", "1.14.4", "1.13.2"},
        {"EntityLadderSteps1144Mixin", "1.14.4"},
        {"ServerLevelOwnTime1152Mixin", "1.15.2", "1.14.4"},
        {"BlockGetterTrace1132Mixin", "1.13.2"},
        {"EntityFireImmunity1132Mixin", "1.13.2"},
        {"PlayerOldFields1132Mixin", "1.13.2"},
        {"PlayerSleepOffset1132Mixin", "1.13.2"},
        {"LevelListeners1132Mixin", "1.13.2"},
        {"ServerLevelListeners1132Mixin", "1.13.2"},
        {"ClientLevelListeners1132Mixin", "1.13.2"},
        {"EnderDragonParts1132Mixin", "1.13.2"},
        {"EntityRiderControl1182Mixin", "1.18.2", "1.17.1", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"},
        {"LivingRiderControl1182Mixin", "1.18.2", "1.17.1", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"},
        {"BlockEntitySetPosition1144Mixin", "1.14.4", "1.13.2"},
        {"TemplateTurn1165Mixin", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"},
        {"PlateSounds1192Mixin", "1.19.2", "1.18.2", "1.17.1", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"},
        {"BlockEntityCache1165Mixin", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"},
        {"LootModifierOldOreDropsMixin", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"},
        // the biomes it asks for come from old surface builders, which 1.18 dropped; a changed buildSurface keeps other mods from building surfaces at once
        {"SurfaceExtensions1165Mixin", "1.17.1", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"},
        // Don't rewrite the ServerLevel constructor arguments under native NEW wrappers without a possible withSeed override.
        {"MinecraftServerReseedLevels1165Mixin", "1.18.2", "1.17.1", "1.16.5", "1.16.1", "1.15.2", "1.14.4", "1.13.2"},
    };

    static boolean sourceMissing(String simpleMixinName) {
        for (String[] r : ONLY_WITH_SOURCE) {
            if (!r[0].equals(simpleMixinName)) continue;
            for (String entry : System.getProperty(SOURCES_PROPERTY, "").split(",")) {
                String version = entry.substring(entry.indexOf('=') + 1);
                for (int i = 1; i < r.length; i++) if (version.equals(r[i])) return false;
            }
            return true;
        }
        return false;
    }

    /** True when {@link #shouldApplyMixin} skips the mixin on purpose: none of the mods of its {@link OnlyWithMod} is installed, or {@link #hookMissing}. */
    static boolean gatedOff(org.objectweb.asm.tree.ClassNode mixin) {
        String simple = mixin.name.substring(mixin.name.lastIndexOf('/') + 1);
        if (hookMissing(simple) || sourceMissing(simple)) return true;
        String[] mods = onlyWithMod(mixin);
        return mods != null && !anyModPresent(mods, System.getProperty(PRESENT_LEGACY_MODS_PROPERTY, ""), LegacyMixinPlugin::nativeModLoaded);
    }

    /** The mods of a class's {@link OnlyWithMod} (an invisible annotation), or null. */
    static String[] onlyWithMod(org.objectweb.asm.tree.ClassNode node) {
        for (var list : java.util.Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (list == null) continue;
            for (org.objectweb.asm.tree.AnnotationNode a : list) {
                if (!ONLY_WITH_MOD_DESC.equals(a.desc) || a.values == null) continue;
                for (int i = 0; i + 1 < a.values.size(); i += 2) {
                    if ("value".equals(a.values.get(i)) && a.values.get(i + 1) instanceof List<?> v) return v.stream().map(String::valueOf).toArray(String[]::new);
                }
            }
        }
        return null;
    }

    /** The loader's list of the legacy mods and APIs present ({@code family:id,...}), set before any mixin config is read. */
    static final String PRESENT_LEGACY_MODS_PROPERTY = "legacyconnector.presentLegacyMods";

    /**
     * True when one of {@code mods} is installed: an entry of the loader's list {@code present} ({@code family:id} or {@code id}, ids compared
     * without case), or a native mod ({@code nativeMod}; only for a spec without a family).
     */
    static boolean anyModPresent(String[] mods, String present, java.util.function.Predicate<String> nativeMod) {
        for (String spec : mods) {
            int c = spec.indexOf(':');
            String family = c < 0 ? null : spec.substring(0, c), id = c < 0 ? spec : spec.substring(c + 1);
            for (String entry : present.split(",")) {
                int e = entry.indexOf(':');
                String entryFamily = e < 0 ? null : entry.substring(0, e), entryId = e < 0 ? entry : entry.substring(e + 1);
                if (entryId.equalsIgnoreCase(id) && (family == null || family.equals(entryFamily))) return true;
            }
            if (family == null && nativeMod.test(id)) return true;
        }
        return false;
    }

    private static boolean nativeModLoaded(String id) {
        try {
            var list = net.neoforged.fml.loading.FMLLoader.getLoadingModList();
            return list != null && list.getModFileById(id) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * {mixin simple name, method name, descriptor prefix}: a mixin restoring an old method on a newer build of an API applies only when the target lacks
     * it. When the pack ships the older build itself (translated), the class declares the method, and an added overload would shadow it and fail.
     */
    static final String[][] UNLESS_DECLARED = {
        {"KubeJSItemBuilderLegacyGlowMixin", "glow", "(Z)"},
    };

    private static boolean addsWhatTargetHas(String mixinClassName, String targetClassName) {
        if (!mixinClassName.contains(".mixin.compat.")) return false;
        try {
            var classes = org.spongepowered.asm.service.MixinService.getService().getBytecodeProvider();
            return addsWhatTargetHas(classes.getClassNode(mixinClassName.replace('.', '/')), classes.getClassNode(targetClassName.replace('.', '/')));
        } catch (Throwable t) {
            return false; // unreadable: keep the mixin's own behaviour
        }
    }

    /**
     * Whether a mixin on another mod's class, named by string, adds a whole method the class declares itself. Such a mixin gives a mod of today a method of
     * its older build back. The older build, hosted, has a class of the same name with the method in it: Mixin would put the new body, which casts to what
     * the class is today, in place of the mod's own.
     */
    static boolean addsWhatTargetHas(org.objectweb.asm.tree.ClassNode mixin, org.objectweb.asm.tree.ClassNode target) {
        if (!namesTargetByString(mixin)) return false;
        int skipped = org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_STATIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT | org.objectweb.asm.Opcodes.ACC_SYNTHETIC;
        for (org.objectweb.asm.tree.MethodNode added : mixin.methods) {
            // a handler, shadow or overwrite says by its annotation what it does
            if ((added.access & skipped) != 0 || added.name.startsWith("<") || added.visibleAnnotations != null || added.invisibleAnnotations != null) continue;
            for (org.objectweb.asm.tree.MethodNode own : target.methods) if (own.name.equals(added.name) && own.desc.equals(added.desc)) return true;
        }
        return false;
    }

    private static boolean namesTargetByString(org.objectweb.asm.tree.ClassNode mixin) {
        if (mixin.invisibleAnnotations == null) return false;
        for (org.objectweb.asm.tree.AnnotationNode a : mixin.invisibleAnnotations) {
            if (a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;") && a.values != null && a.values.contains("targets")) return true;
        }
        return false;
    }

    /** Mixins whose {@code @Shadow} field must exist on the target (a native build of the target mod lacks it: the mixin would fail to apply with a warning). */
    static final String[][] REQUIRES_FIELD = {
        {"KubeJSLegacyScriptTagsMixin", "lines"},
    };

    /** The mixins that let KubeJS for 1.21.1 run the scripts of older versions; a hosted KubeJS of an older version has the same class names and needs none. */
    static final String NATIVE_KUBEJS_ONLY = "KubeJSOldScripts";

    static boolean classExists(String className) {
        try {
            return org.spongepowered.asm.service.MixinService.getService().getBytecodeProvider().getClassNode(className.replace('.', '/')) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean targetHasField(String className, String field) {
        try {
            org.objectweb.asm.tree.ClassNode node = org.spongepowered.asm.service.MixinService.getService().getBytecodeProvider().getClassNode(className.replace('.', '/'));
            for (org.objectweb.asm.tree.FieldNode f : node.fields) if (f.name.equals(field)) return true;
            return false;
        } catch (Throwable t) {
            return true; // unreadable: keep the mixin's own behaviour
        }
    }

    static boolean targetDeclares(String className, String method, String descPrefix) {
        try {
            org.objectweb.asm.tree.ClassNode node = org.spongepowered.asm.service.MixinService.getService().getBytecodeProvider().getClassNode(className.replace('.', '/'));
            for (org.objectweb.asm.tree.MethodNode m : node.methods) if (m.name.equals(method) && m.desc.startsWith(descPrefix)) return true;
            return false;
        } catch (Throwable t) {
            return false; // unreadable: keep the mixin's own behaviour
        }
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        install();
    }

    @Override
    public List<String> getMixins() {
        install();
        // Only the main config owns the guarded mixins: they are relative to its package, and the compat config (package ...mixin.compat) would
        // otherwise look for them there and log "The specified mixin ... was not found" errors.
        if (mixinPackage != null && (mixinPackage.endsWith(".compat") || mixinPackage.endsWith(".mixinextras") || mixinPackage.endsWith(".embeddium"))) return null;
        // Mixins whose target is a NeoForge class. Other mods (Sinytra Connector's updateModuleReads loads classes through the game layer very early) may have
        // loaded that class before Mixin prepares this config, and Mixin then throws MixinTargetAlreadyLoadedException, a critical error that stops the game.
        // They are therefore listed here, not in the json, and dropped with a warning when the target is already loaded.
        List<String> out = new ArrayList<>();
        for (String[] m : GUARDED) {
            if (isLoaded(m[1])) {
                System.err.println("[LegacyConnector] mixin " + m[0] + " skipped: its target " + m[1] + " was already loaded by another mod (feature degraded, game continues)");
            } else {
                out.add(m[0]);
            }
        }
        return out;
    }

    /** {mixin class (relative to the mixin package), target class}. */
    static final String[][] GUARDED = {
        {"ConfigAbsentValueCommentMixin", "net.neoforged.neoforge.common.ModConfigSpec"},
        {"ConfigValueUnloadedMixin", "net.neoforged.neoforge.common.ModConfigSpec$ConfigValue"},
        {"CreativeTabDuplicateMixin", "net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent"},
        {"ItemSupportsEnchantmentHookMixin", "net.neoforged.neoforge.common.extensions.IItemExtension"},
        {"BlockExplosionResistanceHook1122Mixin", "net.neoforged.neoforge.common.extensions.IBlockExtension"},
        {"ClientExtensionsDuplicateMixin", "net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager"},
        {"AddReloadListenerEventGuardMixin", "net.neoforged.neoforge.event.AddReloadListenerEvent"},
        {"ServerConfigDefaultsDropMixin", "net.neoforged.neoforge.server.ServerLifecycleHooks"},
        {"FakePlayers1201Mixin", "net.neoforged.neoforge.common.util.FakePlayer"},
        {"BonemealEventAsksLater1201Mixin", "net.neoforged.neoforge.event.entity.player.BonemealEvent"},
        {"FluidHandlerItemTag1201Mixin", "net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack"},
        {"FluidHandlerItemTagSimple1201Mixin", "net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStackSimple"},
    };

    static boolean isLoaded(String className) {
        try {
            Object tracker = org.spongepowered.asm.service.MixinService.getService().getClassTracker();
            if (tracker != null && ((org.spongepowered.asm.service.IClassTracker) tracker).isClassLoaded(className)) return true;
        } catch (Throwable ignored) {
            // fall through to the reflective probe
        }
        try {
            ClassLoader cl = LegacyMixinPlugin.class.getClassLoader();
            Method m = ClassLoader.class.getDeclaredMethod("findLoadedClass", String.class);
            m.setAccessible(true);
            return m.invoke(cl, className) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith(".ClothKeyCodeBuilderMixin")) org.kylebeep.legacyconnector.mixinplugin.compat.ClothOldNames.add(targetClass);
        if (mixinClassName.endsWith(".ChunkMapGeneratorLevelMixin")) org.kylebeep.legacyconnector.mixinplugin.compat.OpenClFallback.ask(targetClass);
    }

    private static synchronized void install() {
        if (installed) return;
        try {
            MixinEnvironment env = MixinEnvironment.getCurrentEnvironment();
            Object transformer = env.getActiveTransformer();
            if (transformer == null) return; // too early; a later plugin callback retries
            Extensions extensions = null;
            for (Class<?> c = transformer.getClass(); c != null && extensions == null; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Extensions.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        extensions = (Extensions) f.get(transformer);
                        break;
                    }
                }
            }
            installed = true;
            if (extensions == null) return;
            extensions.add(new Extension());
            extensions.select(env);
        } catch (Throwable t) {
            installed = true;
            System.err.println("[LegacyConnector] could not install the legacy-class mixin guard: " + t);
        }
    }

    /** The loader's own reader of mods.toml: the runtime is compiled without the loader and meets it in the running game. */
    @SuppressWarnings("unchecked")
    private static Map<String, java.util.List<String>> dependencyIdsByOwner(String toml) {
        try {
            return (Map<String, java.util.List<String>>) Class.forName("org.kylebeep.legacyconnector.loader.ModsToml", true, LegacyMixinPlugin.class.getClassLoader())
                    .getMethod("dependencyIdsByOwner", String.class).invoke(null, toml);
        } catch (ReflectiveOperationException e) {
            System.err.println("[LegacyConnector] could not read the dependencies of a translated mod, its mixins on other translated mods are left out: " + e);
            return Map.of();
        }
    }

    /**
     * Parses dependency tables from generated NeoForge metadata. Only owners in this translated jar's provenance are
     * accepted; this avoids guessing the owner of a placeholder table in a multi-mod legacy jar.
     */
    static Map<String, Set<String>> parseDeclaredDependencies(String toml, Set<String> ownedModIds) {
        Map<String, Set<String>> result = new HashMap<>();
        dependencyIdsByOwner(toml).forEach((name, ids) -> {
            String owner = name.toLowerCase(java.util.Locale.ROOT);
            if (!ownedModIds.contains(owner)) return;
            for (String id : ids) result.computeIfAbsent(owner, ignored -> new HashSet<>()).add(id.strip().toLowerCase(java.util.Locale.ROOT));
        });
        Map<String, Set<String>> immutable = new HashMap<>();
        result.forEach((owner, dependencies) -> immutable.put(owner, Set.copyOf(dependencies)));
        return Map.copyOf(immutable);
    }

    /**
     * True only when at least one mod owning the mixin config declares a dependency on a mod owning the target class, itself or through the translated mods
     * it depends on: a library inside an add-on names the add-on, and only the add-on names the mod both of them hook.
     */
    static boolean declaresDependency(
            Set<String> mixinModIds,
            Set<String> targetModIds,
            Map<String, Set<String>> dependenciesByOwner) {
        Set<String> seen = new HashSet<>(mixinModIds);
        java.util.ArrayDeque<String> open = new java.util.ArrayDeque<>(mixinModIds);
        while (!open.isEmpty()) {
            for (String dependency : dependenciesByOwner.getOrDefault(open.poll(), Set.of())) {
                if (targetModIds.contains(dependency)) return true;
                if (seen.add(dependency)) open.add(dependency);
            }
        }
        return false;
    }

    /** The layer's own mod id: a native mod that depends on it knows that the classes it hooks are the translated ones. */
    static final String LAYER_ID = "legacyconnector";

    /** The ids of the {@code [[mods]]} tables of a {@code neoforge.mods.toml}, the names the loader and other mods' dependencies know the mods by. */
    static Set<String> declaredModIds(com.electronwill.nightconfig.core.UnmodifiableConfig toml) {
        Set<String> ids = new HashSet<>();
        for (var mod : tables(toml.get(List.of("mods")))) if (mod.get(List.of("modId")) instanceof String id) ids.add(id);
        return Set.copyOf(ids);
    }

    private static final java.util.regex.Pattern MODERN_ID = java.util.regex.Pattern.compile("\"modernId\"\\s*:\\s*\"([^\"]+)\"");

    /**
     * Hosted mods that load as {@code <id>_legacy} because a native jar names their id: that id by the one they load under. The loader renames a mod for any
     * jar that names it, also when no mod has the id, and stops when that jar depends on the layer: an add-on's author can only write the plain id.
     *
     * @param legacyMods the content of {@link #LEGACY_MODS}
     */
    static Map<String, String> renamedIds(String legacyMods, Set<String> loaderIds) {
        Map<String, String> result = new HashMap<>();
        for (var m = MODERN_ID.matcher(legacyMods); m.find(); )
            for (String id : loaderIds)
                if (id.startsWith(m.group(1) + "_legacy") && id.substring(m.group(1).length() + 7).chars().allMatch(Character::isDigit)) result.put(id, m.group(1));
        return result;
    }

    /** The ids a dependency can name a hosted jar's mods by: those they load under, and the plain id of a renamed one unless a native mod has it. */
    static Set<String> hostedNames(Set<String> loaderIds, Map<String, String> renamed, Set<String> nativeIds) {
        Set<String> names = new HashSet<>(loaderIds);
        for (var e : renamed.entrySet()) if (!nativeIds.contains(e.getValue())) names.add(e.getValue());
        return names;
    }

    /**
     * What each mod of a {@code neoforge.mods.toml} needs or works with: the {@code required} and {@code optional} dependencies of its own {@code [[mods]]}
     * ids. Tables of other ids, and mods named as {@code incompatible} or {@code discouraged}, are left out.
     */
    static Map<String, Set<String>> nativeDependencies(com.electronwill.nightconfig.core.UnmodifiableConfig toml) {
        Map<String, Set<String>> result = new HashMap<>();
        for (String owner : declaredModIds(toml)) {
            Set<String> ids = new HashSet<>();
            for (var dependency : tables(toml.get(List.of("dependencies", owner)))) {
                if (!(dependency.get(List.of("modId")) instanceof String id)) continue;
                String type = dependency.get(List.of("type")) instanceof String t ? t.toLowerCase(java.util.Locale.ROOT) : "required";
                if (type.equals("required") || type.equals("optional")) ids.add(id);
            }
            if (!ids.isEmpty()) result.put(owner, Set.copyOf(ids));
        }
        return Map.copyOf(result);
    }

    private static List<com.electronwill.nightconfig.core.UnmodifiableConfig> tables(Object value) {
        List<com.electronwill.nightconfig.core.UnmodifiableConfig> out = new ArrayList<>();
        if (value instanceof List<?> list) for (Object o : list) if (o instanceof com.electronwill.nightconfig.core.UnmodifiableConfig c) out.add(c);
        return out;
    }

    static com.electronwill.nightconfig.core.UnmodifiableConfig toml(String text) {
        return new com.electronwill.nightconfig.toml.TomlParser().parse(text);
    }

    /**
     * Whether a native jar's mixins are written for a hosted mod: one mod of the jar depends on the layer AND on a mod the target class ships with. One of
     * the two is not enough: an add-on of the mod's modern port names the port's id too, and its mixins fit the port's classes of the same names.
     */
    static boolean writtenForHosted(Map<String, Set<String>> dependenciesOfNativeJar, Set<String> targetModIds) {
        for (Set<String> ids : dependenciesOfNativeJar.values())
            if (ids.contains(LAYER_ID) && !java.util.Collections.disjoint(ids, targetModIds)) return true;
        return false;
    }

    /**
     * {@link #writtenForHosted(Map, Set)} for the jars at two roots. A hosted jar's libraries count as part of it ({@link #shippedWith}); a native jar
     * speaks for itself only, wherever it is nested, as the jar around it says nothing about its mixins.
     */
    static boolean writtenForHosted(String mixinRoot, String targetRoot, Map<String, Map<String, Set<String>>> nativeDependencies, Map<String, Set<String>> hostedIds) {
        Map<String, Set<String>> mods = nativeDependencies.get(mixinRoot);
        return mods != null && writtenForHosted(mods, shippedWith(targetRoot, hostedIds));
    }

    /** The log line for a mixin config that was kept off a hosted class: what was skipped, and what its mod has to declare to get it applied. */
    static String skippedMessage(String config, String className, Set<String> targetModIds, boolean nativeJar) {
        String skipped = "Mixins of " + config + " are not applied to " + className.replace('/', '.') + ": the class belongs to a translated legacy mod";
        if (targetModIds.isEmpty()) return skipped + " whose jar names no mod id a dependency could name";
        // a renamed mod loses its suffix once the add-on names the layer, so the plain id is the one to declare
        String ids = targetModIds.stream().filter(id -> !id.matches(".+_legacy\\d*") || !targetModIds.contains(id.replaceFirst("_legacy\\d*$", ""))).sorted().map(id -> '"' + id + '"').collect(java.util.stream.Collectors.joining(" or "));
        return skipped + (nativeJar
                ? ". If they are written for it, declare dependencies (required or optional) on both \"" + LAYER_ID + "\" and " + ids + " in neoforge.mods.toml"
                : ", and the mod of these mixins declares no dependency on " + ids);
    }

    private static Set<String> provenanceModIds(String json) {
        Matcher mods = PROVENANCE_MODS.matcher(json);
        if (!mods.find()) return Set.of();
        Matcher ids = PROVENANCE_MOD_ID.matcher(mods.group(1));
        Set<String> result = new HashSet<>();
        while (ids.find()) result.add(ids.group(1).trim().toLowerCase(java.util.Locale.ROOT));
        return Set.copyOf(result);
    }

    private static String read(URL url) throws IOException {
        try (InputStream in = url.openStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * The mods a jar ships with: its own mod ids and those of every jar it is nested in (jar-in-jar). Forge loads a mod's nested library
     * with it, so a mod that declares the outer mod as a dependency also builds on the libraries inside it (a mixin on a class of a
     * library nested in a declared dependency's jar). A nested jar's root names its container: {@code <outer>_/META-INF/jarjar/<inner>!/}
     * is inside {@code <outer>!/}.
     */
    static Set<String> shippedWith(String jarRoot, Map<String, Set<String>> modIdsByRoot) {
        Set<String> ids = new java.util.HashSet<>();
        String root = jarRoot;
        while (true) {
            Set<String> own = modIdsByRoot.get(root);
            if (own != null) ids.addAll(own);
            int nested = root.lastIndexOf(JAR_IN_JAR);
            if (nested <= 0) return ids;
            root = root.substring(0, nested) + "!/";
        }
    }

    private static final String JAR_IN_JAR = "_/META-INF/jarjar/";

    /** System property set when a legacy mod's mixin applied to the section rebuild task (read by RebuildTaskLegacy1201Mixin). */
    public static final String LEGACY_REBUILD_TASK = "legacyconnector.legacyRebuildTask";
    /** System property set when a legacy mod's mixin applied to the sprite loader (read by SpriteLoaderLegacy1201Mixin). */
    public static final String LEGACY_SPRITE_LOADER = "legacyconnector.legacySpriteLoader";
    /** Set when a legacy mod's mixin applied to the texture atlas: 1.19.2's atlas points run (TextureAtlasLegacy1192Mixin, SpriteLoaderLegacy1201Mixin). */
    public static final String LEGACY_TEXTURE_ATLAS = "legacyconnector.legacyTextureAtlas";
    /** Set when a legacy mod's mixin applied to 1.16-1.19.2's folder pack: pack folders open as it (FolderPacksLegacy1182Mixin). */
    public static final String LEGACY_FOLDER_PACK = "legacyconnector.legacyFolderPack";
    /** Set when a legacy mod's mixin applied to InteractWithDoor: mobs get 1.18.2's door behavior, which runs the hooked start (InteractWithDoorLegacy1182Mixin). */
    public static final String LEGACY_INTERACT_WITH_DOOR = "legacyconnector.legacyInteractWithDoor";
    private static final Map<String, String> LEGACY_COPIES = Map.of(
            "net/minecraft/world/entity/ai/behavior/InteractWithDoor", LEGACY_INTERACT_WITH_DOOR,
            "org/kylebeep/legacyconnector/v1_16_5/migrate/FolderPackResources1165", LEGACY_FOLDER_PACK,
            "net/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection$RebuildTask", LEGACY_REBUILD_TASK,
            "net/minecraft/client/renderer/texture/SpriteLoader", LEGACY_SPRITE_LOADER,
            "net/minecraft/client/renderer/texture/TextureAtlas", LEGACY_TEXTURE_ATLAS);

    private static String root(String url, String resource) {
        return url.endsWith(resource) ? url.substring(0, url.length() - resource.length()) : url;
    }

    private static ClassLoader contextClassLoader() {
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        return cl == null ? LegacyMixinPlugin.class.getClassLoader() : cl;
    }

    /**
     * The dropped entries of a {@code mixin-dropped.txt}: every line after the summary line, except the neutralised members (they still answer), the
     * rerouted shadows (they work through the migration helpers) and the closing note about absent classes.
     */
    /** Dropped mixin injections found while the mixin transformer ran (owner, MIXIN_DROPPED text); recorded by {@link #recordDroppedInjections()}. */
    private static final java.util.Queue<String[]> PENDING_DROPS = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /**
     * Records the queued dropped injections in the degraded-behaviour summary and the problems report. Called outside any class transform (the runtime
     * mod's constructor, and again later for anything a later scan found).
     */
    public static void recordDroppedInjections() {
        for (String[] hook; (hook = LambdaSelector.REFUSED.poll()) != null; ) {
            URL url = contextClassLoader().getResource(hook[0]);
            Set<String> ids = url == null ? null : Extension.modIdsByRoot.get(root(url.toString(), hook[0]));
            org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.MIXIN_DROPPED,
                    ids == null || ids.isEmpty() ? hook[1] : new java.util.TreeSet<>(ids).first(), hook[1] + ": " + hook[2],
                    "the lambda cannot be told from the others in this NeoForge build");
        }
        for (String[] hook; (hook = UnappliedHooks.LOST.poll()) != null; ) {
            URL url = contextClassLoader().getResource(hook[0]);
            Set<String> ids = url == null ? null : Extension.modIdsByRoot.get(root(url.toString(), hook[0]));
            String owner = ids == null || ids.isEmpty() ? hook[1] : new java.util.TreeSet<>(ids).first();
            String subject = hook[1] + "." + UnappliedHooks.plain(hook[3]) + " into " + hook[2].replace('/', '.');
            org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.MIXIN_DROPPED,
                    owner, subject, "the hook finds no place in the 1.21.1 method, which no longer makes the call (or read) it names");
            org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.MIXIN, owner,
                    "mixin hooks without a place in 1.21.1's methods", subject);
        }
        for (String[] drop; (drop = PENDING_DROPS.poll()) != null; ) {
            String owner = drop[0];
            String text = drop[1];
            int nl = text.indexOf((char) 10);
            // a file that lists only rerouted shadows (no drop, no neutralised member) names no loss: nothing for the degraded summary
            if (droppedEntries(text).isEmpty() && !text.contains((char) 10 + "neutralised ")) continue;
            org.kylebeep.legacyconnector.core.degraded.Degraded.note(org.kylebeep.legacyconnector.core.degraded.Degraded.Category.MIXIN, owner,
                    "mixin injections dropped at translation", compactDropSummary(nl < 0 ? text : text.substring(0, nl)));
            // every dropped injection, injection point and mixin class is also a loss of that mod in the problems report (one place for all drops)
            for (String entry : droppedEntries(text))
                org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.MIXIN_DROPPED,
                        owner, entry, "dropped at translation");
        }
    }

    /**
     * The summary line of a file's drops for the degraded report, which keeps 200 characters of a message: the counts and the examples, without the
     * explanation between them (the category already says it; the log keeps the full sentence). Before, the cut fell before the first example.
     */
    static String compactDropSummary(String line) {
        int why = line.indexOf(" (their ");
        int eg = line.indexOf(", e.g. ");
        if (why < 0) return line;
        String counts = line.substring(0, why).replace(" were dropped at translation", " dropped");
        return eg < why ? counts : counts + "; e.g. " + line.substring(eg + ", e.g. ".length());
    }

    static java.util.List<String> droppedEntries(String text) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String[] lines = text.split("\\R");
        for (int i = 1; i < lines.length; i++) {
            String l = lines[i].trim();
            if (l.isEmpty() || l.startsWith("neutralised ") || l.startsWith("rerouted ") || l.startsWith("covered ") || l.matches("\\d+ member\\(s\\)/class\\(es\\) mention .*")) continue;
            out.add(l);
        }
        return out;
    }

    private static final class Extension implements IExtension {
        private final ConcurrentHashMap<String, Boolean> legacyRoots = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, List<String>> pendingChecks = new ConcurrentHashMap<>();
        /** Per class being transformed, the translated mixins on it and their configs ({@link UnappliedHooks}). */
        private final ConcurrentHashMap<String, Map<String, String>> pendingHooks = new ConcurrentHashMap<>();
        /** Shim classes a legacy mod's mixin changed, whose frames {@link #export} computes again. */
        private final Set<String> pendingFrames = ConcurrentHashMap.newKeySet();
        private static final ConcurrentHashMap<String, Set<String>> modIdsByRoot = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, Map<String, Set<String>>> dependenciesByRoot = new ConcurrentHashMap<>();
        /** Translated jars: the ids a dependency can name their mods by ({@link #hostedNames}), which can differ from the legacy ids in {@link #modIdsByRoot}. */
        private final ConcurrentHashMap<String, Set<String>> loaderIdsByRoot = new ConcurrentHashMap<>();
        /** Native jars with a mod that depends on the layer: {@link #nativeDependencies}. */
        private final ConcurrentHashMap<String, Map<String, Set<String>>> nativeDependenciesByRoot = new ConcurrentHashMap<>();
        /** Mixin configs a skip was logged for. */
        private final Set<String> skipLogged = ConcurrentHashMap.newKeySet();
        private volatile boolean rootsScanned;
        private java.lang.reflect.Field mixinsField;
        /** Lets the layer's hooks stand where a mod replaces the hooked method ({@link ReplacedTargets}). */
        private final ReplacedTargets replacedTargets = new ReplacedTargets();
        /** Lets a mod's overwrite be narrower than a method an old mod's access transformer widened. */
        private final NarrowOverwrites narrowOverwrites = new NarrowOverwrites();

        @Override
        public boolean checkActive(MixinEnvironment environment) {
            return true;
        }

        @Override
        public void preApply(ITargetClassContext context) {
            // the first mixin application: Mixin is in its DEFAULT phase, classes loaded from now on get their mixins
            org.kylebeep.legacyconnector.core.perf.ClassPreloader.start(LegacyMixinPlugin.class);
            try {
                String name = context.getClassNode().name;
                boolean legacy = isLegacy(name);
                if (mixinsField == null) {
                    // TargetClassContext keeps the mixins to apply in its mixins set (no getter in this Mixin version)
                    for (Class<?> c = context.getClass(); c != null && mixinsField == null; c = c.getSuperclass()) {
                        try {
                            mixinsField = c.getDeclaredField("mixins");
                        } catch (NoSuchFieldException ignored) {
                            // next superclass
                        }
                    }
                    if (mixinsField == null) throw new NoSuchFieldException("mixins in " + context.getClass().getName());
                    mixinsField.setAccessible(true);
                }
                Collection<?> mixins = (Collection<?>) mixinsField.get(context);
                int before = mixins.size();
                int[] dependencyMixinsAllowed = {0};
                // Native mixins must not leak onto translated classes. A translated mod's own mixins are also isolated,
                // except when its generated NeoForge metadata explicitly declares the target mod as a dependency.
                mixins.removeIf(m -> {
                    String config = ((IMixinInfo) m).getConfig().getName();
                    // what a legacy coremod added to a Minecraft class (generated by the loader's CoremodAdditionMixins) belongs on the legacy API class
                    if (config.startsWith(LEGACY_PREFIX) && config.endsWith(ADDITIONS_SUFFIX) && name.startsWith("legacyconnector/v")) return false;
                    // a translated mod's mixin on a vanilla class (Wolf Armor and Storage on EntityWolf) targets the legacy API class that stands
                    // in for it; the loader keeps only those whose shadows and injection targets the API class has (LegacyMixinConfigs)
                    if (config.startsWith(LEGACY_PREFIX) && name.startsWith("legacyconnector/v")) return false;
                    if (config.startsWith(LEGACY_PREFIX)) return !legacy;
                    // a listed native mixin written for the modern build of the hosted mod, when the hosted class has its shape (compat, mod-specific)
                    if (legacy && org.kylebeep.legacyconnector.mixinplugin.compat.NativeMixinsOnHostedClasses.allowed(((IMixinInfo) m).getClassName(),
                            ((IMixinInfo) m).getClassNode(0), name, context.getClassNode())) return false;
                    if (legacy && !config.startsWith("legacyconnector") && !sameJar(name, config)) {
                        if (declaredDependency(name, config) || legacyModOnLegacyLibrary(name, config)) {
                            dependencyMixinsAllowed[0]++;
                            return false;
                        }
                        logSkipped(name, config);
                        return true;
                    }
                    return false;
                });
                Set<String> capturing = new HashSet<>();
                Map<String, String> translatedMixins = new HashMap<>();
                for (Object entry : mixins) {
                    IMixinInfo mixin = (IMixinInfo) entry;
                    String config = mixin.getConfig().getName();
                    if (config.startsWith(LEGACY_PREFIX)) AsmMixinMetadata.prepare(mixin);
                    boolean translated = config.startsWith(LEGACY_PREFIX) || fromTranslatedJar(config);
                    if (translated) translatedMixins.put(mixin.getClassName(), config);
                    if (translated) capturing.addAll(LocalCaptureFrames.capturing(mixin.getClassNode(0)));
                    // a method the class only inherits in 1.21.1, hooked inside its body: the class gets a copy of the inherited body before any mixin applies
                    if (translated) InheritedBodies.apply(context.getClassNode(), mixin.getClassNode(0), InheritedBodies::readClass);
                    // a put-back that takes 1.20.1's path only when a legacy mixin hooks it (Sheep.onSheared, ...) asks LegacyHookTargets
                    if (translated && LegacyHookTargets.watched(name)) LegacyHookTargets.record(name, mixin.getClassNode(0));
                    // a mod changes a hit by changing the amount in actuallyHurt, which 1.21.1 reads for such classes only (HurtAmount1201)
                    if (translated) LegacyHookTargets.recordHit(name, mixin.getClassNode(0));
                }
                if (!translatedMixins.isEmpty()) pendingHooks.put(name, translatedMixins);
                // a put-back on another mod's class (JEI's fluid helper) is applied only when a translated mixin hooks what it puts back: without
                // one the class stays as its mod built it (the put-back's own code once failed verification on a JEI build and JEI did not load)
                if (LegacyHookTargets.watched(name)) {
                    int all = mixins.size();
                    mixins.removeIf(m -> {
                        String mixinName = ((IMixinInfo) m).getClassName();
                        if (LegacyHookTargets.keep(mixinName)) return false;
                        System.out.println("[LegacyConnector] put-back " + mixinName.substring(mixinName.lastIndexOf('.') + 1) + " not applied to "
                                + name.replace('/', '.') + ": no translated mixin hooks the method it restores");
                        return true;
                    });
                    before -= all - mixins.size();
                }
                // a translated mod's local captures must see every local in scope (Mixin miscounts CHOP frames: LocalCaptureFrames)
                LocalCaptureFrames.prepare(context.getClassInfo(), context.getClassNode(), capturing);
                for (Object entry : capturing.isEmpty() ? List.of() : List.copyOf(mixins)) {
                    if (!translatedMixins.containsKey(((IMixinInfo) entry).getClassName())) continue;
                    try {
                        MovedLocals.prepare((IMixinInfo) entry, context.getClassNode());
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                        System.err.println("[LegacyConnector] " + ((IMixinInfo) entry).getClassName() + ": moved local variables not looked for: " + e);
                    }
                }
                replacedTargets.prepare(context.getClassNode(), mixins);
                List<ClassNode> nodes = new ArrayList<>();
                for (Object entry : mixins) nodes.add(((IMixinInfo) entry).getClassNode(0));
                narrowOverwrites.prepare(context.getClassNode(), nodes);
                if (mixins.size() != before) {
                    System.out.println("[LegacyConnector] skipped " + (before - mixins.size()) + " unrelated mixin(s) on "
                            + (legacy ? "legacy" : "non-legacy") + " class " + name.replace('/', '.'));
                }
                if (dependencyMixinsAllowed[0] > 0) {
                    System.out.println("[LegacyConnector] allowed " + dependencyMixinsAllowed[0]
                            + " cross-mod mixin(s) on " + name.replace('/', '.') + " through declared mod dependencies");
                }
            } catch (Throwable t) {
                System.err.println("[LegacyConnector] legacy-class mixin guard failed: " + t);
            }
        }

        /**
         * A mod's mixin config targeting a class of its own jar is allowed. Otherwise, a cross-mod mixin is allowed
         * only when the config-owning legacy mod declares the class-owning legacy mod as a dependency, itself or through another legacy mod, or when
         * the config-owning native mod is {@link #writtenForHosted written for it}.
         */
        private boolean declaredDependency(String internalName, String config) {
            try {
                ClassLoader cl = contextClassLoader();
                URL classUrl = cl.getResource(internalName + ".class");
                URL configUrl = cl.getResource(config);
                if (classUrl == null || configUrl == null) return false;
                String targetRoot = root(classUrl.toString(), internalName + ".class");
                String mixinRoot = root(configUrl.toString(), config);
                Set<String> mixinIds = modIdsByRoot.get(mixinRoot);
                if (mixinIds == null) return writtenForHosted(mixinRoot, targetRoot, nativeDependenciesByRoot, loaderIdsByRoot);
                Map<String, Set<String>> dependencies = new HashMap<>();
                dependenciesByRoot.values().forEach(dependencies::putAll);
                return LegacyMixinPlugin.declaresDependency(mixinIds, LegacyMixinPlugin.shippedWith(targetRoot, modIdsByRoot), dependencies);
            } catch (RuntimeException e) {
                return false;
            }
        }

        /** One line for each config, at the first hosted class it is kept off. */
        private void logSkipped(String internalName, String config) {
            if (!skipLogged.add(config)) return;
            try {
                ClassLoader cl = contextClassLoader();
                URL classUrl = cl.getResource(internalName + ".class");
                Set<String> ids = classUrl == null ? Set.of() : shippedWith(root(classUrl.toString(), internalName + ".class"), loaderIdsByRoot);
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Mixin").info(skippedMessage(config, internalName, ids, !fromTranslatedJar(config)));
            } catch (RuntimeException e) {
                // the line is a hint only
            }
        }

        /**
         * A translated mod's mixin on a class of a translated LIBRARY jar (a jar-in-jar library that declares no mod, as Registrate): Forge 1.20.1 applied it,
         * and the mod cannot declare a library as a dependency (GTCEu's accessor of {@code RegistrateDataProvider.TYPES}). A native mod's mixin stays off.
         */
        private boolean legacyModOnLegacyLibrary(String internalName, String config) {
            try {
                ClassLoader cl = contextClassLoader();
                URL classUrl = cl.getResource(internalName + ".class");
                URL configUrl = cl.getResource(config);
                if (classUrl == null || configUrl == null) return false;
                String targetRoot = root(classUrl.toString(), internalName + ".class");
                String mixinRoot = root(configUrl.toString(), config);
                return LegacyMixinPlugin.libraryMixinAllowed(legacyRoots.containsKey(mixinRoot), legacyRoots.containsKey(targetRoot), modIdsByRoot.containsKey(targetRoot));
            } catch (RuntimeException e) {
                return false;
            }
        }

        /** The mixin config comes from a translated jar (one with legacy provenance). */
        private boolean fromTranslatedJar(String config) {
            try {
                ClassLoader cl = contextClassLoader();
                if (!rootsScanned) scan(cl);
                URL configUrl = cl.getResource(config);
                return configUrl != null && legacyRoots.containsKey(root(configUrl.toString(), config));
            } catch (Exception e) {
                return false;
            }
        }

        private boolean sameJar(String internalName, String config) {
            try {
                ClassLoader cl = contextClassLoader();
                URL classUrl = cl.getResource(internalName + ".class");
                URL configUrl = cl.getResource(config);
                if (classUrl == null || configUrl == null) return false;
                return root(classUrl.toString(), internalName + ".class").equals(root(configUrl.toString(), config));
            } catch (RuntimeException e) {
                return false;
            }
        }

        private boolean isLegacy(String internalName) throws Exception {
            ClassLoader cl = contextClassLoader();
            URL url = cl.getResource(internalName + ".class");
            if (url == null) return false;
            String u = url.toString();
            if (!rootsScanned) scan(cl);
            for (String root : legacyRoots.keySet()) if (u.startsWith(root)) return true;
            return false;
        }

        /** A 1.20.1 mod whose mixin injections the translator dropped (target gone or reshaped in 1.21.1): one line per mod in the degraded-behaviour summary. */
        private void noteDroppedInjections(ClassLoader cl) {
            try {
                Enumeration<URL> dropped = cl.getResources(MIXIN_DROPPED);
                while (dropped.hasMoreElements()) {
                    URL url = dropped.nextElement();
                    String value = url.toString();
                    if (!value.endsWith(MIXIN_DROPPED)) continue;
                    Set<String> ids = modIdsByRoot.get(root(value, MIXIN_DROPPED));
                    String owner = ids == null || ids.isEmpty() ? value : new java.util.TreeSet<>(ids).first();
                    // queued, not recorded: this runs inside a mixin transform, and loading the report classes here re-enters the transformer
                    // (ReEntrantTransformerError, which failed the whole scan and with it the isolation guard on every later target)
                    PENDING_DROPS.add(new String[] {owner, read(url)});
                }
            } catch (IOException | RuntimeException | LinkageError ignored) {
                // diagnostics only
            }
        }

        /** {@link #renamedIds} of the translated jars that have any; the files are read only when an id looks renamed. */
        private Map<String, Map<String, String>> renamedByRoot(ClassLoader cl) {
            Map<String, Map<String, String>> result = new HashMap<>();
            if (loaderIdsByRoot.values().stream().flatMap(Set::stream).noneMatch(id -> id.contains("_legacy"))) return result;
            try {
                Enumeration<URL> files = cl.getResources(LEGACY_MODS);
                while (files.hasMoreElements()) {
                    URL url = files.nextElement();
                    String jarRoot = root(url.toString(), LEGACY_MODS);
                    Set<String> loaderIds = loaderIdsByRoot.getOrDefault(jarRoot, Set.of());
                    if (loaderIds.stream().noneMatch(id -> id.contains("_legacy"))) continue;
                    Map<String, String> ids = renamedIds(read(url), loaderIds);
                    if (!ids.isEmpty()) result.put(jarRoot, ids);
                }
            } catch (IOException | RuntimeException ignored) {
                // the mods are known by the ids they load under
            }
            return result;
        }

        private synchronized void scan(ClassLoader cl) throws Exception {
            if (rootsScanned) return;
            Enumeration<URL> provenance = cl.getResources(PROVENANCE);
            while (provenance.hasMoreElements()) {
                URL url = provenance.nextElement();
                String value = url.toString();
                if (!value.endsWith(PROVENANCE)) continue;
                String jarRoot = root(value, PROVENANCE);
                legacyRoots.put(jarRoot, Boolean.TRUE);
                try {
                    Set<String> ids = provenanceModIds(read(url));
                    if (!ids.isEmpty()) modIdsByRoot.put(jarRoot, ids);
                } catch (IOException ignored) {
                    // A missing provenance payload still marks the jar as legacy; it simply cannot authorize cross-mod mixins.
                }
            }

            noteDroppedInjections(cl);

            List<String> nativeTomls = new ArrayList<>();
            Enumeration<URL> metadata = cl.getResources(NEOFORGE_MODS);
            while (metadata.hasMoreElements()) {
                URL url = metadata.nextElement();
                String value = url.toString();
                if (!value.endsWith(NEOFORGE_MODS)) continue;
                String jarRoot = root(value, NEOFORGE_MODS);
                try {
                    String text = read(url);
                    boolean translated = legacyRoots.containsKey(jarRoot);
                    Set<String> ids = modIdsByRoot.get(jarRoot);
                    if (ids != null && !ids.isEmpty()) dependenciesByRoot.put(jarRoot, parseDeclaredDependencies(text, ids));
                    if (translated) {
                        Set<String> loaderIds = declaredModIds(toml(text));
                        loaderIdsByRoot.put(jarRoot, loaderIds);
                    } else {
                        nativeTomls.add(text);
                        if (text.contains(LAYER_ID)) nativeDependenciesByRoot.put(jarRoot, nativeDependencies(toml(text)));
                    }
                } catch (IOException | RuntimeException ignored) {
                    // Keep the isolation rule when metadata cannot be read.
                }
            }
            Map<String, Map<String, String>> renamed = renamedByRoot(cl);
            if (!renamed.isEmpty()) {
                Set<String> nativeIds = new HashSet<>();
                for (String text : nativeTomls) {
                    if (renamed.values().stream().noneMatch(r -> r.values().stream().anyMatch(text::contains))) continue;
                    try {
                        nativeIds.addAll(declaredModIds(toml(text)));
                    } catch (RuntimeException ignored) {
                        // the loader refuses such a file
                    }
                }
                renamed.forEach((root, ids) -> loaderIdsByRoot.computeIfPresent(root, (r, loaderIds) -> hostedNames(loaderIds, ids, nativeIds)));
            }
            rootsScanned = true;
        }

        @Override
        public void postApply(ITargetClassContext context) {
            try {
                replacedTargets.restore();
                narrowOverwrites.restore(context.getClassNode());
                if (mixinsField == null) return;
                List<String> ours = null;
                for (Object m : (Collection<?>) mixinsField.get(context)) {
                    IMixinInfo info = (IMixinInfo) m;
                    if (MixinSelfCheck.CONFIGS.contains(info.getConfig().getName())) {
                        if (ours == null) ours = new ArrayList<>();
                        ours.add(info.getClassName().replace('.', '/'));
                    }
                }
                // MixinExtras applies WrapOperation/ModifyExpressionValue/WrapMethod injections in its own postApply, possibly after this one: the scan waits for export()
                if (ours != null) pendingChecks.put(context.getClassNode().name, ours);
            } catch (Throwable t) {
                // the self check must never disturb class loading
            }
            noteLegacyRebuildTask(context);
            noteLegacyFrames(context);
        }

        /**
         * A legacy mod's mixin applied to a class whose 1.20.1 method the layer puts back as a copy that 1.21.1 does not call by itself (the section
         * rebuild task's {@code compile}, the sprite loader's {@code loadSprite}, 1.19.2's atlas points): the game goes through that copy
         * ({@link #LEGACY_REBUILD_TASK}, {@link #LEGACY_SPRITE_LOADER}, {@link #LEGACY_TEXTURE_ATLAS}). Without one the 1.21.1 code runs as it is.
         */
        private void noteLegacyRebuildTask(ITargetClassContext context) {
            try {
                String property = mixinsField == null ? null : LEGACY_COPIES.get(context.getClassNode().name);
                if (property == null) return;
                for (Object m : (Collection<?>) mixinsField.get(context))
                    if (isLegacy(((IMixinInfo) m).getClassName().replace('.', '/'))) {
                        System.setProperty(property, "true");
                        return;
                    }
            } catch (Throwable t) {
                // never disturb class loading; the vanilla compile stays
            }
        }

        /**
         * A shim class that a legacy mod's mixin changed gets its stack map frames computed again. A 1.12 mixin injects into the shim's code,
         * which is not the code the mixin was written against, and the frames the application left can disagree with the instructions
         * (a RETURN injection in World.getCollisionBoxes left a frame with the return value on the stack where the stack is empty: VerifyError).
         * The frames are computed from the instructions; when that fails the class is left as it was.
         *
         * <p>Only noted here, done in {@link #export}: the new frames come with new method nodes, and MixinExtras runs its late injectors
         * ({@code @WrapOperation}, {@code @ModifyExpressionValue}, {@code @WrapWithCondition}) and completes captured locals ({@code @Local})
         * in its own postApply, on the nodes it noted while the mixins were applied. Replaced before that, the class lost those hooks, and the
         * bridge of a handler with a {@code @Local} was left half made (VerifyError in EntityArrow, #717).
         */
        private void noteLegacyFrames(ITargetClassContext context) {
            try {
                org.objectweb.asm.tree.ClassNode node = context.getClassNode();
                if (node == null || !node.name.startsWith("legacyconnector/") || mixinsField == null) return;
                boolean legacyMixin = false;
                for (Object m : (Collection<?>) mixinsField.get(context)) {
                    if (isLegacy(((IMixinInfo) m).getClassName().replace('.', '/'))) {
                        legacyMixin = true;
                        break;
                    }
                }
                if (legacyMixin) pendingFrames.add(node.name);
            } catch (Throwable t) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Mixin").debug("Frames of {} kept as the mixins left them: {}",
                        context.getClassNode() == null ? "?" : context.getClassNode().name, t.toString());
            }
        }

        private static void recomputeFrames(org.objectweb.asm.tree.ClassNode node) {
            try {
                org.objectweb.asm.ClassWriter writer = new ResourceFramesWriter(contextClassLoader());
                node.accept(writer);
                org.objectweb.asm.tree.ClassNode fresh = new org.objectweb.asm.tree.ClassNode();
                new org.objectweb.asm.ClassReader(writer.toByteArray()).accept(fresh, org.objectweb.asm.ClassReader.EXPAND_FRAMES);
                java.util.Map<String, org.objectweb.asm.tree.MethodNode> byKey = new java.util.HashMap<>();
                for (var m : fresh.methods) byKey.put(m.name + m.desc, m);
                for (int i = 0; i < node.methods.size(); i++) {
                    var old = node.methods.get(i);
                    var recomputed = byKey.get(old.name + old.desc);
                    if (recomputed != null) node.methods.set(i, recomputed);
                }
            } catch (Throwable t) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Mixin").debug("Frames of {} kept as the mixins left them: {}", node.name, t.toString());
            }
        }

        /** Mixin calls this after every extension's postApply. */
        @Override
        public void export(MixinEnvironment env, String name, boolean force, ClassNode classNode) {
            if (pendingFrames.remove(classNode.name)) recomputeFrames(classNode);
            try {
                List<String> ours = pendingChecks.remove(classNode.name);
                if (ours != null) MixinSelfCheck.record(classNode, ours);
                Map<String, String> translated = pendingHooks.remove(classNode.name);
                if (translated != null) UnappliedHooks.look(classNode, translated);
            } catch (Throwable t) {
                // the self check must never disturb class loading
            }
        }
    }

    /**
     * Computes frames while classes are being transformed: the hierarchy is read from class files as resources (never by loading a class,
     * which could load the class being transformed); a type it cannot read merges to Object.
     */
    static final class ResourceFramesWriter extends org.objectweb.asm.ClassWriter {
        private final ClassLoader loader;
        private final java.util.Map<String, String[]> cache = new java.util.HashMap<>();

        ResourceFramesWriter(ClassLoader loader) {
            super(org.objectweb.asm.ClassWriter.COMPUTE_FRAMES | org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
            this.loader = loader;
        }

        /** {superName, "i" when an interface}, or null when the class file cannot be read. */
        private String[] info(String type) {
            return cache.computeIfAbsent(type, t -> {
                try (java.io.InputStream in = t.startsWith("java/") || t.startsWith("javax/") || t.startsWith("jdk/")
                        ? ClassLoader.getSystemResourceAsStream(t + ".class") : loader.getResourceAsStream(t + ".class")) {
                    if (in == null) return null;
                    org.objectweb.asm.ClassReader r = new org.objectweb.asm.ClassReader(in);
                    return new String[] {r.getSuperName(), (r.getAccess() & org.objectweb.asm.Opcodes.ACC_INTERFACE) != 0 ? "i" : ""};
                } catch (java.io.IOException | RuntimeException e) {
                    return null;
                }
            });
        }

        private java.util.List<String> chain(String type) {
            java.util.List<String> out = new ArrayList<>();
            for (String t = type; t != null && out.size() < 64; ) {
                out.add(t);
                String[] i = info(t);
                if (i == null) break;
                t = i[0];
            }
            return out;
        }

        @Override
        protected String getCommonSuperClass(String a, String b) {
            if (a.equals(b)) return a;
            String[] ia = info(a), ib = info(b);
            if (ia == null || ib == null || "i".equals(ia[1]) || "i".equals(ib[1])) return "java/lang/Object";
            java.util.List<String> ca = chain(a);
            for (String t : chain(b)) if (ca.contains(t)) return t;
            return "java/lang/Object";
        }
    }
}
