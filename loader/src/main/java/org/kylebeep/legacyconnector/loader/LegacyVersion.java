package org.kylebeep.legacyconnector.loader;

import java.util.List;

/**
 * A family of legacy Forge versions that share one shim API.
 *
 * <p>Every legacy mod is assigned exactly one family. All references the mod makes to Minecraft, Forge
 * or FML classes are relocated under {@link #shimPrefix()}, where the runtime half of MC Compatibility
 * provides re-implementations of the legacy API on top of NeoForge 1.21.1. Relocation (instead of
 * reusing the original package names) is required because the Java module system forbids two modules
 * from sharing a package, and packages such as {@code net.minecraft.client} exist in both worlds.</p>
 *
 * <p>Minor versions are folded into the nearest family: SRG member ids are stable across versions, so a
 * 1.10.2 mod links against the 1.12.2 shim for everything that did not change in between.</p>
 */
public enum LegacyVersion {
    /**
     * Forge 1.4.7 (6.6.x, FML 4.x): the 1.5.2 model one step back, and the last version before the package restructuring: every Minecraft class is
     * {@code net.minecraft.src.<Name>} (MCP 6.x), and ModLoader-style mods ({@code net.minecraft.src.BaseMod}, {@code mod_*}) run next to {@code @Mod}.
     * A forward version like {@link #V1_5_2}: same shim prefix and numeric-id facades, the forward tables of 1.6.4 and 1.5.2 under its own, plus
     * {@code forward/1.4.7/flat-names.tsv} ({@link org.kylebeep.legacyconnector.loader.mapping.ForwardRenames#flat}), which moves the flat names into the 1.5.2 packages first.
     * Textures are sprite-sheet indices ({@code setTextureFile}, {@code ITextureProvider}, {@code blockIndexInTexture}), not {@code Icon}s.
     */
    V1_4_7("1.4.7", "legacyconnector/v1_6_4/", "legacyconnector_synth/v1_4_7/"),
    /**
     * Forge 1.5.2 (7.8.x): the 1.6.4 model one step back. A forward version like {@link #V1_6_4}: it links against the 1.7.10 shim, shares the numeric-id facade
     * classes of 1.6.4 (its {@link #shimPrefix()} is the 1.6.4 one), takes the 1.6.4 forward tables as a fallback ({@link #forwardTableIds()}) and has its own API
     * tables ({@code legacy/1.5.2}) and synthesized classes. Differences from 1.6.4: {@code @PreInit/@Init/@PostInit} only (no {@code @EventHandler}),
     * {@code EntityLiving} is the base of every living entity (no {@code EntityLivingBase}), no attributes, textures are string paths
     * ({@code RenderEngine.bindTexture(String)}), no {@code ResourceLocation}.
     */
    V1_5_2("1.5.2", "legacyconnector/v1_6_4/", "legacyconnector_synth/v1_5_2/"),
    /**
     * Forge 1.6.4: {@code cpw.mods.fml}, {@code Block.blocksList[id]}, {@code Icon}. A forward version: its jars are linked against the 1.7.10 shim
     * ({@link #forward()}), after the class renames of {@code legacyconnector/forward/1.6.4}; the classes of its own prefixes are the numeric-id facade
     * and what the synthesizer generates from the 1.6.4 API data.
     */
    V1_6_4("1.6.4", "legacyconnector/v1_6_4/", "legacyconnector_synth/v1_6_4/"),
    /** Forge 1.7.2 - 1.7.10: {@code cpw.mods.fml}, block names + metadata, IIcon rendering. */
    V1_7_10("1.7.10", "legacyconnector/v1_7_10/", "legacyconnector_synth/v1_7_10/"),
    /** Forge 1.8 - 1.12.2: {@code net.minecraftforge.fml}, IBlockState, JSON models, registry events. */
    V1_12_2("1.12.2", "legacyconnector/v1_12_2/", "legacyconnector_synth/v1_12_2/"),
    /**
     * Forge 1.20.1: the same class model as 1.21.1, so nothing is relocated. The jar is remapped in place (SRG to Mojang names, Forge to NeoForge
     * packages) and runs as a native NeoForge mod; {@link #shimPrefix()} only holds the small facade of Forge API that 1.21.1 no longer has
     * ({@code FMLJavaModLoadingContext}, {@code DistExecutor}, ...). See {@code Forge1201Transformer}.
     */
    V1_20_1("1.20.1", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/"),
    /**
     * Minecraft Beta 1.7.3 with Risugami's ModLoader (+ ModLoaderMP) and Forge 1.0.x: {@code mod_*} classes in the default package,
     * compiled against the obfuscated game. {@code transform.BetaDeobfuscator} names the jar first (Babric intermediary + biny names, the
     * ModLoader/Forge API under {@code net/minecraft/src/}), then it is relocated like every other family.
     */
    VB1_7_3("b1.7.3", "legacyconnector/vb1_7_3/", "legacyconnector_synth/vb1_7_3/"),
    /**
     * Minecraft 1.2.5 (ModLoader / early Forge), a SOURCE version only: such a jar is rewritten to 1.4.7's obfuscation ({@code transform.Notch125To147}, the
     * Feather join of {@code :loader:genMappings125}) and hosted as {@link #V1_4_7} ({@link LegacyJar#sourceVersion} records it). Opt-in through the system
     * property {@code legacyconnector.mc125}; by default 1.2.5 jars are only detected and reported ({@link Mc125Jars}). Nothing links against a "1.2.5 shim":
     * the prefixes are the 1.4.7 ones, {@link #forward()} is 1.4.7's and it is last so the other versions keep their ordinals.
     */
    V1_2_5("1.2.5", "legacyconnector/v1_6_4/", "legacyconnector_synth/v1_4_7/"),
    /**
     * Minecraft 1.11.2 (Forge 13.20.x), a SOURCE version only: such a jar is translated as {@link #V1_12_2} ({@link LegacyJar#sourceVersion} records it, its
     * {@code version} stays 1.12.2) and additionally reads the tables of {@code legacyconnector/forward/1.11.2/} (class renames, bridge methods for old-signature
     * overrides, call redirects for {@code GameRegistry.register} and code recipes) and the 1.11.2 MCP names for the SRG ids 1.12.2 lacks
     * ({@code McpMappings#forSource}). Nothing links against a "1.11.2 shim": the prefixes are the 1.12.2 ones. Last, so the other versions keep their ordinals.
     */
    V1_11_2("1.11.2", "legacyconnector/v1_12_2/", "legacyconnector_synth/v1_12_2/"),
    /**
     * Minecraft 1.7.2 (Forge 10.12.x), a SOURCE version only: its jars have the code shape of 1.7.10 jars and are hosted on the 1.7.10 shim as they are ({@link LegacyJar#version} is
     * {@link #V1_7_10}, {@link LegacyJar#sourceVersion} is this). There is no 1.7.2 shim; the few members 1.7.10 removed or changed live on the 1.7.10 shim ({@link Mc172Jars}).
     * Last, so the other versions keep their ordinals.
     */
    V1_7_2("1.7.2", "legacyconnector/v1_7_10/", "legacyconnector_synth/v1_7_10/"),
    /**
     * Minecraft 1.9.4 (Forge 12.17.x; also 1.9 and 1.9.2 jars), a SOURCE version only: translated as {@link #V1_12_2} like {@link #V1_11_2} ({@link LegacyJar#sourceVersion}
     * records it), with the tables of {@code forward/1.9.4/} (1.9.4 to 1.10.2) in front of those of 1.10.2 and 1.11.2 ({@link #forwardTableIds()}) and the 1.9.4 MCP names
     * ({@link Mc194Jars}). No shim of its own. Last of the enum, so the other versions keep their ordinals.
     */
    V1_9_4("1.9.4", "legacyconnector/v1_12_2/", "legacyconnector_synth/v1_12_2/"),
    /**
     * Minecraft 1.19.2 (Forge 43.x), a SOURCE version only: such a jar has the class model of 1.20.1 (Mojang class names, SRG member ids) and is translated
     * in place like a {@link #V1_20_1} jar ({@link LegacyJar#version} is 1.20.1, {@link LegacyJar#sourceVersion} is this), with forward stage C
     * ({@code legacyconnector/forward/1.19.2/}: 1.19.2 to 1.20.1) in front of stage D and the 1.19.2 SRG names under the 1.20.1 ones ({@link Mc1192Jars}).
     * Last, so the other versions keep their ordinals.
     */
    V1_19_2("1.19.2", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/"),
    /**
     * Minecraft 1.18.2 (Forge 38 to 40), a SOURCE version only, like {@link #V1_19_2}: translated in place as a {@link #V1_20_1} jar with forward stage B
     * ({@code legacyconnector/forward/1.18.2/}: 1.18.2 to 1.19.2) and stage C in front of stage D, and the 1.18.2 SRG names under the 1.19.2 and 1.20.1
     * ones ({@link Mc1182Jars}). Last, so the other versions keep their ordinals.
     */
    V1_18_2("1.18.2", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/"),
    /**
     * Minecraft 1.17.1 (Forge 37), a SOURCE version only, like {@link #V1_18_2}: translated in place as a {@link #V1_20_1} jar with forward stage A2
     * ({@code legacyconnector/forward/1.17.1/}: 1.17.1 to 1.18.2) in front of stages B, C and D, and the 1.17.1 SRG names under the newer ones
     * ({@link Mc1171Jars}). Last, so the other versions keep their ordinals.
     */
    V1_17_1("1.17.1", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/"),
    /**
     * Minecraft 1.16.5 (Forge 36), a SOURCE version only, like {@link #V1_17_1}: the jar's MCP class names and {@code func_}/{@code field_} ids are first
     * renamed to Mojang's 1.16.5 names ({@code transform.Mcp1165Names}), then it is translated in place as a {@link #V1_20_1} jar with forward stage A1
     * ({@code legacyconnector/forward/1.16.5/}: 1.16.5 to 1.17.1) in front of stages A2, B, C and D ({@link Mc1165Jars}). Last, so the other versions keep
     * their ordinals.
     */
    V1_16_5("1.16.5", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/"),
    /**
     * Minecraft 1.10.2 (Forge 12.18.x), a SOURCE version only, one step further back than {@link #V1_11_2}: translated and hosted as {@link #V1_12_2} with the tables of
     * {@code legacyconnector/forward/1.11.2/} first and those of {@code legacyconnector/forward/1.10.2/} on top ({@link #forwardTableIds()}), the 1.10.2 MCP names under the
     * 1.11.2 and 1.12.2 ones, and the null-as-empty ItemStack convention ({@code transform.Forward1102}, runtime {@code v1_10_2.bridge.Redirects1102}; {@link Mc1102Jars}).
     * Last, so the other versions keep their ordinals.
     */
    V1_10_2("1.10.2", "legacyconnector/v1_12_2/", "legacyconnector_synth/v1_12_2/"),
    /**
     * Minecraft 1.8.9 (Forge 11.15.x; 1.8 and 1.8.8 jars too), a SOURCE version only, like {@link #V1_11_2}: translated as {@link #V1_12_2} ({@link LegacyJar#sourceVersion}
     * records it) through the chain of forward tables 1.8.9 to 1.9.4 (its own, {@code legacyconnector/forward/1.8.9/}), then the 1.9.4, 1.10.2 and 1.11.2 stages, with the
     * 1.8.9 MCP names under the 1.12.2 ones ({@link Mc189Jars}). Last, so the other versions keep their ordinals.
     */
    V1_8_9("1.8.9", "legacyconnector/v1_12_2/", "legacyconnector_synth/v1_12_2/"),
    /**
     * Minecraft 1.3.2 (also 1.3.1 once its table exists; ModLoader / Forge 4.x with FML), a SOURCE version only like {@link #V1_2_5}: the jar is rewritten to 1.4.7's obfuscation
     * ({@code transform.Notch125To147} with the table {@code mappings/1.3.2/notch-to-147.tsv} of {@code :loader:genMappings125}) and hosted as {@link #V1_4_7}.
     * Toggle {@code versions.minecraft132} ({@link Mc132Jars}). Declared last so the other ordinals stay.
     */
    V1_3_2("1.3.2", "legacyconnector/v1_6_4/", "legacyconnector_synth/v1_4_7/"),
    /**
     * Minecraft 1.15.2 (Forge 31; Forge 29 to 31 jars), a SOURCE version only, one stage in front of {@link #V1_16_5}: the jar's MCP class names and ids are renamed to
     * Mojang's 1.15.2 names ({@code transform.Mcp1165Names.get("1.15.2")}), then it is translated in place as a {@link #V1_20_1} jar with forward stage A0
     * ({@code legacyconnector/forward/1.15.2/}: 1.15.2 to 1.16.5) in front of stages A1, A2, B, C and D ({@link Mc1152Jars}). Last, so the other versions keep their ordinals.
     */
    V1_15_2("1.15.2", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/"),
    /**
     * Minecraft 1.14.4 (Forge 28; Forge 25 to 28 jars), a SOURCE version only, one stage in front of {@link #V1_15_2}: the jar's MCP class names and ids are renamed to
     * Mojang's 1.14.4 names ({@code transform.Mcp1165Names.get("1.14.4")}), then it is translated in place as a {@link #V1_20_1} jar with forward stage Z0
     * ({@code legacyconnector/forward/1.14.4/}: 1.14.4 to 1.15.2) in front of stages A0 to D ({@link Mc1144Jars}). Last, so the other versions keep their ordinals.
     */
    V1_14_4("1.14.4", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/"),
    /**
     * Minecraft 1.1 (ModLoader, ModLoaderMP, Forge 1.x/2.x), a SOURCE version only, one release before {@link #V1_2_5} and hosted the same way: renamed to 1.4.7's obfuscation
     * ({@code transform.Notch125To147} with the table of {@code :loader:genMappings11}) and hosted as {@link #V1_4_7} ({@link McEarlyJars}).
     */
    V1_1("1.1", "legacyconnector/v1_6_4/", "legacyconnector_synth/v1_4_7/"),
    /** Minecraft 1.0.0 (and 1.0.1 server builds), a SOURCE version only, hosted like {@link #V1_1} (table of {@code :loader:genMappings10}). */
    V1_0("1.0", "legacyconnector/v1_6_4/", "legacyconnector_synth/v1_4_7/"),
    /**
     * Minecraft 1.13.2 (Forge 25), a SOURCE version only, one stage in front of {@link #V1_14_4}: the jar's MCP class names and ids are renamed to Mojang's
     * 1.14.4 names (joined through 1.14.4, {@code mapping.SrgJoin1132}), then it is translated in place as a {@link #V1_20_1} jar with forward stage Y0
     * ({@code legacyconnector/forward/1.13.2/}: 1.13.2 to 1.14.4) in front of stages Z0 to D ({@link Mc1132Jars}). Last, so the other versions keep their ordinals.
     */
    V1_13_2("1.13.2", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/"),
    /**
     * Minecraft 1.16 and 1.16.1 (Forge 32), a SOURCE version only, one stage in front of {@link #V1_16_5}: the jar is renamed with the 1.16.1 names, then
     * translated in place as a {@link #V1_20_1} jar with forward stage A01 ({@code legacyconnector/forward/1.16.1/}: what 1.16.2 changed) in front of stages
     * A1 to D ({@link Mc1161Jars}). Last, so the other versions keep their ordinals.
     */
    V1_16_1("1.16.1", "legacyconnector/v1_20_1/", "legacyconnector_synth/v1_20_1/");


    /**
     * Package roots (internal names) that are owned by Minecraft/Forge in legacy versions and must be
     * redirected into the shim. Anything else a mod references is either its own code, a library or the JDK.
     */
    public static final List<String> RELOCATED_ROOTS = List.of(
            "net/minecraft/",
            "net/minecraftforge/",
            "cpw/mods/fml/",
            // Risugami's ModLoader, which Forge 1.5.2 shipped in the default package (net.minecraft.src.ModLoader in the shim; the forward table renames it)
            "ModLoader",
            // Realms' copy of the chat formatting codes, which 1.8-1.12 mods used (the shim has it for 1.12.2)
            "com/mojang/realmsclient/",
            // LWJGL 2 classes that have no LWJGL 3 equivalent. GL11 is relocated so the shim can emulate the
            // fixed-function pipeline that the 1.21 core profile no longer provides.
            "org/lwjgl/input/",
            "org/lwjgl/util/",
            "org/lwjgl/opengl/Display",
            "org/lwjgl/opengl/DisplayMode",
            "org/lwjgl/opengl/Drawable",
            "org/lwjgl/opengl/SharedDrawable",
            "org/lwjgl/opengl/ContextAttribs",
            "org/lwjgl/opengl/GL11",
            "org/lwjgl/opengl/GL15",
            "org/lwjgl/opengl/PixelFormat",
            "org/lwjgl/opengl/ContextCapabilities",
            "org/lwjgl/opengl/GLContext",
            "org/lwjgl/opengl/OpenGLException",
            "org/lwjgl/LWJGLException",
            // LWJGL 2's OpenAL context holder and exception (LWJGL 3 has neither); AL10 and the rest are LWJGL 3's own classes
            "org/lwjgl/openal/AL",
            "org/lwjgl/openal/OpenALException",
            // LWJGL 2's device/context objects and the calls over them (LWJGL 3 uses long handles) and EFX10 (LWJGL 3: EXTEfx)
            "org/lwjgl/openal/ALC10",
            "org/lwjgl/openal/ALC11",
            "org/lwjgl/openal/ALCdevice",
            "org/lwjgl/openal/ALCcontext",
            "org/lwjgl/openal/EFX10",
            "org/lwjgl/openal/EFXUtil",
            "org/lwjgl/Sys",
            // The sound library 1.7.10 bundled (mods configure it directly); the modern game has its own engine.
            "paulscode/sound/",
            // Guava's TreeTraverser, which the Guava the game ships no longer has (the 1.7.10 and 1.12.2 shims carry it)
            "com/google/common/collect/TreeTraverser",
            // JetBrains' annotations: dropped from every jar (one copy per jar would split the package) and not visible from the game, yet read as
            // classes at runtime (LibrarianLib's save-field scan looks for NotNull); the 1.7.10 and 1.12.2 shims carry them
            "org/jetbrains/annotations/");

    private final String id;
    private final String shimPrefix;
    private final String synthPrefix;

    LegacyVersion(String id, String shimPrefix, String synthPrefix) {
        this.id = id;
        this.shimPrefix = shimPrefix;
        this.synthPrefix = synthPrefix;
    }

    /** The family whose shim this version's jars link against (1.5.2 and 1.6.4 use the 1.7.10 one), or null when it has its own shim. */
    public LegacyVersion forward() {
        if (this == V1_11_2 || this == V1_10_2 || this == V1_9_4 || this == V1_8_9) return V1_12_2;
        if (this == V1_19_2 || this == V1_18_2 || this == V1_17_1 || this == V1_16_5 || this == V1_15_2 || this == V1_14_4 || this == V1_13_2 || this == V1_16_1) return V1_20_1;
        return this == V1_4_7 || this == V1_5_2 || this == V1_6_4 || isNotchSource() || this == V1_7_2 ? V1_7_10 : null;
    }

    /** True for the source versions renamed to 1.4.7's obfuscation by {@code Notch125To147} and hosted as 1.4.7: 1.3.2, 1.2.5, 1.1 and 1.0. */
    public boolean isNotchSource() {
        return this == V1_3_2 || isPre13();
    }

    /**
     * True for the hosted releases before Minecraft 1.3 (1.2.5, 1.1 and 1.0): client and server were separate games with obfuscations of their own (two builds of a mod,
     * {@link Mc125Builds}), and single player had one world that was not remote ({@code transform.SingleWorldRemote}). 1.3 merged the two.
     */
    public boolean isPre13() {
        return this == V1_2_5 || this == V1_1 || this == V1_0;
    }

    /** True for the source versions older than 1.12.2 that are translated as 1.12.2 jars with forward tables on top (1.11.2, 1.10.2). */
    public boolean isSourceOn1122() {
        return this == V1_11_2 || this == V1_10_2 || this == V1_9_4 || this == V1_8_9;
    }

    /** True for the versions with numeric block and item ids (1.4.7, 1.5.2 and 1.6.4): they share the id facade and the notch-name handling. */
    public boolean numericIds() {
        return this == V1_4_7 || this == V1_5_2 || this == V1_6_4 || isNotchSource();
    }

    /** True when the version names Minecraft classes {@code net.minecraft.src.<Name>} (1.4.7 and earlier) and needs the {@code flat-names.tsv} relocation. */
    public boolean flatNames() {
        return this == V1_4_7 || isNotchSource();
    }

    /**
     * Ids of the forward table folders ({@code legacyconnector/forward/<id>/}) that apply to this version, oldest first: later entries win. 1.5.2 starts from the
     * 1.6.4 tables (same renames to the 1.7.10 shim) and overrides them with its own; 1.4.7 chains 1.6.4, 1.5.2 and its own.
     */
    public List<String> forwardTableIds() {
        return switch (this) {
            case V1_4_7 -> List.of(V1_6_4.id, V1_5_2.id, id);
            case V1_2_5, V1_3_2, V1_1, V1_0 -> List.of(V1_6_4.id, V1_5_2.id, V1_4_7.id);
            case V1_10_2 -> List.of(V1_11_2.id, "1.9-1.10", id); // 1.10.2 mods have every 1.11.2 delta too; "1.9-1.10" holds what 1.9.4 and 1.10.2 share (may be absent)
            case V1_5_2 -> List.of(V1_6_4.id, id);
            // 1.9.4 jars pass the stages 1.9.4 -> 1.10.2 -> 1.11.2 -> 1.12.2: the later stages' tables first, the jar's own last (a missing folder is skipped)
            case V1_9_4 -> List.of(V1_11_2.id, "1.9-1.10", "1.10.2", id);
            // 1.8.9 to 1.12.2: every stage after its own, oldest last (a folder that does not exist is skipped); rows are keyed by the names the jar has when it reaches the stage
            case V1_8_9 -> List.of(V1_11_2.id, "1.10.2", "1.9-1.10", "1.9.4", id);
            default -> List.of(id);
        };
    }

    /** The family of the runtime platform and hand-written shim that runs this version's mods. */
    public LegacyVersion family() {
        LegacyVersion f = forward();
        return f != null ? f : this;
    }

    /** Internal-name prefix of the hand-written shim classes this version's jars link against ({@link #shimPrefix()} unless forwarded). */
    public String linkPrefix() {
        return family().shimPrefix;
    }

    /** The canonical Minecraft version this family's shim emulates. Also names the mapping data folder. */
    public String id() {
        return id;
    }

    /** Internal-name prefix all relocated classes are moved under, e.g. {@code legacyconnector/v1_7_10/}. */
    public String shimPrefix() {
        return shimPrefix;
    }

    /**
     * Where legacy API classes the hand-written shim does not provide are synthesized (see
     * {@code synth.SynthJarBuilder}). A separate root because JPMS forbids splitting a package between the
     * runtime mod and the generated jar.
     */
    public String synthPrefix() {
        return synthPrefix;
    }

    /** API packages of bridged legacy libraries (see {@link LibraryBridges}); relocated into the shim like Forge. */
    private static volatile List<BridgedRoot> bridgedRoots = List.of();

    /** {@code host}: the only shim that has the API ({@link LibraryBridges.Bridge#host}), null for every one. */
    private record BridgedRoot(String root, LegacyVersion host) {}

    /** Roots that go to the shim of whatever version asks. */
    public static void setBridgedRoots(List<String> roots) {
        bridgedRoots = roots.stream().map(r -> new BridgedRoot(r, null)).toList();
        hostedRoots = java.util.Map.of();
    }

    /** The roots of the active bridges, each for the jars its bridge serves. */
    public static void setBridges(List<LibraryBridges.Bridge> bridges) {
        bridgedRoots = bridges.stream().map(b -> new BridgedRoot(b.apiRoot(), b.host())).toList();
        hostedRoots = java.util.Map.of();
    }

    /** Per source version, the bridged API packages whose own library of that version is hosted ({@link LibraryBridges#hostedRoots}): its jars link to that library, not to the shim. */
    private static volatile java.util.Map<LegacyVersion, List<String>> hostedRoots = java.util.Map.of();

    /** Call after {@link #setBridgedRoots}, which clears them. */
    public static void setHostedRoots(java.util.Map<LegacyVersion, List<String>> roots) {
        hostedRoots = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(roots));
    }

    /** The {@link #setHostedRoots} of a jar's {@link LegacyJar#sourceVersion} (empty for null). */
    public static List<String> hostedRoots(LegacyVersion source) {
        return source == null ? List.of() : hostedRoots.getOrDefault(source, List.of());
    }

    /** The hosted roots as part of a translation's key (a jar switched off or on changes them without changing the jars). */
    static String hostedRootsKey() {
        return hostedRoots.toString();
    }

    /** {@link #relocatesRoot} for a name in a jar of the source version {@code source} (null: a jar hosted as what it is). */
    public boolean relocatesRoot(String internalName, LegacyVersion source) {
        for (String root : hostedRoots(source)) if (matchesRoot(internalName, root)) return false;
        return relocatesRoot(internalName);
    }

    /** Whether a name in a jar hosted as this version goes to the shim: Minecraft, Forge, and the APIs of the bridges that serve this version. */
    public boolean relocatesRoot(String internalName) {
        LegacyVersion family = family();
        for (BridgedRoot b : bridgedRoots) if ((b.host == null || b.host == family) && matchesRoot(internalName, b.root)) return true;
        return ownRoot(internalName);
    }

    /** {@link #relocatesRoot} for any version. */
    public static boolean isRelocatedRoot(String internalName) {
        for (BridgedRoot b : bridgedRoots) if (matchesRoot(internalName, b.root)) return true;
        return ownRoot(internalName);
    }

    private static boolean ownRoot(String internalName) {
        if (lwjgl3Util(internalName) || BUKKIT_LIBRARY.matcher(internalName).lookingAt()) return false;
        for (String root : RELOCATED_ROOTS) if (matchesRoot(internalName, root)) return true;
        return false;
    }

    /**
     * Libraries below the game's own package, the names a mod that also runs on Bukkit asks for first. Minecraft and Forge have them under their real names
     * only, and the mod turns to those on NoClassDefFoundError.
     */
    private static final java.util.regex.Pattern BUKKIT_LIBRARY = java.util.regex.Pattern.compile("net/minecraft/util/(?:com|gnu|io|javax|org)/");

    private static final String LWJGL_UTIL = "org/lwjgl/util/";
    /** The packages under {@code org/lwjgl/util} of LWJGL 2's lwjgl_util jar (2.9.4). */
    private static final java.util.Set<String> LWJGL2_UTIL = java.util.Set.of("glu", "input", "jinput", "mapped", "vector");

    /** A class of a package LWJGL 2 did not have there ({@code tinyexr}): LWJGL 3, which a mod brings along and loads itself or the game has. */
    private static boolean lwjgl3Util(String internalName) {
        if (!internalName.startsWith(LWJGL_UTIL)) return false;
        int end = internalName.indexOf('/', LWJGL_UTIL.length());
        return end > 0 && !LWJGL2_UTIL.contains(internalName.substring(LWJGL_UTIL.length(), end));
    }

    // Exact-class roots (no trailing slash) include nested classes, not unrelated names with the same prefix.
    private static boolean matchesRoot(String internalName, String root) {
        return internalName.startsWith(root) && (root.endsWith("/") || internalName.length() == root.length()
                || internalName.charAt(root.length()) == '$');
    }

    /**
     * Picks the family for a Minecraft version string taken from mcmod.info or {@code @Mod} attributes.
     * Returns null when the string does not identify a supported version.
     */
    public static LegacyVersion fromMinecraftVersion(String mcVersion) {
        if (mcVersion == null) return null;
        String v = mcVersion.replaceAll("[\\[\\]()\\s]", "");
        if (v.startsWith("1.4")) return V1_4_7;
        if (v.startsWith("1.5")) return V1_5_2;
        if (v.startsWith("1.6")) return V1_6_4;
        if (v.startsWith("1.7")) return V1_7_10;
        if (v.startsWith("1.8") || v.startsWith("1.9") || v.startsWith("1.10") || v.startsWith("1.11") || v.startsWith("1.12")) {
            return V1_12_2;
        }
        return null;
    }
}
