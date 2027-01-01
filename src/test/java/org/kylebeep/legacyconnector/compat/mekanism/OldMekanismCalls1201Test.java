package org.kylebeep.legacyconnector.compat.mekanism;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.NonNullSupplier;
import mekanism.api.Action;
import mekanism.api.IContentsListener;
import mekanism.api.MekanismAPI;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.gear.IModule;
import mekanism.api.gear.IModuleContainer;
import mekanism.api.gear.IModuleHelper;
import mekanism.api.gear.ModuleData;
import mekanism.api.gear.config.ModuleConfig;
import mekanism.api.providers.IItemProvider;
import mekanism.api.radiation.IRadiationManager;
import mekanism.api.text.ILangEntry;
import mekanism.common.content.gear.ModuleContainer;
import mekanism.common.content.gear.ModuleHelper;
import mekanism.common.item.interfaces.IJetpackItem.JetpackMode;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.ItemDeferredRegister;
import mekanism.common.registration.impl.ModuleDeferredRegister;
import mekanism.common.registration.impl.ModuleRegistryObject;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.compat.mekanism.OldMod.Use;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** An add-on's own module, tank and calls with the names of Mekanism 10.4, translated as a jar is and run with the 1.21.1 build of the library. */
class OldMekanismCalls1201Test implements Opcodes {
    private static final String GEAR = "mekanism/api/gear/", CONFIG = GEAR + "config/", CHEMICAL = "mekanism/api/chemical/", STACK = "Lnet/minecraft/world/item/ItemStack;",
            PLAYER = "Lnet/minecraft/world/entity/player/Player;", TAG = "Lnet/minecraft/nbt/CompoundTag;", COORD = "mekanism/api/Coord4D", FLOATING = "Lmekanism/api/math/FloatingLong;",
            BUILDER = "L" + GEAR + "ModuleData$ModuleDataBuilder;", LANG = "Lmekanism/api/text/ILangEntry;", TYPE = "Lmekanism/api/providers/IModuleDataProvider;";

    @TempDir
    Path dir;

    @BeforeAll
    static void bootstrap() throws Exception {
        OldMod.bootstrap();
        ResourceLocation component = MekanismDataComponents.MODULE_CONTAINER.getId();
        if (!BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(component)) {
            ((MappedRegistry<?>) BuiltInRegistries.DATA_COMPONENT_TYPE).unfreeze();
            Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, component,
                    DataComponentType.<ModuleContainer>builder().persistent(ModuleContainer.CODEC).networkSynchronized(ModuleContainer.STREAM_CODEC).build());
        }
        var holders = ModuleHelper.class.getDeclaredField("moduleContainers");
        holders.setAccessible(true);
        @SuppressWarnings("unchecked")
        var items = (Set<Object>) holders.get(IModuleHelper.INSTANCE);
        items.add(Items.STICK);
    }

    private Class<?> load(String name, Map<String, byte[]> classes) throws Exception {
        return Class.forName(name.replace('/', '.'), true, new OldMod.Loader(OldMod.translate(dir, LegacyVersion.V1_20_1, classes), true));
    }

    private Class<?> uses(String name, Use... uses) throws Exception {
        return load(name, Map.of(name, OldMod.uses(name, uses)));
    }

    // ---- modules

    /** {@code class Fly implements ICustomModule}: a switch, one a config can take away, and a choice; it changes the switch and the choice each tick. */
    private static byte[] fly(String name) {
        String item = "L" + CONFIG + "IModuleConfigItem;", data = "L" + CONFIG + "ModuleConfigData;", creator = CONFIG + "ModuleConfigItemCreator";
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(V17, ACC_PUBLIC | ACC_SUPER, name, null, "java/lang/Object", new String[] {GEAR + "ICustomModule"});
        for (String f : new String[] {"FLAG", "LIMITED", "MODE"}) w.visitField(ACC_PUBLIC | ACC_STATIC, f, LANG, null, null);
        w.visitField(ACC_PUBLIC | ACC_STATIC, "ALLOWED", "Ljava/util/function/BooleanSupplier;", null, null);
        for (String f : new String[] {"FIRST", "NEXT"}) w.visitField(ACC_PUBLIC | ACC_STATIC, f, "Ljava/lang/Enum;", null, null);
        for (String f : new String[] {"flag", "limited", "mode"}) w.visitField(ACC_PUBLIC, f, item, null, null);
        var c = w.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitVarInsn(ALOAD, 0);
        c.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        c.visitInsn(RETURN);
        c.visitMaxs(0, 0);

        var m = w.visitMethod(ACC_PUBLIC, "init", "(L" + GEAR + "IModule;L" + creator + ";)V", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 2);
        m.visitLdcInsn("flag");
        m.visitFieldInsn(GETSTATIC, name, "FLAG", LANG);
        m.visitTypeInsn(NEW, CONFIG + "ModuleBooleanData");
        m.visitInsn(DUP);
        m.visitInsn(ICONST_0);
        m.visitMethodInsn(INVOKESPECIAL, CONFIG + "ModuleBooleanData", "<init>", "(Z)V", false);
        m.visitMethodInsn(INVOKEINTERFACE, creator, "createConfigItem", "(Ljava/lang/String;" + LANG + data + ")" + item, true);
        m.visitFieldInsn(PUTFIELD, name, "flag", item);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 2);
        m.visitLdcInsn("limited");
        m.visitFieldInsn(GETSTATIC, name, "LIMITED", LANG);
        m.visitInsn(ICONST_1);
        m.visitFieldInsn(GETSTATIC, name, "ALLOWED", "Ljava/util/function/BooleanSupplier;");
        m.visitMethodInsn(INVOKEINTERFACE, creator, "createDisableableConfigItem", "(Ljava/lang/String;" + LANG + "ZLjava/util/function/BooleanSupplier;)" + item, true);
        m.visitFieldInsn(PUTFIELD, name, "limited", item);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ALOAD, 2);
        m.visitLdcInsn("mode");
        m.visitFieldInsn(GETSTATIC, name, "MODE", LANG);
        m.visitTypeInsn(NEW, CONFIG + "ModuleEnumData");
        m.visitInsn(DUP);
        m.visitFieldInsn(GETSTATIC, name, "FIRST", "Ljava/lang/Enum;");
        m.visitMethodInsn(INVOKESPECIAL, CONFIG + "ModuleEnumData", "<init>", "(Ljava/lang/Enum;)V", false);
        m.visitMethodInsn(INVOKEINTERFACE, creator, "createConfigItem", "(Ljava/lang/String;" + LANG + data + ")" + item, true);
        m.visitFieldInsn(PUTFIELD, name, "mode", item);
        m.visitInsn(RETURN);
        m.visitMaxs(0, 0);

        m = w.visitMethod(ACC_PUBLIC, "tickServer", "(L" + GEAR + "IModule;" + PLAYER + ")V", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, name, "flag", item);
        m.visitFieldInsn(GETSTATIC, "java/lang/Boolean", "TRUE", "Ljava/lang/Boolean;");
        m.visitMethodInsn(INVOKEINTERFACE, CONFIG + "IModuleConfigItem", "set", "(Ljava/lang/Object;)V", true);
        m.visitVarInsn(ALOAD, 0);
        m.visitFieldInsn(GETFIELD, name, "mode", item);
        m.visitFieldInsn(GETSTATIC, name, "NEXT", "Ljava/lang/Enum;");
        m.visitMethodInsn(INVOKEINTERFACE, CONFIG + "IModuleConfigItem", "set", "(Ljava/lang/Object;)V", true);
        m.visitInsn(RETURN);
        m.visitMaxs(0, 0);

        // what it knows: its settings, its item and how many are installed
        m = w.visitMethod(ACC_PUBLIC, "addHUDStrings", "(L" + GEAR + "IModule;" + PLAYER + "Ljava/util/function/Consumer;)V", null, null);
        for (String f : new String[] {"flag", "limited", "mode"}) {
            m.visitVarInsn(ALOAD, 3);
            m.visitVarInsn(ALOAD, 0);
            m.visitFieldInsn(GETFIELD, name, f, item);
            m.visitMethodInsn(INVOKEINTERFACE, CONFIG + "IModuleConfigItem", "get", "()Ljava/lang/Object;", true);
            m.visitMethodInsn(INVOKEINTERFACE, "java/util/function/Consumer", "accept", "(Ljava/lang/Object;)V", true);
        }
        m.visitVarInsn(ALOAD, 3);
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEINTERFACE, GEAR + "IModule", "getContainer", "()" + STACK, true);
        m.visitMethodInsn(INVOKEINTERFACE, "java/util/function/Consumer", "accept", "(Ljava/lang/Object;)V", true);
        m.visitInsn(RETURN);
        m.visitMaxs(0, 0);
        return w.toByteArray();
    }

    private boolean allowed = true;

    private static ILangEntry lang(String key) {
        return () -> key;
    }

    private Class<?> flyClass(String name) throws Exception {
        Class<?> fly = load(name, Map.of(name, fly(name)));
        fly.getField("FLAG").set(null, lang("module.addon.fly_always"));
        fly.getField("LIMITED").set(null, lang("module.addon.limited"));
        fly.getField("MODE").set(null, lang("some.other.text"));
        fly.getField("ALLOWED").set(null, (BooleanSupplier) () -> allowed);
        fly.getField("FIRST").set(null, JetpackMode.NORMAL);
        fly.getField("NEXT").set(null, JetpackMode.HOVER);
        return fly;
    }

    private static NonNullSupplier<Object> maker(Class<?> type) {
        return () -> {
            try {
                return type.getConstructor().newInstance();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        };
    }

    private Class<?> moduleUses() throws Exception {
        String helper = GEAR + "IModuleHelper", armor = "mekanism/common/item/gear/ItemMekaSuitArmor", provider = "Lmekanism/api/providers/IItemProvider;";
        return uses("addon/ModuleUses",
                new Use("custom", INVOKESTATIC, GEAR + "ModuleData$ModuleDataBuilder", "custom", "(Lnet/minecraftforge/common/util/NonNullSupplier;" + provider + ")" + BUILDER),
                new Use("max", INVOKEVIRTUAL, GEAR + "ModuleData$ModuleDataBuilder", "maxStackSize", "(I)" + BUILDER),
                new Use("rarity", INVOKEVIRTUAL, GEAR + "ModuleData$ModuleDataBuilder", "rarity", "(Lnet/minecraft/world/item/Rarity;)" + BUILDER),
                new Use("data", INVOKESPECIAL, GEAR + "ModuleData", "<init>", "(" + BUILDER + ")V"),
                new Use("add", INVOKEVIRTUAL, armor, "addModule", "(" + STACK + "L" + GEAR + "ModuleData;)V"),
                new Use("remove", INVOKEVIRTUAL, armor, "removeModule", "(" + STACK + "L" + GEAR + "ModuleData;)V"),
                new Use("has", INVOKEVIRTUAL, armor, "hasModule", "(" + STACK + TYPE + ")Z"),
                new Use("get", INVOKEVIRTUAL, armor, "getModule", "(" + STACK + TYPE + ")L" + GEAR + "IModule;"),
                new Use("load", INVOKEINTERFACE, helper, "load", "(" + STACK + TYPE + ")L" + GEAR + "IModule;"),
                new Use("loadOwn", INVOKEVIRTUAL, "mekanism/common/content/gear/ModuleHelper", "load", "(" + STACK + TYPE + ")Lmekanism/common/content/gear/Module;"),
                new Use("all", INVOKEINTERFACE, helper, "loadAll", "(" + STACK + "Ljava/lang/Class;)Ljava/util/List;"),
                new Use("types", INVOKEINTERFACE, helper, "loadAllTypes", "(" + STACK + ")Ljava/util/List;"),
                new Use("instance", INVOKEINTERFACE, GEAR + "IModule", "getCustomInstance", "()L" + GEAR + "ICustomModule;"),
                new Use("item", INVOKEINTERFACE, GEAR + "IModule", "getContainer", "()" + STACK),
                new Use("hud", INVOKEINTERFACE, GEAR + "IModule", "renderHUD", "()Z"),
                new Use("register", INVOKEVIRTUAL, "mekanism/common/registration/impl/ModuleDeferredRegister", "register",
                        "(Ljava/lang/String;Lnet/minecraftforge/common/util/NonNullSupplier;" + provider + "Ljava/util/function/UnaryOperator;)Lmekanism/common/registration/impl/ModuleRegistryObject;"),
                new Use("registerItem", INVOKEVIRTUAL, "mekanism/common/registration/impl/ItemDeferredRegister", "registerModule",
                        "(Lmekanism/common/registration/impl/ModuleRegistryObject;)Lmekanism/common/registration/impl/ItemRegistryObject;"));
    }

    private static final IItemProvider ITEM = () -> Items.PAPER;

    private static Object value(IModuleContainer in, ModuleData<?> data, String id) {
        ModuleConfig<Object> config = in.get(MekanismAPI.MODULE_REGISTRY.wrapAsHolder(data)).getConfig(ResourceLocation.parse(id));
        return config == null ? null : config.get();
    }

    private static IModuleContainer in(ItemStack stack) {
        return IModuleHelper.INSTANCE.getModuleContainer(stack);
    }

    /** One unit and two at most: 10.7 takes the settings in two ways. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aModuleKeepsItsSettingsInTheItem() throws Exception {
        Class<?> use = moduleUses();
        for (int max = 1; max <= 2; max++) {
            Class<?> fly = flyClass("addon/Fly" + max);
            Object builder = OldMod.run(use, "custom", maker(fly), ITEM);
            if (max > 1) builder = OldMod.run(use, "max", builder, max);
            ModuleData data = OldMod.run(use, "data", builder);
            Registry.register(MekanismAPI.MODULE_REGISTRY, ResourceLocation.fromNamespaceAndPath("addon", "fly" + max), data);
            assertEquals(max, data.getMaxStackSize());

            ItemStack stack = new ItemStack(Items.STICK);
            assertFalse(OldMod.<Boolean>run(use, "has", null, stack, data));
            assertNull(OldMod.run(use, "load", IModuleHelper.INSTANCE, stack, data));
            for (int i = 0; i < max; i++) OldMod.run(use, "add", null, stack, data);
            assertTrue(OldMod.<Boolean>run(use, "has", null, stack, data));
            assertEquals(false, value(in(stack), data, "addon:fly_always"));
            assertEquals(true, value(in(stack), data, "addon:limited"));
            // no mod is being loaded here, so the setting without a text of its own is under the game's name, which 10.7 reads as its own
            String mode = "mekanism:mode";
            assertEquals(JetpackMode.NORMAL, value(in(stack), data, mode));

            IModule module = OldMod.run(use, "load", IModuleHelper.INSTANCE, stack, data);
            assertEquals(max, module.getInstalledCount());
            assertTrue(module.isEnabled());
            assertSame(stack, OldMod.run(use, "item", module));
            assertFalse(OldMod.<Boolean>run(use, "hud", module));
            Object own = OldMod.run(use, "instance", module);
            assertSame(fly, own.getClass());
            assertSame(own, OldMod.run(use, "instance", module));
            assertSame(fly, OldMod.run(use, "instance", OldMod.<Object>run(use, "loadOwn", IModuleHelper.INSTANCE, stack, data)).getClass());
            assertSame(fly, OldMod.run(use, "instance", OldMod.<Object>run(use, "get", null, stack, data)).getClass());
            assertEquals(1, OldMod.<List<?>>run(use, "all", IModuleHelper.INSTANCE, stack, fly).size());
            assertEquals(0, OldMod.<List<?>>run(use, "all", IModuleHelper.INSTANCE, stack, String.class).size());
            assertEquals(List.of(data), OldMod.run(use, "types", IModuleHelper.INSTANCE, stack));

            // the game's tick: 10.7's module, container and item reach the add-on's method, which changes two settings
            IModuleContainer before = in(stack);
            IModule nativeModule = before.get(MekanismAPI.MODULE_REGISTRY.wrapAsHolder(data));
            nativeModule.getCustomInstance().tickServer(nativeModule, before, stack, null);
            assertNotSame(before, in(stack));
            assertEquals(true, value(in(stack), data, "addon:fly_always"));
            assertEquals(JetpackMode.HOVER, value(in(stack), data, mode));

            // a module read again sees them, and so does what 10.7 saves
            List<Object> seen = new ArrayList<>();
            IModule now = in(stack).get(MekanismAPI.MODULE_REGISTRY.wrapAsHolder(data));
            now.getCustomInstance().addHUDStrings(now, in(stack), stack, null, (Consumer) seen::add);
            assertEquals(List.of(true, true, JetpackMode.HOVER, stack), seen);
            var ops = MigrateContext.registries().createSerializationContext(NbtOps.INSTANCE);
            var saved = ModuleContainer.CODEC.encodeStart(ops, (ModuleContainer) in(stack)).getOrThrow();
            ModuleContainer read = ModuleContainer.CODEC.parse(ops, saved).getOrThrow();
            assertEquals(in(stack), read);
            assertEquals(JetpackMode.HOVER, value(read, data, mode));

            // the config takes the setting away, and gives the player's choice back
            allowed = false;
            assertEquals(false, value(read, data, "addon:limited"));
            seen.clear();
            now.getCustomInstance().addHUDStrings(now, in(stack), stack, null, (Consumer) seen::add);
            assertEquals(false, seen.get(1));
            allowed = true;
            assertEquals(true, value(read, data, "addon:limited"));

            for (int i = 0; i < max; i++) OldMod.run(use, "remove", null, stack, data);
            assertFalse(OldMod.<Boolean>run(use, "has", null, stack, data));
        }
    }

    @Test
    void anAddOnRegistersItsModuleAndTheItem() throws Exception {
        Class<?> use = moduleUses(), fly = flyClass("addon/FlyRegistered");
        List<Object> builders = new ArrayList<>();
        UnaryOperator<Object> change = builder -> {
            builders.add(builder);
            try {
                return OldMod.run(use, "rarity", builder, Rarity.RARE);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        };
        ModuleRegistryObject<?> module = OldMod.run(use, "register", new ModuleDeferredRegister("addon"), "fly", maker(fly), ITEM, change);
        assertEquals("addon:fly", module.getId().toString());
        assertEquals(1, builders.size());
        assertEquals("addon:module_fly", OldMod.<net.neoforged.neoforge.registries.DeferredHolder<?, ?>>run(use, "registerItem", new ItemDeferredRegister("addon"), module).getId().toString());
    }

    @Test
    void settingsRefuseWhatTheyRefused() {
        ModuleEnumData<JetpackMode> data = new ModuleEnumData<>(JetpackMode.NORMAL, 2);
        assertEquals(2, data.getEnums().size());
        data.set(JetpackMode.values()[1]);
        assertSame(JetpackMode.values()[1], data.get());
        assertThrows(IllegalArgumentException.class, () -> data.set(JetpackMode.values()[2]));
        assertThrows(IllegalArgumentException.class, () -> new ModuleEnumData<>(JetpackMode.NORMAL, 0));
        assertThrows(IllegalArgumentException.class, () -> new ModuleEnumData<>(JetpackMode.values()[2], 2));
        CompoundTag tag = new CompoundTag();
        tag.putInt("mode", 77);
        data.read("mode", tag);
        assertSame(JetpackMode.NORMAL, data.get());
        ModuleColorData rgb = ModuleColorData.rgb(0x123456), argb = ModuleColorData.argb(0x123456);
        assertEquals(0xFF123456, rgb.get());
        assertEquals(0x123456, argb.get());
        rgb.set(0x010203);
        assertEquals(0xFF010203, rgb.get());
    }

    // ---- tanks

    private static final String TANK = CHEMICAL + "ChemicalTankBuilder$BasicGasTank", TANK_NEW = "(JLjava/util/function/BiPredicate;Ljava/util/function/BiPredicate;"
            + "Ljava/util/function/Predicate;L" + CHEMICAL + "attribute/ChemicalAttributeValidator;Lmekanism/api/IContentsListener;)V";

    /** {@code class Tank extends BasicGasTank { long getCapacity() { return 500; } }}. */
    private static byte[] tank(String name) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(V17, ACC_PUBLIC | ACC_SUPER, name, null, TANK, null);
        w.visitInnerClass(TANK, CHEMICAL + "ChemicalTankBuilder", "BasicGasTank", ACC_PUBLIC | ACC_STATIC);
        var m = w.visitMethod(ACC_PUBLIC, "<init>", TANK_NEW, null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(LLOAD, 1);
        for (int i = 3; i <= 7; i++) m.visitVarInsn(ALOAD, i);
        m.visitMethodInsn(INVOKESPECIAL, TANK, "<init>", TANK_NEW, false);
        m.visitInsn(RETURN);
        m.visitMaxs(0, 0);
        m = w.visitMethod(ACC_PUBLIC, "getCapacity", "()J", null, null);
        m.visitLdcInsn(500L);
        m.visitInsn(LRETURN);
        m.visitMaxs(0, 0);
        return w.toByteArray();
    }

    private static Chemical chemical(String name, mekanism.api.chemical.ChemicalBuilder builder) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", name);
        if (!MekanismAPI.CHEMICAL_REGISTRY.containsKey(id)) Registry.register(MekanismAPI.CHEMICAL_REGISTRY, id, new Chemical(builder));
        return MekanismAPI.CHEMICAL_REGISTRY.get(id);
    }

    private static final ResourceLocation PICTURE = ResourceLocation.fromNamespaceAndPath("addon", "block/any");

    @Test
    void anAddOnsGasTankHoldsAndSavesGasOnly() throws Exception {
        String tank = "addon/Tank", gas = "L" + CHEMICAL + "gas/GasStack;", stack = "L" + CHEMICAL + "ChemicalStack;";
        Class<?> use = load("addon/TankUses", Map.of(tank, tank(tank), "addon/TankUses", OldMod.uses("addon/TankUses",
                new Use("make", INVOKESPECIAL, tank, "<init>", TANK_NEW),
                new Use("save", INVOKEVIRTUAL, tank, "serializeNBT", "()" + TAG),
                new Use("read", INVOKEVIRTUAL, tank, "deserializeNBT", "(" + TAG + ")V"),
                new Use("saveAny", INVOKEINTERFACE, CHEMICAL + "gas/IGasTank", "serializeNBT", "()" + TAG),
                new Use("insert", INVOKEVIRTUAL, tank, "insertChemical", "(" + stack + "Lmekanism/api/Action;)" + stack),
                new Use("tanks", INVOKEINTERFACE, CHEMICAL + "gas/IGasHandler", "getTanks", "()I"),
                new Use("capacity", INVOKEINTERFACE, CHEMICAL + "gas/IGasHandler", "getTankCapacity", "(I)J"),
                new Use("empty", INVOKEINTERFACE, CHEMICAL + "gas/IGasTank", "createStack", "(" + gas + "J)" + gas))));
        Chemical gasType = chemical("tank_gas", ChemicalCompat.gas(PICTURE)), dye = chemical("tank_dye", ChemicalCompat.pigment(PICTURE));
        int[] changes = {0};
        BiPredicate<Object, Object> any = (a, b) -> true;
        Predicate<Object> valid = a -> true;
        Object[] made = {9000L, any, any, valid, null, (IContentsListener) () -> changes[0]++};
        Object own = OldMod.run(use, "make", made);
        assertTrue(own instanceof IGasHandler);
        assertEquals(1, OldMod.<Integer>run(use, "tanks", own));
        assertEquals(500L, OldMod.<Long>run(use, "capacity", own, 0));
        assertEquals(new CompoundTag(), OldMod.run(use, "save", own));
        ChemicalStack left = OldMod.run(use, "insert", own, new ChemicalStack(gasType, 700), Action.EXECUTE);
        assertEquals(200, left.getAmount());
        assertEquals(1, changes[0]);
        ChemicalStack refused = OldMod.run(use, "insert", OldMod.<Object>run(use, "make", made), new ChemicalStack(dye, 5), Action.EXECUTE);
        assertEquals(5, refused.getAmount());

        CompoundTag saved = OldMod.run(use, "save", own);
        assertEquals("lctest:tank_gas", saved.getCompound("stored").getString("gasName"));
        assertEquals(500, saved.getCompound("stored").getLong("amount"));
        assertEquals(saved, OldMod.run(use, "saveAny", own));
        Object other = OldMod.run(use, "make", made);
        OldMod.run(use, "read", other, saved);
        assertEquals(saved, OldMod.run(use, "save", other));
        assertEquals(7, OldMod.<ChemicalStack>run(use, "empty", other, new ChemicalStack(gasType, 700), 7L).getAmount());
    }

    @Test
    void theTankBuildersMakeTanksOfTheirKind() throws Exception {
        String builder = CHEMICAL + "ChemicalTankBuilder", tank = "L" + CHEMICAL + "IChemicalTank;";
        List<Use> uses = new ArrayList<>(List.of(new Use("create", INVOKEVIRTUAL, builder, "create", "(JLmekanism/api/IContentsListener;)" + tank),
                new Use("output", INVOKEVIRTUAL, builder, "output", "(JLmekanism/api/IContentsListener;)" + tank)));
        String[] kinds = {"GAS", "INFUSION", "PIGMENT", "SLURRY"};
        for (String k : kinds) uses.add(new Use(k, GETSTATIC, builder, k, "L" + builder + ";"));
        Class<?> use = uses("addon/BuilderUses", uses.toArray(Use[]::new));
        Chemical[] each = {chemical("b_gas", ChemicalCompat.gas(PICTURE)), chemical("b_infuse", ChemicalCompat.infuseType(PICTURE)), chemical("b_pigment", ChemicalCompat.pigment(PICTURE)),
                chemical("b_slurry", ChemicalCompat.slurry(PICTURE))};
        for (int k = 0; k < 4; k++) {
            mekanism.api.chemical.IChemicalTank made = OldMod.run(use, "create", OldMod.<Object>run(use, kinds[k]), 100L, null);
            for (int c = 0; c < 4; c++) assertEquals(k == c, made.isValid(new ChemicalStack(each[c], 1)), kinds[k] + " " + c);
        }
        mekanism.api.chemical.IChemicalTank out = OldMod.run(use, "output", OldMod.<Object>run(use, "GAS"), 100L, null);
        assertEquals(9, out.insert(new ChemicalStack(each[0], 9), Action.EXECUTE, mekanism.api.AutomationType.EXTERNAL).getAmount());
        assertEquals(0, out.insert(new ChemicalStack(each[0], 9), Action.EXECUTE, mekanism.api.AutomationType.INTERNAL).getAmount());
        assertThrows(IllegalArgumentException.class, () -> ChemicalTankBuilder.GAS.create(-1, null));
    }

    // ---- registry objects

    /** An add-on's list of machines: {@code MekanismBlocks.X.getBlock()} and {@code getItemStack()}. */
    @Test
    void registeredBlocksAndItemsGiveTheirBlockAndStack() throws Exception {
        String impl = "mekanism/common/registration/impl/";
        Class<?> use = uses("addon/RegisteredUses", new Use("block", INVOKEVIRTUAL, impl + "BlockRegistryObject", "getBlock", "()Lnet/minecraft/world/level/block/Block;"),
                new Use("stack", INVOKEVIRTUAL, impl + "BlockRegistryObject", "getItemStack", "()" + STACK),
                new Use("itemStack", INVOKEVIRTUAL, impl + "ItemRegistryObject", "getItemStack", "()" + STACK));
        ResourceLocation stone = ResourceLocation.withDefaultNamespace("stone"), stick = ResourceLocation.withDefaultNamespace("stick");
        var block = new mekanism.common.registration.impl.BlockRegistryObject<>(
                net.neoforged.neoforge.registries.DeferredHolder.<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.Block>create(net.minecraft.core.registries.Registries.BLOCK, stone),
                net.neoforged.neoforge.registries.DeferredHolder.<net.minecraft.world.item.Item, net.minecraft.world.item.Item>create(net.minecraft.core.registries.Registries.ITEM, stone));
        assertSame(net.minecraft.world.level.block.Blocks.STONE, OldMod.run(use, "block", block));
        ItemStack stack = OldMod.run(use, "stack", block);
        assertSame(Items.STONE, stack.getItem());
        assertEquals(1, stack.getCount());
        ItemStack item = OldMod.run(use, "itemStack", new mekanism.common.registration.impl.ItemRegistryObject<>(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, stick)));
        assertSame(Items.STICK, item.getItem());
        assertEquals(1, item.getCount());
    }

    // ---- places and radiation

    @Test
    void aPlaceIsSavedAndNamedAsItWas() throws Exception {
        String c = "L" + COORD + ";";
        Class<?> use = uses("addon/PlaceUses", new Use("make", INVOKESPECIAL, COORD, "<init>", "(Lnet/minecraft/core/Vec3i;Lnet/minecraft/resources/ResourceKey;)V"),
                new Use("write", INVOKEVIRTUAL, COORD, "write", "(" + TAG + ")" + TAG), new Use("read", INVOKESTATIC, COORD, "read", "(" + TAG + ")" + c),
                new Use("offset", INVOKEVIRTUAL, COORD, "offset", "(Lnet/minecraft/core/Direction;I)" + c),
                new Use("level", INVOKEINTERFACE, "mekanism/api/radiation/IRadiationManager", "getRadiationLevel", "(" + c + ")D"),
                new Use("dump", INVOKEINTERFACE, "mekanism/api/radiation/IRadiationManager", "dumpRadiation", "(" + c + "L" + CHEMICAL + "gas/GasStack;)Z"));
        Object place = OldMod.run(use, "make", new BlockPos(1, -2, 3), Level.NETHER);
        CompoundTag tag = OldMod.run(use, "write", place, new CompoundTag());
        assertEquals("minecraft:the_nether", tag.getString("dimension"));
        assertEquals(-2, tag.getInt("y"));
        assertEquals(place, OldMod.run(use, "read", tag));
        assertEquals(place.hashCode(), OldMod.run(use, "read", tag).hashCode());
        assertEquals("[Coord4D: 1, -2, 7, dim=minecraft:the_nether]", OldMod.run(use, "offset", place, Direction.SOUTH, 4).toString());
        List<Object> asked = new ArrayList<>();
        var manager = (IRadiationManager) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IRadiationManager.class}, (proxy, method, args) -> {
            asked.add(args[0]);
            return method.getReturnType() == boolean.class ? (Object) true : (Object) 2.5;
        });
        assertEquals(2.5, OldMod.<Double>run(use, "level", manager, place));
        assertTrue(OldMod.<Boolean>run(use, "dump", manager, place, ChemicalStack.EMPTY));
        GlobalPos there = GlobalPos.of(Level.NETHER, new BlockPos(1, -2, 3));
        assertEquals(List.of(there, there), asked);
    }

    // ---- the rest

    @Test
    void coolantsAndFuelsKeepTheirNumbers() throws Exception {
        String gas = CHEMICAL + "gas/attribute/GasAttributes$", coolants = "mekanism/common/registries/MekanismGases$Coolants";
        Class<?> use = uses("addon/CoolantUses", new Use("cooled", GETSTATIC, coolants, "SODIUM_COOLANT", "L" + gas + "CooledCoolant;"),
                new Use("heated", GETSTATIC, coolants, "HEATED_SODIUM_COOLANT", "L" + gas + "HeatedCoolant;"),
                new Use("enthalpy", INVOKEVIRTUAL, gas + "Coolant", "getThermalEnthalpy", "()D"), new Use("conductivity", INVOKEVIRTUAL, gas + "Coolant", "getConductivity", "()D"),
                new Use("fuel", INVOKESPECIAL, gas + "Fuel", "<init>", "(I" + FLOATING + ")V"), new Use("perTick", INVOKEVIRTUAL, gas + "Fuel", "getEnergyPerTick", "()" + FLOATING),
                new Use("ticks", INVOKEVIRTUAL, gas + "Fuel", "getBurnTicks", "()I"));
        for (String c : new String[] {"cooled", "heated"}) {
            Object coolant = OldMod.run(use, c);
            assertEquals(5.0, OldMod.<Double>run(use, "enthalpy", coolant));
            assertEquals(1.0, OldMod.<Double>run(use, "conductivity", coolant));
        }
        assertEquals("2", OldMod.run(use, "perTick", OldMod.<Object>run(use, "fuel", 20, FloatingLong.create(40))).toString());
        // less than a joule a tick: 10.7 alone refuses it; the fuel holds the energy it held, not a joule for every tick
        Object weak = OldMod.run(use, "fuel", 20, FloatingLong.create(5));
        assertEquals("1", OldMod.run(use, "perTick", weak).toString());
        assertEquals(5, OldMod.<Integer>run(use, "ticks", weak));
        assertEquals(1, OldMod.<Integer>run(use, "ticks", OldMod.<Object>run(use, "fuel", 20, FloatingLong.create(0.25))));
        assertEquals(20, OldMod.<Integer>run(use, "ticks", OldMod.<Object>run(use, "fuel", 20, FloatingLong.create(40))));
    }

    /** An add-on's own energy handler, in the numbers it knew: it answers {@code HAS} and keeps what it was given in {@code GOT}. */
    private static byte[] handler(String name) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(V17, ACC_PUBLIC | ACC_SUPER, name, null, "java/lang/Object", new String[] {"mekanism/api/energy/IStrictEnergyHandler"});
        for (String f : new String[] {"HAS", "GOT"}) w.visitField(ACC_PUBLIC | ACC_STATIC, f, FLOATING, null, null);
        var c = w.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitVarInsn(ALOAD, 0);
        c.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        c.visitInsn(RETURN);
        c.visitMaxs(0, 0);
        var n = w.visitMethod(ACC_PUBLIC, "getEnergyContainerCount", "()I", null, null);
        n.visitInsn(ICONST_1);
        n.visitInsn(IRETURN);
        n.visitMaxs(0, 0);
        String moved = FLOATING + "Lmekanism/api/Action;)" + FLOATING;
        String[][] methods = {{"getEnergy", "(I)" + FLOATING, "0"}, {"getMaxEnergy", "(I)" + FLOATING, "0"}, {"getNeededEnergy", "(I)" + FLOATING, "0"},
                {"setEnergy", "(I" + FLOATING + ")V", "2"}, {"insertEnergy", "(I" + moved, "2"}, {"extractEnergy", "(I" + moved, "2"},
                {"insertEnergy", "(" + moved, "1"}, {"extractEnergy", "(" + moved, "1"}};
        for (String[] each : methods) {
            var m = w.visitMethod(ACC_PUBLIC, each[0], each[1], null, null);
            if (!each[2].equals("0")) {
                m.visitVarInsn(ALOAD, Integer.parseInt(each[2]));
                m.visitFieldInsn(PUTSTATIC, name, "GOT", FLOATING);
            }
            if (each[1].endsWith("V")) {
                m.visitInsn(RETURN);
            } else {
                m.visitFieldInsn(GETSTATIC, name, "HAS", FLOATING);
                m.visitInsn(ARETURN);
            }
            m.visitMaxs(0, 0);
        }
        return w.toByteArray();
    }

    @Test
    void anAddOnsOwnEnergyHandlerAnswersTheLibrary() throws Exception {
        Class<?> own = load("addon/Battery", Map.of("addon/Battery", handler("addon/Battery")));
        var energy = (mekanism.api.energy.IStrictEnergyHandler) own.getConstructor().newInstance();
        own.getField("HAS").set(null, FloatingLong.create(7.5));
        var got = own.getField("GOT");
        assertEquals(List.of(7L, 7L, 7L), List.of(energy.getEnergy(0), energy.getMaxEnergy(0), energy.getNeededEnergy(0)));
        energy.setEnergy(0, 12);
        assertEquals("12", got.get(null).toString());
        // it left seven and a half: eight did not go in
        assertEquals(8, energy.insertEnergy(0, 20, Action.EXECUTE));
        assertEquals("20", got.get(null).toString());
        assertEquals(8, energy.insertEnergy(21, Action.EXECUTE));
        assertEquals("21", got.get(null).toString());
        assertEquals(7, energy.extractEnergy(0, 22, Action.EXECUTE));
        assertEquals("22", got.get(null).toString());
        assertEquals(7, energy.extractEnergy(23, Action.EXECUTE));
        assertEquals("23", got.get(null).toString());
    }

    private static final class Store implements IEnergyContainer {
        long energy = 10;

        @Override
        public long getEnergy() {
            return energy;
        }

        @Override
        public void setEnergy(long energy) {
            this.energy = energy;
        }

        @Override
        public long getMaxEnergy() {
            return 100;
        }

        @Override
        public void onContentsChanged() {
        }

        @Override
        public void deserializeNBT(net.minecraft.core.HolderLookup.Provider provider, CompoundTag nbt) {
        }
    }

    @Test
    void anEnergyContainerCountsInFloatingLong() throws Exception {
        String c = "mekanism/api/energy/IEnergyContainer", how = "Lmekanism/api/Action;Lmekanism/api/AutomationType;";
        Class<?> use = uses("addon/EnergyUses", new Use("get", INVOKEINTERFACE, c, "getEnergy", "()" + FLOATING), new Use("needed", INVOKEINTERFACE, c, "getNeeded", "()" + FLOATING),
                new Use("insert", INVOKEINTERFACE, c, "insert", "(" + FLOATING + how + ")" + FLOATING), new Use("extract", INVOKEINTERFACE, c, "extract", "(" + FLOATING + how + ")" + FLOATING));
        Store store = new Store();
        assertEquals("10", OldMod.run(use, "get", store).toString());
        assertEquals("90", OldMod.run(use, "needed", store).toString());
        assertEquals("10.5000", OldMod.run(use, "insert", store, FloatingLong.create(100.5), Action.EXECUTE, mekanism.api.AutomationType.MANUAL).toString());
        assertEquals(100, store.energy);
        assertEquals("30", OldMod.run(use, "extract", store, FloatingLong.create(30), Action.EXECUTE, mekanism.api.AutomationType.MANUAL).toString());
        assertEquals(70, store.energy);
    }

    @Test
    void theFourKindsAreOneInTheSideConfiguration() throws Exception {
        String type = "mekanism/common/lib/transmitter/TransmissionType", info = "mekanism/common/tile/component/config/ConfigInfo", data = "Lmekanism/common/tile/component/config/DataType;";
        Class<?> use = uses("addon/SideUses", new Use("GAS", GETSTATIC, type, "GAS", "L" + type + ";"), new Use("SLURRY", GETSTATIC, type, "SLURRY", "L" + type + ";"),
                new Use("set", INVOKEVIRTUAL, info, "setDataType", "(" + data + "[Lmekanism/api/RelativeSide;)V"),
                new Use("sides", INVOKEVIRTUAL, info, "getSides", "(Ljava/util/function/Predicate;)Ljava/util/Set;"));
        assertSame(TransmissionType.CHEMICAL, OldMod.run(use, "GAS"));
        assertSame(TransmissionType.CHEMICAL, OldMod.run(use, "SLURRY"));
        ConfigInfo sides = new ConfigInfo();
        OldMod.run(use, "set", sides, DataType.INPUT, new RelativeSide[] {RelativeSide.TOP, RelativeSide.BACK});
        assertEquals(DataType.INPUT, sides.getDataType(RelativeSide.TOP));
        assertEquals(DataType.INPUT, sides.getDataType(RelativeSide.BACK));
        assertEquals(DataType.NONE, sides.getDataType(RelativeSide.FRONT));
        // which way the machine faces is only known when it was asked for the configuration
        assertThrows(java.lang.reflect.InvocationTargetException.class, () -> OldMod.run(use, "sides", sides, (Predicate<Object>) t -> true));
    }
}
