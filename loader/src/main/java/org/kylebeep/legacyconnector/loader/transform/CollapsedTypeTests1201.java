package org.kylebeep.legacyconnector.loader.transform;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.kylebeep.legacyconnector.loader.transform.compat.MergedTypeTests1201;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * {@code instanceof} of a Forge 1.20.1 class that the class map folds onto a broader 1.21.1 class. Forge's {@code StrictNBTIngredient} and
 * {@code PartialNBTIngredient} map onto {@code Ingredient} (their instances are data component ingredients now), so after the rename
 * {@code x instanceof StrictNBTIngredient} would read {@code x instanceof Ingredient}: true for every ingredient, and a comparator that branches on
 * it (a strict ingredient compares by its stack) answers "different" for two equal plain ingredients, so a cache keyed by them never finds an entry
 * and grows with every recipe. Before the class map runs, such a test becomes the static test of what the class meant ({@code Round6Compat}).
 * A cast keeps the broader class (what the instance is).
 * <p>
 * The class literal of such a class ({@code StrictNBTIngredient.class}) would likewise read {@code Ingredient.class}. A table keyed by class (a handler
 * registered for {@code Ingredient.class}, another for {@code StrictNBTIngredient.class}) then holds both under one key, and every plain ingredient gets
 * the NBT handlers too. The literal names the layer's own stand-in subclass of {@code Ingredient} instead ({@code LegacyStrictNBTIngredient},
 * {@code LegacyPartialNBTIngredient}): a distinct key whose superclass chain still reaches {@code Ingredient}, as the Forge class's did.
 */
final class CollapsedTypeTests1201 extends ClassVisitor {
    private static final String ROUND6 = "org/kylebeep/legacyconnector/v1_20_1/migrate/Round6Compat";

    /** The class as the jar names it (Forge 1.20.1, or the NeoForge name of an earlier stage) to the test's {@code (Object)Z} method in {@link #ROUND6}. */
    static final Map<String, String> TESTS = Map.of(
            "net/minecraftforge/common/crafting/StrictNBTIngredient", "isStrictIngredient",
            "net/neoforged/neoforge/common/crafting/StrictNBTIngredient", "isStrictIngredient",
            "net/minecraftforge/common/crafting/PartialNBTIngredient", "isPartialIngredient",
            "net/neoforged/neoforge/common/crafting/PartialNBTIngredient", "isPartialIngredient");

    /**
     * 1.20.1 classes the class map turns into a narrower stand-in, to the test's {@code (Object)Z} method in {@link #ROUND6}: {@code BowlFoodItem}
     * maps onto the layer's {@code LegacyBowlFoodItem}, but the vanilla soups and stews that were one are plain items in 1.21.1, so
     * {@code x instanceof BowlFoodItem} answers what it answered in 1.20.1 ({@code Round6Compat.isBowlFood}), the vanilla ones included.
     */
    static final Map<String, String> NARROWED_TESTS = Map.of("net/minecraft/world/item/BowlFoodItem", "isBowlFood");

    private static final String MODEL_DATA_BOX = "org/kylebeep/legacyconnector/v1_18_2/migrate/ModelDataBox1182";

    /**
     * Forge 36/40 model data classes that forward stage B folds onto 1.21.1's one {@code ModelData} class, to the test's {@code (Object)Z} method in
     * {@code ModelDataBox1182}: {@code ModelDataMap} (data built with properties) and {@code EmptyModelData} (the empty instance) were different
     * classes, and a model that answers only part of its quads for one of them (the part the block entity draws itself) would see every
     * {@code ModelData}, the empty one included, as a map.
     */
    static final Map<String, String> MODEL_DATA_TESTS = Map.of(
            "net/minecraftforge/client/model/data/ModelDataMap", "isModelDataMap",
            "net/minecraftforge/client/model/data/EmptyModelData", "isEmptyModelData");

    private static final String SPRITE_TESTS = "org/kylebeep/legacyconnector/v1_19_2/client/MissingSprites1192";

    /**
     * Until 1.19.2 the missing texture was a sprite class of its own ({@code MissingTextureAtlasSprite extends TextureAtlasSprite}); since 1.19.3 it is an
     * ordinary sprite and that class only makes its contents. {@code sprite instanceof MissingTextureAtlasSprite} (is this model or texture absent?) was
     * false for every sprite, so mods drew the missing model instead of their fallback; the test asks for the sprite's name.
     */
    static final String MISSING_SPRITE = "net/minecraft/client/renderer/texture/MissingTextureAtlasSprite";

    private static final String COMPONENT_TESTS = "org/kylebeep/legacyconnector/v1_18_2/migrate/ComponentTests1182";

    /**
     * 1.16-1.18 component classes that stage B renames to the layer's stand-ins, to the name part of the {@code is<Name>(Object)Z} test and the
     * {@code as<Name>(Object)} cast in {@code ComponentTests1182}: the game's own components are plain {@code MutableComponent}s holding the
     * contents, so a test or cast of the stand-in class decides by the contents instead (a mod looking up a vanilla button by its translation key).
     */
    static final Map<String, String> COMPONENT_TYPES = Map.ofEntries(
            // as the pass sees them (it runs before the class map, which renames them to the stand-ins and the cast's return type with them)
            Map.entry("net/minecraft/network/chat/TranslatableComponent", "Translatable"),
            Map.entry("net/minecraft/network/chat/TextComponent", "Text"),
            Map.entry("net/minecraft/network/chat/KeybindComponent", "Keybind"),
            Map.entry("net/minecraft/network/chat/ScoreComponent", "Score"),
            Map.entry("net/minecraft/network/chat/SelectorComponent", "Selector"),
            Map.entry("net/minecraft/network/chat/NbtComponent", "Nbt"),
            Map.entry("net/minecraft/network/chat/NbtComponent$BlockNbtComponent", "BlockNbt"),
            Map.entry("net/minecraft/network/chat/NbtComponent$EntityNbtComponent", "EntityNbt"),
            Map.entry("net/minecraft/network/chat/NbtComponent$StorageNbtComponent", "StorageNbt"),
            // a jar whose names already are the stand-ins
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyTranslatableComponent1182", "Translatable"),
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyTextComponent1182", "Text"),
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyKeybindComponent1182", "Keybind"),
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyScoreComponent1182", "Score"),
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacySelectorComponent1182", "Selector"),
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyNbtComponent1182", "Nbt"),
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyNbtComponent1182$Block", "BlockNbt"),
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyNbtComponent1182$Entity", "EntityNbt"),
            Map.entry("org/kylebeep/legacyconnector/v1_18_2/migrate/LegacyNbtComponent1182$Storage", "StorageNbt"));

    /** The class as the jar names it to the layer's stand-in subclass of {@code Ingredient} its class literal names. */
    static final Map<String, String> LITERALS = Map.of(
            "net/minecraftforge/common/crafting/StrictNBTIngredient", "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/LegacyStrictNBTIngredient",
            "net/neoforged/neoforge/common/crafting/StrictNBTIngredient", "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/LegacyStrictNBTIngredient",
            "net/minecraftforge/common/crafting/PartialNBTIngredient", "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/LegacyPartialNBTIngredient",
            "net/neoforged/neoforge/common/crafting/PartialNBTIngredient", "legacyconnector/v1_20_1/net/minecraftforge/common/crafting/LegacyPartialNBTIngredient");

    /**
     * Forge 1.20.1's {@code DelegatingPackResources}. Forge served every mod's resources through it, so a mod's {@code instanceof DelegatingPackResources}
     * on a resource's source pack meant "this comes from a mod" (Alex's Caves: Cacophony's decrypting {@code Resource.open} hook). NeoForge 1.21.1 serves them
     * from one pack per mod, so the test asks {@code Round6Compat.isModResourcePack}. A class that also casts to it or calls it keeps the plain test
     * (it needs the facade's own members).
     */
    static final Map<String, String> PACK_TESTS = Map.of(
            "net/minecraftforge/resource/DelegatingPackResources", "isModResourcePack",
            "net/neoforged/neoforge/resource/DelegatingPackResources", "isModResourcePack");

    /**
     * Forge's ingredients made of others, which were subclasses of {@code Ingredient} up to 1.20.1. NeoForge's classes of these names are the custom part of a
     * plain {@code Ingredient}: a test or cast looks at that part ({@code IngredientClasses1201.part}), or code that walks the children never finds any.
     */
    static final java.util.Set<String> INGREDIENT_PARTS = java.util.Set.of(
            "net/minecraftforge/common/crafting/CompoundIngredient", "net/neoforged/neoforge/common/crafting/CompoundIngredient",
            "net/minecraftforge/common/crafting/DifferenceIngredient", "net/neoforged/neoforge/common/crafting/DifferenceIngredient",
            "net/minecraftforge/common/crafting/IntersectionIngredient", "net/neoforged/neoforge/common/crafting/IntersectionIngredient");

    private final AtomicInteger count;
    /** False when the class does more with {@code DelegatingPackResources} than test for it. */
    private final boolean packTestsOnly;

    CollapsedTypeTests1201(ClassVisitor next, AtomicInteger count) {
        this(next, count, null);
    }

    CollapsedTypeTests1201(ClassVisitor next, AtomicInteger count, ClassReader reader) {
        super(Opcodes.ASM9, next);
        this.count = count;
        this.packTestsOnly = reader != null && onlyTestsPackClass(reader);
    }

    /** True when every reference to a {@link #PACK_TESTS} class in the class is an {@code instanceof} (no cast, call, field, super, new, class literal or array of it). */
    private static boolean onlyTestsPackClass(ClassReader reader) {
        boolean[] other = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                if (PACK_TESTS.containsKey(superName)) other[0] = true;
                if (interfaces != null) for (String i : interfaces) if (PACK_TESTS.containsKey(i)) other[0] = true;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if (descriptor.contains("DelegatingPackResources;")) other[0] = true;
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        if (opcode != Opcodes.INSTANCEOF && PACK_TESTS.containsKey(type)) other[0] = true;
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String n, String d, boolean itf) {
                        if (PACK_TESTS.containsKey(owner) || d.contains("DelegatingPackResources;")) other[0] = true;
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String n, String d) {
                        if (PACK_TESTS.containsKey(owner) || d.contains("DelegatingPackResources;")) other[0] = true;
                    }

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof Type t && t.getSort() == Type.OBJECT && PACK_TESTS.containsKey(t.getInternalName())) other[0] = true;
                    }

                    @Override
                    public void visitMultiANewArrayInsn(String d, int dims) {
                        if (d.contains("DelegatingPackResources;")) other[0] = true;
                    }
                };
            }

            @Override
            public org.objectweb.asm.FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if (descriptor.contains("DelegatingPackResources;")) other[0] = true;
                return null;
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return !other[0];
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
        return mv == null ? null : new MethodVisitor(Opcodes.ASM9, mv) {
            @Override
            public void visitTypeInsn(int opcode, String type) {
                if ((opcode == Opcodes.INSTANCEOF || opcode == Opcodes.CHECKCAST) && INGREDIENT_PARTS.contains(type)) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/IngredientClasses1201", "part", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
                    super.visitTypeInsn(opcode, type);
                    count.incrementAndGet();
                    return;
                }
                String component = opcode == Opcodes.INSTANCEOF || opcode == Opcodes.CHECKCAST ? COMPONENT_TYPES.get(type) : null;
                if (component != null) {
                    if (opcode == Opcodes.INSTANCEOF) {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, COMPONENT_TESTS, "is" + component, "(Ljava/lang/Object;)Z", false);
                    } else {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, COMPONENT_TESTS, "as" + component, "(Ljava/lang/Object;)L" + type + ";", false);
                    }
                    count.incrementAndGet();
                    return;
                }
                String modelData = opcode == Opcodes.INSTANCEOF ? MODEL_DATA_TESTS.get(type) : null;
                if (modelData != null) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, MODEL_DATA_BOX, modelData, "(Ljava/lang/Object;)Z", false);
                    count.incrementAndGet();
                    return;
                }
                String merged = opcode == Opcodes.INSTANCEOF ? MergedTypeTests1201.test(type) : null;
                if (merged != null) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, MergedTypeTests1201.TESTS, merged, "(Ljava/lang/Object;)Z", false);
                    count.incrementAndGet();
                    return;
                }
                if (opcode == Opcodes.INSTANCEOF && type.equals(MISSING_SPRITE)) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, SPRITE_TESTS, "isMissing", "(Ljava/lang/Object;)Z", false);
                    count.incrementAndGet();
                    return;
                }
                String pack = opcode == Opcodes.INSTANCEOF && packTestsOnly ? PACK_TESTS.get(type) : null;
                if (pack != null) {
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, ROUND6, pack, "(Ljava/lang/Object;)Z", false);
                    count.incrementAndGet();
                    return;
                }
                String test = opcode == Opcodes.INSTANCEOF ? TESTS.getOrDefault(type, NARROWED_TESTS.get(type)) : null;
                if (test == null) {
                    super.visitTypeInsn(opcode, type);
                    return;
                }
                super.visitMethodInsn(Opcodes.INVOKESTATIC, ROUND6, test, "(Ljava/lang/Object;)Z", false);
                count.incrementAndGet();
            }

            @Override
            public void visitLdcInsn(Object value) {
                String standIn = value instanceof Type t && t.getSort() == Type.OBJECT ? LITERALS.get(t.getInternalName()) : null;
                if (standIn == null) {
                    super.visitLdcInsn(value);
                    return;
                }
                super.visitLdcInsn(Type.getObjectType(standIn));
                count.incrementAndGet();
            }
        };
    }
}
