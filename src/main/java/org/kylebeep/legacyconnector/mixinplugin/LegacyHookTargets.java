package org.kylebeep.legacyconnector.mixinplugin;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Which methods the layer put back for legacy mixins are hooked by a mixin of a translated jar. Some put-backs differ from 1.21.1's behaviour (the
 * 1.20.1 body of {@code Sheep.onSheared}): they take the 1.20.1 path only when a legacy mixin targets them, so a pack without one keeps 1.21.1's
 * behaviour and native mods' hooks. {@link LegacyMixinPlugin} records the selectors while Mixin prepares a watched class (before the class exists),
 * so the answer is final by the time the put-back first runs.
 */
public final class LegacyHookTargets {
    /** The classes whose put-backs ask {@link #hooked}: only their mixins are read. */
    static final Set<String> WATCHED = Set.of(
            "net/minecraft/world/entity/animal/Sheep",
            // 1.20.1's getBlockPathType(mob, pos) is asked for the start of a path only when hooked (PathHooks1201)
            "net/minecraft/world/level/pathfinder/WalkNodeEvaluator",
            // the item tooltip of 1.16.5-1.19.4 screens and 1.16.5's stronghold places are asked only when hooked (ItemTooltip1165, Strongholds1165),
            // so are the calls 1.18.2/1.19.2's tooltip method made for its box and images (Tooltip1192)
            "net/minecraft/client/gui/screens/Screen",
            "net/minecraft/world/level/chunk/ChunkGenerator",
            // 1.20.1's stages of chunk generation, lambdas there, are run only when hooked (LegacyChunkStatus1201)
            "net/minecraft/world/level/chunk/status/ChunkStatus",
            "net/minecraft/server/level/ChunkMap",
            "net/minecraft/world/item/DiggerItem",
            // a crossbow takes its projectiles through 1.20.1's loadProjectile only when hooked (CrossbowLoadLegacy1201Mixin)
            "net/minecraft/world/item/CrossbowItem",
            "net/minecraft/world/item/WritableBookItem",
            "net/minecraft/world/item/WrittenBookItem",
            "net/minecraft/world/entity/decoration/HangingEntity",
            "net/minecraft/client/multiplayer/ClientPacketListener",
            // 1.18.2's sendBlockAction sends the packets of breaking a block only when hooked (SendBlockActionLegacy1182Mixin)
            "net/minecraft/client/multiplayer/MultiPlayerGameMode",
            // 1.16.5's updateChunkPos is asked before an entity changes its section only when hooked (EntityChunkPos1165),
            // onEntityRemoved and the unloading of a chunk's entities run only when hooked (EntityRemoved1165)
            "net/minecraft/server/level/ServerLevel",
            // 1.19.2's questions about redstone signals have their old body only when hooked (LevelSignalsLegacy1192Mixin)
            "net/minecraft/world/level/Level",
            // the constructor asks the put-back fudgeSpawnLocation only when hooked (ServerPlayerFudgeSpawnLegacy1201Mixin)
            "net/minecraft/server/level/ServerPlayer",
            "net/minecraft/client/multiplayer/ClientLevel",
            // Forge's canSustainPlant answers for a block only when hooked (BlockStateSoilLegacy1201Mixin)
            "net/minecraft/world/level/block/Block",
            "mezz/jei/neoforge/platform/FluidHelper",
            "net/neoforged/neoforge/client/ClientHooks",
            // 1.12.2's living entity and Forge's armour formula: the steps run for players and vanilla mobs only when hooked (LivingSteps1122)
            "legacyconnector/v1_12_2/net/minecraft/entity/EntityLivingBase",
            "legacyconnector/v1_12_2/net/minecraftforge/common/ISpecialArmor$ArmorProperties",
            // 1.12.2's enchanting container: the game's table opens it only when a mod gives it slots or values of its own (EnchantingTable1122)
            "legacyconnector/v1_12_2/net/minecraft/inventory/ContainerEnchantment",
            // 1.12.2's enchantment getters: the game asks them only when hooked (EnchantmentGetters1122)
            "legacyconnector/v1_12_2/net/minecraft/enchantment/EnchantmentHelper",
            "legacyconnector/v1_12_2/net/minecraft/enchantment/EnchantmentProtection",
            // the in-place lanes' getters 1.21.1 no longer asks, asked again only when hooked (EnchantmentQueries1201)
            "net/minecraft/world/item/enchantment/EnchantmentHelper",
            "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyProtectionEnchantment",
            // Forge's questions whether a player reaches something: the server asks them instead of 1.21.1's only when hooked
            "org/kylebeep/legacyconnector/v1_20_1/migrate/ForgeReach1201",
            // the stand-in of PotionUtils: its put-back addPotionTooltip takes the potion items' tooltips only when hooked (PotionTooltipLegacy1201Mixin)
            "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyPotionUtils",
            // the game's own music discs run the legacy disc's useOn only when hooked (GameDisc1201)
            "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyRecordItem",
            // the put-back ItemStack(CompoundTag): the old form of a stack is made only when hooked (ItemStackNbt.loaded)
            "net/minecraft/world/item/ItemStack",
            // zip packs: 1.21.1 reads through the put-back 1.19.2 reads only when hooked (FilePackResourcesLegacy1201Mixin, LegacyPackReads1201)
            "net/minecraft/server/packs/FilePackResources",
            // 1.19.2's bodies answer only when hooked: the entities on a pressure plate, the step sound's look upwards, the empty block before a bookshelf
            "net/minecraft/world/level/block/PressurePlateBlock",
            "net/minecraft/world/entity/Entity",
            "net/minecraft/world/level/block/EnchantingTableBlock",
            // 1.18.2's constructor of a chat message (ChatHud1182) and 1.19.2's taking of a server's resource pack (ServerPack1192)
            "net/minecraft/client/GuiMessage",
            "net/minecraft/client/resources/ClientPackSource",
            // 1.18.2's sculk sensor and its listener (SensorListener1182)
            "net/minecraft/world/level/block/entity/SculkSensorBlockEntity",
            "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyVibrationListener1192",
            // 1.20.1's own search for the map, and 1.19.2's choice of a sign's material with the block entity
            "net/minecraft/world/item/crafting/MapExtendingRecipe",
            "net/minecraft/client/renderer/blockentity/SignRenderer",
            // 1.18.2-1.19.2's ModelBakery.bake is run only when hooked, there or at 1.20.1's place, the baker (LegacyBake1192)
            "net/minecraft/client/resources/model/ModelBakery",
            "net/minecraft/client/resources/model/ModelBakery$ModelBakerImpl",
            // NeoForge's seam step on flat item models is left out when a mod changes their side faces (ItemModelGeneratorSeamsLegacy1201Mixin)
            "net/minecraft/client/renderer/block/model/ItemModelGenerator",
            // Forge 40's Fluid.getAttributes(): the fluids' client extensions ask it only when hooked (HookedFluids1182)
            "net/minecraft/world/level/material/Fluid");

    /**
     * Put-back mixins of the layer applied only when a translated mixin hooks the method they put back: mixin class name -> {owner, name, desc}.
     * Their target is another mod's class (JEI), which a pack without such a hook must get untouched; the put-backs on Minecraft classes stay
     * applied and choose their path at run time ({@link #hooked}).
     */
    static final java.util.Map<String, String[]> ONLY_WHEN_HOOKED = java.util.Map.of(
            "org.kylebeep.legacyconnector.mixin.JeiFluidHelperTooltipLegacy1201Mixin",
            new String[] {"mezz/jei/neoforge/platform/FluidHelper", "getTooltip",
                    "(Lmezz/jei/api/gui/builder/ITooltipBuilder;Lnet/neoforged/neoforge/fluids/FluidStack;Lnet/minecraft/world/item/TooltipFlag;)V"});

    /** False for a put-back mixin of {@link #ONLY_WHEN_HOOKED} whose method no translated mixin hooks (call after the class's hooks are recorded). */
    static boolean keep(String mixinClassName) {
        String[] t = ONLY_WHEN_HOOKED.get(mixinClassName);
        return t == null || hooked(t[0], t[1], t[2]);
    }

    /** {@code owner.selector} of every injector or overwrite of a translated mixin on a watched class (selector without its owner part). */
    private static final Set<String> HOOKS = ConcurrentHashMap.newKeySet();

    /** {@code target mixin} (internal names) to the names of the methods that mixin hooks or overwrites there. */
    private static final java.util.Map<String, Set<String>> BY_MIXIN = new ConcurrentHashMap<>();

    private LegacyHookTargets() {}

    static boolean watched(String target) {
        return WATCHED.contains(target);
    }

    /** Records what the translated mixin {@code mixin} hooks on {@code target}. */
    static void record(String target, ClassNode mixin) {
        if (mixin == null || mixin.methods == null) return;
        for (MethodNode m : mixin.methods) {
            for (AnnotationNode a : HandlerAnnotations.of(m)) {
                if (a.desc.equals("Lorg/spongepowered/asm/mixin/Overwrite;")) hook(target, mixin.name, m.name + m.desc);
                Object methods = value(a, "method");
                if (methods instanceof List<?> l) for (Object s : l) if (s instanceof String sel) hook(target, mixin.name, bare(sel));
            }
        }
    }

    private static void hook(String target, String mixin, String selector) {
        HOOKS.add(target + "." + selector);
        int paren = selector.indexOf('(');
        BY_MIXIN.computeIfAbsent(target + " " + mixin, k -> ConcurrentHashMap.newKeySet()).add(paren < 0 ? selector : selector.substring(0, paren));
    }

    /** Whether any translated mixin hooks a method of {@code owner} (internal name) with one of these names. */
    public static boolean hooksAny(String owner, Set<String> names) {
        for (var e : BY_MIXIN.entrySet()) {
            if (e.getKey().startsWith(owner + " ") && !java.util.Collections.disjoint(e.getValue(), names)) return true;
        }
        return false;
    }

    /** Whether the mixin (class name) hooks methods of {@code owner} (internal name) and all of them are among {@code names}. */
    public static boolean hooksOnly(String owner, String mixin, Set<String> names) {
        Set<String> hooked = BY_MIXIN.get(owner + " " + mixin.replace('.', '/'));
        return hooked != null && names.containsAll(hooked);
    }

    /**
     * True when a translated mixin hooks {@code owner.name} with that descriptor, by its exact selector, its bare name or a wildcard of the name
     * ({@code owner} and {@code desc} internal / descriptor form).
     */
    public static boolean hooked(String owner, String name, String desc) {
        String k = owner + "." + name;
        return HOOKS.contains(k + desc) || HOOKS.contains(k) || HOOKS.contains(k + "*");
    }

    private static final String ACTUALLY_HURT = "actuallyHurt";
    private static final String ACTUALLY_HURT_DESC = "(Lnet/minecraft/world/damagesource/DamageSource;F)V";

    /** The classes in whose hits a translated mixin has a hand. */
    private static final Set<String> HITS = ConcurrentHashMap.newKeySet();

    /**
     * Records {@code target} when the translated mixin hooks, overwrites or adds {@code actuallyHurt} there, or changes in {@code hurt} the amount passed to
     * it. Any class can be one, so this is read for every translated mixin, unlike {@link #record}.
     */
    static void recordHit(String target, ClassNode mixin) {
        if (mixin == null || mixin.methods == null || HITS.contains(target)) return;
        for (MethodNode m : mixin.methods) {
            if (hasHandInHits(m)) {
                HITS.add(target);
                return;
            }
        }
    }

    /** Whether a translated mixin has a hand in the hits of exactly this class (internal name). */
    public static boolean changesHits(String owner) {
        return HITS.contains(owner);
    }

    private static boolean hasHandInHits(MethodNode m) {
        List<AnnotationNode> annotations = HandlerAnnotations.of(m);
        if (m.name.equals(ACTUALLY_HURT) && m.desc.equals(ACTUALLY_HURT_DESC)) {
            return annotations.stream().noneMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;"));
        }
        for (AnnotationNode a : annotations) {
            if (!(value(a, "method") instanceof List<?> l)) continue;
            for (Object s : l) {
                if (!(s instanceof String sel)) continue;
                String name = bare(sel).replaceFirst("[(*].*", "");
                if (name.equals(ACTUALLY_HURT)) return true;
                if (name.equals("hurt") && (a.desc.endsWith("/ModifyVariable;") || m.desc.contains("/LocalFloatRef;") || names(a, ACTUALLY_HURT))) return true;
            }
        }
        return false;
    }

    /** Whether a text inside the annotation, however deep, contains {@code part}. */
    private static boolean names(Object value, String part) {
        if (value instanceof String s) return s.contains(part);
        if (value instanceof AnnotationNode a) return a.values != null && names(a.values, part);
        return value instanceof List<?> l && l.stream().anyMatch(v -> names(v, part));
    }

    static String bare(String selector) {
        String s = selector.replace(" ", ""); // Mixin reads selectors without their spaces: "getMobLooting (L...;)I" is one of a mod
        if (s.startsWith("L")) {
            int semi = s.indexOf(';');
            if (semi > 0) s = s.substring(semi + 1);
        }
        return s;
    }

    private static Object value(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }
}
