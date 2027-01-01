package org.kylebeep.legacyconnector.mixinplugin.late;

import com.mojang.serialization.Dynamic;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.Caps1201;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.INBTSerializable;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStackSimple;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.OldForgeStacks;
import org.kylebeep.legacyconnector.core.OldStackTags;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyComponents;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Data as Forge 1.16.5 (2586) and 1.20.1 (3465) wrote it, through the game's own upgrade and the classes the class path gives, in a JVM of its own. */
public final class OriginalForgeItemsRun {
    private OriginalForgeItemsRun() {}

    private static PrintStream out;
    private static Counter last;

    /** A number a mod keeps in every stick. */
    static final class Counter implements ICapabilityProvider, INBTSerializable<CompoundTag> {
        int value;

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            if (value != 0) tag.putInt("value", value);
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag tag) {
            value = tag.getInt("value");
        }
    }

    /** An item whose {@code initCapabilities} gives a small inventory, as a translated mod's; Forge saved it under {@code Parent}. */
    private static final class Holding extends Item implements Caps1201.InitCapabilities1201 {
        Holding() {
            super(new Item.Properties());
        }

        @Override
        public ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag nbt) {
            return lastHeld = new Held();
        }
    }

    private static Held lastHeld;

    static final class Held implements ICapabilityProvider, INBTSerializable<CompoundTag> {
        ItemStack stack = ItemStack.EMPTY;

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            return LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            ListTag items = new ListTag();
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putInt("Slot", 0);
                items.add(ItemStackNbt.save(stack, entry));
            }
            CompoundTag tag = new CompoundTag();
            tag.put("Items", items);
            tag.putInt("Size", 1);
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag tag) {
            stack = ItemStackNbt.of(tag.getList("Items", Tag.TAG_COMPOUND).getCompound(0));
        }
    }

    private interface Case {
        String run() throws Exception;
    }

    private static void line(String name, Case c) {
        String answer;
        try {
            answer = c.run();
        } catch (Exception | LinkageError e) {
            answer = e.toString();
            e.printStackTrace();
        }
        out.println(name + ": " + answer);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        register("forge_caps", CompatComponents.FORGE_CAPS, DataComponentType.<CompoundTag>builder().persistent(CompoundTag.CODEC).build());
        register("fluid_content", LegacyComponents.FLUID_CONTENT, DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).build());
        OpenItemRegistry items = OpenItemRegistry.open();
        for (String name : new String[] {"abyss_staff", "dark_wand"}) Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("goety", name), new Holding());
        for (String name : new String[] {"steaming_focus", "recall_focus"})
            Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("goety", name), new Item(new Item.Properties()));
        for (String name : new String[] {"toolbox", "jerrycan"})
            Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("immersiveengineering", name), new Item(new Item.Properties().stacksTo(1)));
        items.restore();
        NeoForge.EVENT_BUS.start();
        NeoForge.EVENT_BUS.addListener((Class) AttachCapabilitiesEvent.class, (Consumer) (Consumer<AttachCapabilitiesEvent<?>>) event -> {
            if (event.getObject() instanceof ItemStack stack && stack.is(Items.STICK)) {
                event.addCapability(ResourceLocation.fromNamespaceAndPath("test", "counter"), last = new Counter());
            }
        });
        out = new PrintStream(new FileOutputStream(args[0]), true);
        line("no mod of these versions", () -> "caps " + caps(read(fixed(References.ITEM_STACK, STICK, 3465))));
        OldForgeStacks.enable();
        for (int from : new int[] {2586, 3465}) {
            line("stack " + from, () -> stack(from));
            line("player " + from, () -> player(from));
            line("entity " + from, () -> entity(from));
            line("fluid " + from, () -> fluid(from));
            line("modifier " + from, () -> modifier(from));
            line("effects " + from, () -> effects(from));
            line("item modifier " + from, () -> itemModifier(from));
        }
        line("real staff", OriginalForgeItemsRun::realStaff);
        line("real wand", OriginalForgeItemsRun::realWand);
        line("real mob", OriginalForgeItemsRun::realMob);
        line("real effect", OriginalForgeItemsRun::realEffect);
        line("tag of an earlier build", OriginalForgeItemsRun::earlierTag);
        line("chunk", OriginalForgeItemsRun::chunk);
        line("empty data", () -> "caps " + read(fixed(References.ITEM_STACK, "{id:\"minecraft:stick\",Count:1b,ForgeCaps:{}}", 3465)).has(CompatComponents.FORGE_CAPS.get()));
        line("nested in a mod's data", OriginalForgeItemsRun::nested);
        line("tag written again", OriginalForgeItemsRun::reused);
        line("fluid of an earlier build", OriginalForgeItemsRun::earlierFluid);
        line("full or empty", OriginalForgeItemsRun::simple);
        line("another mod's handler", OriginalForgeItemsRun::foreign);
        line("modifier doubled by an earlier build", OriginalForgeItemsRun::doubled);
        line("modifier added unasked", OriginalForgeItemsRun::unasked);
        line("modifier of worn equipment", OriginalForgeItemsRun::worn);
        line("block state", OriginalForgeItemsRun::blockState);
        line("item handler", OriginalForgeItemsRun::handler);
        line("original chests 1.16.5", () -> originalChests(2586));
        line("original chests 1.20.1", () -> originalChests(3465));
        line("readers", OriginalForgeItemsRun::readers);
        line("fluid readers", OriginalForgeItemsRun::fluidReaders);
        line("offers", OriginalForgeItemsRun::offers);
        line("round trips", OriginalForgeItemsRun::roundTrips);
        line("changed by a mod", OriginalForgeItemsRun::changed);
        line("not 1.12.2's", OriginalForgeItemsRun::whose);
        line("name taken out of 1.7.10's tag", OriginalForgeItemsRun::unnamed);
        line("a present mod's own number", OriginalForgeItemsRun::ownNumber);
        line("unmarked 1.12.2 entries", OriginalForgeItemsRun::unmarked);
        line("plain stacks", OriginalForgeItemsRun::plain); // with a mod of 1.12.2 hosted, as the line before leaves it
        System.exit(0);
    }

    private static void register(String name, DeferredHolder<DataComponentType<?>, ?> holder, DataComponentType<?> type) throws Exception {
        var types = (MappedRegistry<DataComponentType<?>>) BuiltInRegistries.DATA_COMPONENT_TYPE;
        types.unfreeze();
        Registry.register(types, ResourceLocation.fromNamespaceAndPath("legacyconnector", name), type);
        types.freeze();
        var field = DeferredHolder.class.getDeclaredField("holder");
        field.setAccessible(true);
        field.set(holder, Holder.direct(type));
    }

    private static CompoundTag fixed(com.mojang.datafixers.DSL.TypeReference type, String old, int from) throws Exception {
        return (CompoundTag) DataFixers.getDataFixer().update(type, new Dynamic<>(NbtOps.INSTANCE, (Tag) TagParser.parseTag(old)), from,
                SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
    }

    private static ItemStack read(Tag stack) {
        return ItemStack.parse(MigrateContext.provider(), stack).orElseThrow();
    }

    /** What the game writes; the mixin that brings the capabilities' data into the component first is not in this JVM. */
    private static Tag write(ItemStack stack) {
        Caps1201.writeBack(stack);
        return stack.save(MigrateContext.provider());
    }

    /** What the mod's provider has after the stack was read. */
    private static int caps(ItemStack stack) {
        last = null;
        Caps1201.attach(stack);
        return last == null ? -1 : last.value;
    }

    private static final String CAPS = "ForgeCaps:{\"test:counter\":{value:7},Parent:{Items:[{Slot:0b,id:\"minecraft:stick\",Count:3b,ForgeCaps:{\"test:counter\":{value:2}}}]}}";
    private static final String STICK = "{id:\"minecraft:stick\",Count:1b,tag:{own:1}," + CAPS + "}";

    private static String stack(int from) throws Exception {
        CompoundTag now = fixed(References.ITEM_STACK, STICK, from);
        ItemStack stack = read(now);
        CompoundTag kept = stack.getOrDefault(CompatComponents.FORGE_CAPS.get(), new CompoundTag());
        ItemStack inside = ItemStackNbt.of(kept.getCompound("Parent").getList("Items", Tag.TAG_COMPOUND).getCompound(0));
        String nested = inside.getCount() + " with " + caps(inside);
        String answer = "own " + ItemStackNbt.getTag(stack).getInt("own") + " left over " + now.contains("ForgeCaps") + " read " + caps(stack) + " nested " + nested;
        ItemStack again = read(write(stack));
        answer += " again " + caps(again);
        last.value = 5;
        ItemStack changed = read(write(again));
        answer += " changed " + caps(changed);
        last.value = 0;
        ItemStack emptied = read(write(changed));
        return answer + " emptied " + caps(emptied) + " " + emptied.has(CompatComponents.FORGE_CAPS.get());
    }

    // the next four were saved by Forge 1.20.1 itself: they are in structures mods ship (Goety Awaken, Goety Revelation)
    private static final String STAFF = "{Slot:0,ForgeCaps:{Parent:{Size:1,Items:[{Slot:0,id:\"goety:steaming_focus\",Count:1b}]}},id:\"goety:abyss_staff\",Count:1b,"
            + "tag:{\"Soul Cost\":4,cap:{Size:1,Items:[{Slot:0,id:\"goety:steaming_focus\",Count:1b}]},\"Soul Use\":4,\"goety-dirty\":0b,Cooldown:8,Duration:72000,"
            + "\"Cast Time\":72000,Shots:0}}";
    private static final String NAMED = "RepairCost:0,display:{Name:\"{\\\"text\\\":\\\"\u8ff7\u955c\u8f6e\u56de\\\"}\"}";
    private static final String WAND = "{ForgeCaps:{Parent:{Size:1,Items:[{Slot:0,id:\"goety:recall_focus\",Count:1b,tag:{" + NAMED + "}}]}},id:\"goety:dark_wand\",Count:1b,"
            + "tag:{RepairCost:0,\"Soul Cost\":1000,\"Soul Use\":1,\"goety-dirty\":1b,Cooldown:0,\"Cast Time\":10,Duration:10,Shots:0}}";
    private static final String HEALTH = "{Base:20.0d,Modifiers:[{Operation:0,UUID:[I;-1618072756,979197198,-1618072756,979177119],Amount:14.0d,"
            + "Name:\"Snareling Enhancement Health Bonus\"},{Operation:0,UUID:[I;0,0,0,0],Amount:266.0d,Name:\"\u6c38\u4e45\u751f\u547d\"}],Name:\"minecraft:generic.max_health\"}";
    private static final String DAMAGE = "{Base:3.0d,Modifiers:[{Operation:0,UUID:[I;-876951851,2092977046,-1212533328,694677692],Amount:3.5d,"
            + "Name:\"Blastling Enhancement Damage Bonus\"},{Operation:0,UUID:[I;-265047930,-1973533454,-2041214835,-687838948],Amount:3.0d,Name:\"effect.goety.buff 2\"}],"
            + "Name:\"minecraft:generic.attack_damage\"}";

    /** What the item of this stack holds after it was read. */
    private static ItemStack held(ItemStack stack) {
        Caps1201.attach(stack);
        return lastHeld.stack;
    }

    private static String heldName(ItemStack stack) {
        ItemStack held = held(stack);
        return held.isEmpty() ? "-" : BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
    }

    private static String realStaff() throws Exception {
        CompoundTag old = TagParser.parseTag(STAFF).getCompound("tag");
        ItemStack stack = read(fixed(References.ITEM_STACK, STAFF, 3465));
        String answer = "holds " + heldName(stack) + " tag " + old.equals(ItemStackNbt.getTag(stack).copy());
        ItemStack again = read(write(stack));
        answer += " again " + heldName(again) + " tag " + old.equals(ItemStackNbt.getTag(again).copy());
        lastHeld.stack = ItemStack.EMPTY;
        answer += " taken out " + heldName(again);
        return answer + " again " + heldName(read(write(again)));
    }

    private static String realWand() throws Exception {
        ItemStack stack = read(fixed(References.ITEM_STACK, WAND, 3465));
        String answer = "holds " + heldName(stack) + " name " + held(stack).getHoverName().getString().equals("\u8ff7\u955c\u8f6e\u56de");
        ItemStack again = read(write(stack));
        return answer + " again " + heldName(again) + " name " + held(again).getHoverName().getString().equals("\u8ff7\u955c\u8f6e\u56de");
    }

    private static AttributeInstance ofMob(Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, String saved) throws Exception {
        CompoundTag now = fixed(References.ENTITY, "{id:\"minecraft:zombie\",Attributes:[" + saved + "]}", 3465);
        AttributeInstance a = new AttributeInstance(attribute, x -> {});
        a.load(now.getList("attributes", Tag.TAG_COMPOUND).getCompound(0));
        return a;
    }

    private static String exact(AttributeInstance a) {
        return a.getValue() + "/" + a.getModifiers().size();
    }

    private static String again(AttributeInstance a) {
        AttributeInstance read = new AttributeInstance(a.getAttribute(), x -> {});
        read.load(a.save());
        return exact(a) + " again " + exact(read);
    }

    private static UUID uuid(int... ints) {
        return net.minecraft.core.UUIDUtil.uuidFromIntArray(ints);
    }

    private static String amount(AttributeInstance a, UUID id) {
        AttributeModifier found = HolderCompat.getModifier(a, id);
        return found == null ? "none" : String.valueOf(found.amount());
    }

    private static String realMob() throws Exception {
        AttributeInstance health = ofMob(Attributes.MAX_HEALTH, HEALTH);
        UUID bonus = uuid(-1618072756, 979197198, -1618072756, 979177119);
        String answer = exact(health) + " found " + amount(health, bonus) + " " + amount(health, uuid(0, 0, 0, 0)) + again(health).substring(exact(health).length());
        HolderCompat.removeModifier(health, bonus);
        return answer + " one removed " + again(health);
    }

    private static String realEffect() throws Exception {
        AttributeInstance damage = ofMob(Attributes.ATTACK_DAMAGE, DAMAGE);
        String answer = again(damage);
        damage.removeModifier(HolderCompat.modifierId(uuid(-265047930, -1973533454, -2041214835, -687838948)));
        return answer + " ended " + again(damage);
    }

    /** Written by an earlier build into a tag of an original world, which still has the old data; then one this build wrote and a mod changed. */
    private static String earlierTag() throws Exception {
        CompoundTag tag = TagParser.parseTag(STICK.replaceFirst("\\{", "{count:1,components:{\"legacyconnector:forge_caps\":{\"test:counter\":{value:9}}},"));
        ItemStack stack = ItemStackNbt.of(tag);
        String answer = "component " + caps(stack);
        CompoundTag saved = ItemStackNbt.save(stack, new CompoundTag());
        saved.getCompound("ForgeCaps").getCompound("test:counter").putInt("value", 4);
        return answer + " changed by a mod " + caps(ItemStackNbt.of(saved));
    }

    private static String player(int from) throws Exception {
        CompoundTag now = fixed(References.PLAYER, "{Inventory:[" + STICK.replaceFirst("\\{", "{Slot:3b,") + ",{Slot:4b,id:\"minecraft:shulker_box\",Count:1b,tag:{BlockEntityTag:{Items:["
                + STICK.replaceFirst("\\{", "{Slot:9b,") + "]}}}],EnderItems:[" + STICK.replaceFirst("\\{", "{Slot:1b,") + "]}", from);
        ListTag items = now.getList("Inventory", Tag.TAG_COMPOUND);
        ItemStack box = read(items.getCompound(1));
        ItemStack inBox = box.get(net.minecraft.core.component.DataComponents.CONTAINER).getStackInSlot(9);
        return "slot " + items.getCompound(0).getByte("Slot") + " " + caps(read(items.getCompound(0))) + " box " + caps(inBox)
                + " ender chest " + caps(read(now.getList("EnderItems", Tag.TAG_COMPOUND).getCompound(0)));
    }

    private static String entity(int from) throws Exception {
        CompoundTag now = fixed(References.ENTITY, "{id:\"minecraft:zombie\",HandItems:[" + STICK + ",{}],ForgeCaps:{\"test:mob\":{n:4}}}", from);
        return "held " + caps(read(now.getList("HandItems", Tag.TAG_COMPOUND).getCompound(0))) + " mob " + now.getCompound("ForgeCaps").getCompound("test:mob").getInt("n");
    }

    private static String chunk() throws Exception {
        CompoundTag now = fixed(References.CHUNK, "{DataVersion:2586,__context:{dimension:\"minecraft:overworld\"},Level:{Status:\"full\",xPos:0,zPos:0,Sections:[],Entities:[],"
                + "ForgeCaps:{\"test:chunk\":{n:6}},TileEntities:[{id:\"minecraft:chest\",x:1,y:64,z:1,Items:[" + STICK.replaceFirst("\\{", "{Slot:0b,")
                + "],ForgeCaps:{\"test:chest\":{n:8}}}]}}", 2586);
        CompoundTag chest = now.getList("block_entities", Tag.TAG_COMPOUND).getCompound(0);
        return "chunk " + now.getCompound("ForgeCaps").getCompound("test:chunk").getInt("n") + " chest " + chest.getCompound("ForgeCaps").getCompound("test:chest").getInt("n")
                + " in it " + caps(read(chest.getList("Items", Tag.TAG_COMPOUND).getCompound(0)));
    }

    /** A stack a mod wrote into its own tag: no upgrade reaches it. */
    private static String nested() throws Exception {
        ItemStack stack = ItemStackNbt.of(TagParser.parseTag(STICK));
        String answer = "read " + caps(stack);
        last.value = 5;
        CompoundTag saved = ItemStackNbt.save(stack, new CompoundTag());
        return answer + " written " + saved.getCompound("ForgeCaps").getCompound("test:counter").getInt("value") + " again " + caps(ItemStackNbt.of(saved));
    }

    private static String reused() throws Exception {
        CompoundTag tag = TagParser.parseTag(STICK);
        ItemStack stack = ItemStackNbt.of(tag);
        caps(stack);
        last.value = 0;
        ItemStackNbt.save(stack, tag);
        String answer = "read " + caps(ItemStackNbt.of(tag));
        ItemStackNbt.save(new ItemStack(Items.APPLE), tag);
        return answer + " another item " + tag.contains("ForgeCaps") + " " + ItemStackNbt.of(tag).has(CompatComponents.FORGE_CAPS.get());
    }

    private static String fluid(FluidStack f) {
        return f.isEmpty() ? "none" : BuiltInRegistries.FLUID.getKey(f.getFluid()).getPath() + " " + f.getAmount();
    }

    private static IFluidHandlerItem tank(ItemStack stack) {
        return new FluidHandlerItemStack(LegacyComponents.fluidContent(stack), stack, 1000);
    }

    private static String fluid(ItemStack stack) {
        return fluid(tank(stack).getFluidInTank(0));
    }

    private static final String TANK = "{id:\"minecraft:stick\",Count:1b,tag:{own:1,Fluid:{FluidName:\"minecraft:water\",Amount:750,Tag:{mark:3}}}}";

    private static String inTag(ItemStack stack) {
        CompoundTag tag = ItemStackNbt.getTag(stack);
        return tag == null || !tag.contains("Fluid") ? "-" : tag.getCompound("Fluid").getString("FluidName") + " " + tag.getCompound("Fluid").getInt("Amount");
    }

    private static String fluid(int from) throws Exception {
        ItemStack stack = read(fixed(References.ITEM_STACK, TANK, from));
        FluidStack held = tank(stack).getFluidInTank(0);
        String answer = "read " + fluid(held) + " mark " + (held.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA));
        answer += " drained " + fluid(tank(stack).drain(250, FluidAction.EXECUTE)) + " left " + fluid(stack) + " tag " + inTag(stack);
        ItemStack again = read(stack.save(MigrateContext.provider()));
        answer += " again " + fluid(again);
        tank(again).drain(1000, FluidAction.EXECUTE);
        ItemStack emptied = read(again.save(MigrateContext.provider()));
        answer += " emptied " + fluid(emptied) + " tag " + inTag(emptied);
        tank(emptied).fill(new FluidStack(Fluids.LAVA, 300), FluidAction.EXECUTE);
        ItemStack filled = read(emptied.save(MigrateContext.provider()));
        answer += " filled " + fluid(filled) + " tag " + inTag(filled) + " component " + filled.has(LegacyComponents.FLUID_CONTENT);
        return answer + " own " + ItemStackNbt.getTag(filled).getInt("own");
    }

    /** The old fluid was not seen by an earlier build, and the mod put another one into the item, or emptied it again. */
    private static String earlierFluid() throws Exception {
        ItemStack stack = read(fixed(References.ITEM_STACK, TANK, 3465));
        stack.set(LegacyComponents.FLUID_CONTENT, SimpleFluidContent.copyOf(new FluidStack(Fluids.LAVA, 200)));
        IFluidHandlerItem tank = tank(stack);
        String answer = "tag " + inTag(stack) + " read " + fluid(tank.getFluidInTank(0)) + " component " + stack.has(LegacyComponents.FLUID_CONTENT);
        tank.drain(200, FluidAction.EXECUTE);
        answer += " emptied " + fluid(read(stack.save(MigrateContext.provider())));
        ItemStack empty = read(fixed(References.ITEM_STACK, TANK, 3465));
        empty.set(LegacyComponents.FLUID_CONTENT, SimpleFluidContent.EMPTY);
        return answer + " saved as empty " + fluid(empty) + " tag " + inTag(empty);
    }

    private static String simple() throws Exception {
        ItemStack stack = read(fixed(References.ITEM_STACK, TANK, 3465));
        var tank = new FluidHandlerItemStackSimple.SwapEmpty(LegacyComponents.fluidContent(stack), stack, new ItemStack(Items.BUCKET), 750);
        String answer = "read " + fluid(tank.getFluidInTank(0)) + " drained " + fluid(tank.drain(750, FluidAction.EXECUTE));
        return answer + " tag " + inTag(stack) + " container " + BuiltInRegistries.ITEM.getKey(tank.getContainer().getItem()).getPath();
    }

    private static String foreign() throws Exception {
        ItemStack stack = read(fixed(References.ITEM_STACK, TANK, 3465));
        DataComponentType<SimpleFluidContent> own = DataComponentType.<SimpleFluidContent>builder().persistent(SimpleFluidContent.CODEC).build();
        var tank = new FluidHandlerItemStack(() -> own, stack, 1000);
        String answer = "read " + fluid(tank.getFluidInTank(0));
        tank.fill(new FluidStack(Fluids.LAVA, 300), FluidAction.EXECUTE);
        return answer + " filled " + fluid(tank.getFluidInTank(0)) + " tag " + inTag(stack);
    }

    private static final UUID BONUS = UUID.fromString("0f1e2d3c-4b5a-4678-9abc-def012345678"), SLOWNESS = UUID.fromString("7107de5e-7ce8-4030-940e-514c1f160890");

    private static String ints(UUID id) {
        return "[I;" + (int) (id.getMostSignificantBits() >> 32) + "," + (int) id.getMostSignificantBits() + "," + (int) (id.getLeastSignificantBits() >> 32) + ","
                + (int) id.getLeastSignificantBits() + "]";
    }

    private static String modifier(UUID id, String name, String amount) {
        return "{UUID:" + ints(id) + ",Name:\"" + name + "\",Amount:" + amount + "d,Operation:0}";
    }

    /** The attribute of a player's data after the upgrade. */
    private static AttributeInstance health(int from, String modifier) throws Exception {
        CompoundTag now = fixed(References.PLAYER, "{Attributes:[{Name:\"minecraft:generic.max_health\",Base:20.0d,Modifiers:[" + modifier + "]}]}", from);
        return load(now.getList("attributes", Tag.TAG_COMPOUND).getCompound(0));
    }

    private static AttributeInstance load(CompoundTag saved) {
        AttributeInstance health = new AttributeInstance(Attributes.MAX_HEALTH, a -> {});
        health.load(saved);
        return health;
    }

    private static String value(AttributeInstance a) {
        return String.format(Locale.ROOT, "%.0f/%d", a.getValue(), a.getModifiers().size());
    }

    private static final AttributeModifier.Operation ADD = AttributeModifier.Operation.ADD_VALUE;

    private static String modifier(int from) throws Exception {
        AttributeInstance health = health(from, modifier(BONUS, "A bonus", "4.0"));
        AttributeModifier found = HolderCompat.getModifier(health, BONUS);
        String answer = "old " + value(health) + " found " + (found != null && found.amount() == 4) + " has " + health.hasModifier(HolderCompat.modifierId(BONUS));
        // the mod's way to change it
        HolderCompat.removeModifier(health, BONUS);
        answer += " removed " + value(health);
        health.addPermanentModifier(HolderCompat.newModifier(BONUS, "A bonus", 6, ADD));
        health = load(health.save());
        answer += " added " + value(health);
        HolderCompat.removeModifier(health, BONUS);
        return answer + " removed " + value(load(health.save()));
    }

    /** Effects that were active when the world was saved: the mod's took the UUID of the game's slowness. */
    private static String effects(int from) throws Exception {
        AttributeInstance mods = health(from, modifier(SLOWNESS, "effect.test.frost 1", "-4.0")), games = health(from, modifier(SLOWNESS, "effect.minecraft.slowness 0", "-4.0"));
        String answer = "mod " + value(mods);
        mods.removeModifier(HolderCompat.modifierId(SLOWNESS));
        answer += " ended " + value(mods) + " game " + value(games);
        games.removeModifier(ResourceLocation.withDefaultNamespace("effect.slowness"));
        return answer + " ended " + value(games);
    }

    private static String itemModifier(int from) throws Exception {
        ItemStack stack = read(fixed(References.ITEM_STACK, "{id:\"minecraft:stick\",Count:1b,tag:{AttributeModifiers:[{AttributeName:\"minecraft:generic.armor\",Name:\"x\",Amount:2.0d,"
                + "Operation:0,UUID:" + ints(BONUS) + "}]}}", from));
        CompoundTag tag = ItemStackNbt.getTag(stack).getList("AttributeModifiers", Tag.TAG_COMPOUND).getCompound(0);
        return "same " + tag.getUUID("UUID").equals(BONUS) + " " + tag.getDouble("Amount");
    }

    private static String doubled() throws Exception {
        CompoundTag saved = health(3465, modifier(BONUS, "A bonus", "4.0")).save();
        CompoundTag second = new AttributeModifier(HolderCompat.modifierId(BONUS), 6, ADD).save();
        saved.getList("modifiers", Tag.TAG_COMPOUND).add(second);
        return value(load(saved));
    }

    private static String unasked() throws Exception {
        AttributeInstance health = health(3465, modifier(BONUS, "A bonus", "4.0"));
        health.addPermanentModifier(HolderCompat.newModifier(BONUS, "A bonus", 6, ADD));
        String answer = value(health);
        health.addOrUpdateTransientModifier(HolderCompat.newModifier(BONUS, "A bonus", 7, ADD));
        return answer + " " + value(health);
    }

    private static final String COBBLE = "{Slot:0b,id:\"minecraft:cobblestone\",Count:5b,tag:{own:7}}";

    private static String number(ItemStack stack) {
        CompoundTag tag = stack.isEmpty() ? null : ItemStackNbt.getTag(stack);
        return stack.isEmpty() ? "none" : stack.getCount() + "/" + (tag == null ? 0 : tag.getInt("own"));
    }

    private static ItemStack parsed(String entry) throws Exception {
        return ItemStack.parseOptional(MigrateContext.provider(), TagParser.parseTag(entry));
    }

    /** The game's own readers, given what Forge wrote; an entry of today, one of 1.12.2 (Damage), an item nobody has and a stack of none. */
    private static String readers() throws Exception {
        var provider = MigrateContext.provider();
        CompoundTag saved = TagParser.parseTag("{Items:[" + COBBLE + "]}");
        var slots = net.minecraft.core.NonNullList.withSize(1, ItemStack.EMPTY);
        net.minecraft.world.ContainerHelper.loadAllItems(saved, slots, provider);
        var simple = new net.minecraft.world.SimpleContainer(2);
        simple.fromTag(saved.getList("Items", Tag.TAG_COMPOUND), provider);
        var again = new net.minecraft.world.SimpleContainer(2);
        again.fromTag(simple.createTag(provider), provider);
        return "stack " + number(parsed(COBBLE)) + " container " + number(slots.get(0)) + " simple " + number(simple.getItem(0)) + " again " + number(again.getItem(0))
                + " today's " + number(parsed("{id:\"minecraft:cobblestone\",count:3}")) + " older " + number(parsed("{id:\"minecraft:cobblestone\",Count:5b,Damage:0s}"))
                + " unknown " + number(parsed("{id:\"nobody:has_it\",Count:5b}")) + " empty " + number(parsed("{id:\"minecraft:cobblestone\",Count:0b}"));
    }

    private static String fluidReaders() throws Exception {
        var provider = MigrateContext.provider();
        String old = "{FluidName:\"minecraft:water\",Amount:750}";
        int[] amounts = new int[3];
        String[] tags = {old, "{Fluid:" + old + "}", "{Fluid:{id:\"minecraft:lava\",amount:300}}"};
        for (int i = 0; i < tags.length; i++) {
            amounts[i] = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(1000).readFromNBT(provider, TagParser.parseTag(tags[i])).getFluidAmount();
        }
        return "stack " + FluidStack.parseOptional(provider, TagParser.parseTag(old)).getAmount() + " tank " + amounts[0] + " nested " + amounts[1] + " today's " + amounts[2]
                + " none " + FluidStack.parseOptional(provider, TagParser.parseTag("{FluidName:\"minecraft:empty\",Amount:0}")).getAmount();
    }

    private interface Reader {
        ItemStack read(CompoundTag entry) throws Exception;
    }

    private static ItemStack full() {
        ItemStack stack = new ItemStack(Items.APPLE, 64);
        CompoundTag tag = new CompoundTag();
        tag.putInt("own", 7);
        ItemStackNbt.setTag(stack, tag);
        stack.set(net.minecraft.core.component.DataComponents.FIRE_RESISTANT, net.minecraft.util.Unit.INSTANCE); // no older version has a key for it
        return stack;
    }

    /** The old codec's form for a stack with a newer mod's component, whichever form the codec itself writes. */
    private static CompoundTag codecForm() {
        CompoundTag today = (CompoundTag) full().save(MigrateContext.provider()), out = new CompoundTag();
        out.putString("id", today.getString("id"));
        out.putInt("Count", 64);
        out.put("tag", ItemStackNbt.getTag(full()).copy());
        out.put("components", today.getCompound("components"));
        return out;
    }

    private static java.util.Map<String, CompoundTag> writers() {
        return writers(full());
    }

    private static java.util.Map<String, CompoundTag> writers(ItemStack full) {
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var provider = MigrateContext.provider();
        var out = new java.util.LinkedHashMap<String, CompoundTag>();
        out.put("1.7.10", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(full)
                .writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()).mcc$modern());
        out.put("1.12.2", org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(full)
                .writeToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()).mcc$modern());
        out.put("1.20.1 save", ItemStackNbt.save(full, new CompoundTag()));
        out.put("1.20.1 codec", (CompoundTag) org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyItemStackCodec.legacyCodec().encodeStart(NbtOps.INSTANCE, full).getOrThrow());
        if (!full.isComponentsPatchEmpty()) out.put("1.20.1 codec with components", codecForm());
        var slots = net.minecraft.core.NonNullList.withSize(1, full);
        out.put("1.20.1 container", org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.saveAllItems(new CompoundTag(), slots).getList("Items", Tag.TAG_COMPOUND).getCompound(0));
        out.put("today", (CompoundTag) full.save(provider));
        out.put("today's container", net.minecraft.world.ContainerHelper.saveAllItems(new CompoundTag(), slots, provider).getList("Items", Tag.TAG_COMPOUND).getCompound(0));
        out.put("today's handler", new net.neoforged.neoforge.items.ItemStackHandler(slots).serializeNBT(provider).getList("Items", Tag.TAG_COMPOUND).getCompound(0));
        return out;
    }

    private static CompoundTag items(CompoundTag entry) {
        ListTag list = new ListTag();
        list.add(entry);
        CompoundTag out = new CompoundTag();
        out.put("Items", list);
        return out;
    }

    private static java.util.Map<String, Reader> readersOfAll() {
        var provider = MigrateContext.provider();
        var out = new java.util.LinkedHashMap<String, Reader>();
        out.put("1.7.10", e -> {
            var read = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.loadItemStackFromNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(e));
            return read == null ? ItemStack.EMPTY : read.mcc$modern();
        });
        out.put("1.12.2", e -> org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(e))));
        out.put("1.20.1", ItemStackNbt::of);
        out.put("1.20.1 codec", e -> org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyItemStackCodec.legacyCodec().parse(NbtOps.INSTANCE, e).result().orElse(ItemStack.EMPTY));
        out.put("1.20.1 container", e -> {
            var slots = net.minecraft.core.NonNullList.withSize(1, ItemStack.EMPTY);
            org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.loadAllItems(items(e), slots);
            return slots.get(0);
        });
        out.put("parse", e -> ItemStack.parse(provider, e).orElse(ItemStack.EMPTY));
        out.put("container", e -> {
            var slots = net.minecraft.core.NonNullList.withSize(1, ItemStack.EMPTY);
            net.minecraft.world.ContainerHelper.loadAllItems(items(e), slots, provider);
            return slots.get(0);
        });
        out.put("simple container", e -> {
            var simple = new net.minecraft.world.SimpleContainer(1);
            simple.fromTag(items(e).getList("Items", Tag.TAG_COMPOUND), provider);
            return simple.getItem(0);
        });
        out.put("handler", e -> {
            var handler = new net.neoforged.neoforge.items.ItemStackHandler();
            handler.deserializeNBT(provider, items(e));
            return handler.getStackInSlot(0);
        });
        return out;
    }

    /** Whatever version's mod wrote a stack of 64 with a tag and a component of today, whoever reads it gets the same stack. */
    private static String roundTrips() {
        List<String> wrong = new java.util.ArrayList<>();
        int cells = 0;
        for (var w : writers().entrySet()) for (var r : readersOfAll().entrySet()) {
            cells++;
            String got;
            try {
                ItemStack read = r.getValue().read(w.getValue().copy());
                if (ItemStack.matches(full(), read)) continue;
                got = number(read) + " " + read.getComponentsPatch();
            } catch (Exception | LinkageError e) {
                got = e.toString();
            }
            wrong.add(w.getKey() + " read by " + r.getKey() + ": " + got);
        }
        return wrong.isEmpty() ? cells + " right" : "wrong " + wrong.size() + " of " + cells + "; " + String.join("; ", wrong);
    }

    /** What a mod changed in the old keys of an entry it wrote counts, and the component beside them stays. */
    private static String changed() {
        List<String> wrong = new java.util.ArrayList<>();
        for (String w : new String[] {"1.7.10", "1.20.1 save", "1.20.1 codec with components"}) for (var r : readersOfAll().entrySet()) {
            CompoundTag entry = writers().get(w).copy();
            if (entry.contains("Count", Tag.TAG_BYTE)) entry.putByte("Count", (byte) 5);
            else entry.putInt("Count", 5);
            entry.getCompound("tag").putInt("own", 8);
            String got;
            try {
                ItemStack read = r.getValue().read(entry);
                got = number(read) + " " + read.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT);
            } catch (Exception | LinkageError e) {
                got = e.toString();
            }
            if (!got.equals("5/8 true")) wrong.add(w + " read by " + r.getKey() + ": " + got);
        }
        return wrong.isEmpty() ? "right" : "wrong " + wrong.size() + "; " + String.join("; ", wrong);
    }

    /** The key 1.12.2's form keeps newer components under, as a leftover in the data of an item somebody else wrote: that makes none of them 1.12.2's. */
    private static String whose() {
        ItemStack stack = full();
        CompoundTag tag = ItemStackNbt.getTag(stack).copy();
        tag.put(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.COMPONENTS, new CompoundTag());
        ItemStackNbt.setTag(stack, tag);
        var provider = MigrateContext.provider();
        CompoundTag today = (CompoundTag) stack.save(provider), forge = ItemStackNbt.save(stack, new CompoundTag());
        CompoundTag old = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack.copy()).writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()).mcc$modern();
        CompoundTag number = old.copy(); // as the original wrote it: a number, no name
        for (String key : List.copyOf(number.getAllKeys())) if (key.startsWith("mcc:")) number.remove(key);
        return "today's " + whose(today, "1.20.1") + " " + number(ItemStack.parseOptional(provider, today)) + ", 1.20.1's " + whose(forge, "1.20.1") + " " + number(ItemStackNbt.of(forge))
                + ", 1.7.10's " + whose(old, "1.7.10") + " " + number(OldStackTags.foreign(old, "")) + ", the original's " + whose(number, "1.7.10") + " " + (number.contains("id", Tag.TAG_SHORT) ? "SHORT" : "?");
    }

    /** A mod of 1.7.10 takes the name out of an entry it saved: it stays out, and the component beside the entry stays in. */
    private static String unnamed() {
        ItemStack stack = full();
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Named"));
        CompoundTag entry = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack).writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()).mcc$modern();
        CompoundTag bare = entry.copy();
        bare.getCompound("tag").remove("display");
        StringBuilder found = new StringBuilder("in the tag " + entry.getCompound("tag").contains("display"));
        for (CompoundTag e : List.of(entry, bare)) {
            ItemStack read = OldStackTags.foreign(e, "");
            found.append(", read ").append(number(read)).append(' ').append(read.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)).append(' ')
                    .append(read.has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT));
        }
        return found.toString();
    }

    private static String whose(CompoundTag entry, String own) {
        return OldStackTags.foreign(entry, own) == null ? "own" : "taken for another's";
    }

    /** A whole number {@code Count} beside today's keys is no old count, except in an entry the layer wrote, where a mod may have put it. */
    private static String ownNumber() throws Exception {
        CompoundTag ours = ItemStackNbt.save(full(), new CompoundTag());
        ours.putInt("Count", 5);
        return number(parsed("{id:\"minecraft:cobblestone\",count:1,Count:300}")) + " and " + number(parsed("{id:\"minecraft:cobblestone\",count:2,Count:5}")) + ", in the layer's "
                + number(ItemStack.parseOptional(MigrateContext.provider(), ours));
    }

    /**
     * 64 of an item without any data, as every version writes them: read as 64, and as 5 once a mod has set the old {@code Count} to that, as a byte, a
     * short or a whole number (1.20.1 read any of them). Today's own form has no old count.
     */
    private static String plain() {
        List<String> wrong = new java.util.ArrayList<>();
        int read = 0;
        for (var w : writers(new ItemStack(Items.COBBLESTONE, 64)).entrySet()) for (String kind : new String[] {"as written", "byte", "short", "int"}) {
            CompoundTag entry = w.getValue().copy();
            if (!kind.equals("as written") && !entry.contains("Count")) continue;
            switch (kind) {
                case "byte" -> entry.putByte("Count", (byte) 5);
                case "short" -> entry.putShort("Count", (short) 5);
                case "int" -> entry.putInt("Count", 5);
                default -> { }
            }
            for (var r : readersOfAll().entrySet()) {
                String got;
                try {
                    got = number(r.getValue().read(entry.copy()));
                } catch (Exception | LinkageError e) {
                    got = e.toString();
                }
                read++;
                if (!got.equals(kind.equals("as written") ? "64/0" : "5/0")) wrong.add(w.getKey() + " " + kind + " read by " + r.getKey() + ": " + got);
            }
        }
        return wrong.isEmpty() ? read + " right" : "wrong " + wrong.size() + " of " + read + "; " + String.join("; ", wrong);
    }

    /** What 1.12.2 itself wrote, without a mark of the layer's: read as such once a mod of that version is hosted. Last, for the record stays. */
    private static String unmarked() throws Exception {
        String old = "{id:\"minecraft:cobblestone\",Count:5b,Damage:0s,tag:{own:7}}", without = number(parsed(old));
        var meta = new com.google.gson.JsonObject();
        for (String key : new String[] {"modernId", "name", "version"}) meta.addProperty(key, "example");
        var add = org.kylebeep.legacyconnector.core.LegacyMods.class.getDeclaredMethod("add", org.kylebeep.legacyconnector.core.LegacyModRecord.class);
        add.setAccessible(true);
        add.invoke(null, new org.kylebeep.legacyconnector.core.LegacyModRecord("1.12.2", "example", "example.Main", null, null, meta));
        ItemStack read = parsed(old);
        return without + " hosted " + number(read) + " again " + number(ItemStack.parseOptional(MigrateContext.provider(), (CompoundTag) read.save(MigrateContext.provider())))
                + " worn " + parsed("{id:\"minecraft:diamond_pickaxe\",Count:1b,Damage:12s}").getDamageValue()
                + " today's " + number(parsed("{id:\"minecraft:cobblestone\",count:3,Count:9b,Damage:5s}"));
    }

    /** {@code new MerchantOffers(tag)} of a mod with offers it saved itself; the second price was written as none of air. */
    private static String offers() throws Exception {
        var offers = org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat.merchantOffersFromTag(TagParser.parseTag("{Recipes:[{buy:{id:\"minecraft:emerald\",Count:3b},"
                + "buyB:{id:\"minecraft:air\",Count:0b},sell:" + COBBLE + ",uses:0,maxUses:16,rewardExp:1b,xp:1,priceMultiplier:0.05f,demand:0,specialPrice:0}]}"));
        if (offers.isEmpty()) return "-";
        var offer = offers.get(0);
        return number(offer.getCostA()) + " for " + number(offer.getResult()) + " second " + !offer.getCostB().isEmpty();
    }

    /** What the original servers of 1.16.5 and 1.20.1 answered to {@code data get block} for the chests of the scenarios original-items-forge1165 and -1201, word for word. */
    private static final String[][] CHESTS = {
            {"{x: 1, y: 100, z: 1, Items: [{Slot: 0b, ForgeCaps: {Parent: {Size: 23, Items: [{Slot: 0, id: \"minecraft:cobblestone\", Count: 5b}, "
                    + "{Slot: 4, id: \"minecraft:diamond\", Count: 2b}]}}, id: \"immersiveengineering:toolbox\", Count: 1b}, {Slot: 1b, id: \"immersiveenginee"
                    + "ring:jerrycan\", Count: 1b, tag: {Fluid: {FluidName: \"minecraft:water\", Amount: 750}}}], id: \"minecraft:chest\"}",
             "{x: 3, y: 100, z: 1, Items: [{Slot: 0b, id: \"minecraft:shulker_box\", Count: 1b, tag: {BlockEntityTag: {Items: [{Slot: 0b, ForgeCap"
                    + "s: {Parent: {Size: 23, Items: [{Slot: 0, id: \"minecraft:cobblestone\", Count: 5b}, {Slot: 4, id: \"minecraft:diamond\", Count: 2b}]}}"
                    + ", id: \"immersiveengineering:toolbox\", Count: 1b}]}}}], id: \"minecraft:chest\"}"},
            {"{x: 1, y: 100, Items: [{Slot: 0b, ForgeCaps: {Parent: {Size: 23, Items: [{Slot: 0, id: \"minecraft:cobblestone\", Count: 5b}, {Slot:"
                    + " 4, id: \"minecraft:diamond\", Count: 2b}]}}, id: \"immersiveengineering:toolbox\", Count: 1b}, {Slot: 1b, id: \"immersiveengineering:j"
                    + "errycan\", Count: 1b, tag: {Fluid: {FluidName: \"minecraft:water\", Amount: 750}}}], z: 1, id: \"minecraft:chest\"}",
             "{x: 3, y: 100, Items: [{Slot: 0b, id: \"minecraft:shulker_box\", Count: 1b, tag: {BlockEntityTag: {Items: [{Slot: 0b, ForgeCaps: {Pa"
                    + "rent: {Size: 23, Items: [{Slot: 0, id: \"minecraft:cobblestone\", Count: 5b}, {Slot: 4, id: \"minecraft:diamond\", Count: 2b}]}}, id: "
                    + "\"immersiveengineering:toolbox\", Count: 1b}]}}}], z: 1, id: \"minecraft:chest\"}"}};

    /** The two chests: a tool box and a can, and a shulker box with a tool box; read from Forge's handler, saved and read again. */
    private static String originalChests(int from) throws Exception {
        String[] saved = CHESTS[from == 2586 ? 0 : 1];
        ListTag first = fixed(References.BLOCK_ENTITY, saved[0], from).getList("Items", Tag.TAG_COMPOUND);
        ItemStack box = read(first.getCompound(0)), can = read(first.getCompound(1));
        ItemStack shulker = read(fixed(References.BLOCK_ENTITY, saved[1], from).getList("Items", Tag.TAG_COMPOUND).getCompound(0));
        ItemStack inside = shulker.get(net.minecraft.core.component.DataComponents.CONTAINER).getStackInSlot(0);
        return "box " + contents(box) + " can " + fluid(can) + " in the shulker box " + contents(inside)
                + " again " + contents(read(box.save(MigrateContext.provider()))) + " " + fluid(read(can.save(MigrateContext.provider())));
    }

    private static String contents(ItemStack box) {
        CompoundTag caps = box.get(CompatComponents.FORGE_CAPS.get());
        if (caps == null) return "-";
        var handler = new net.neoforged.neoforge.items.ItemStackHandler();
        handler.deserializeNBT(MigrateContext.provider(), caps.getCompound("Parent"));
        return handler.getSlots() + ":" + handler.getStackInSlot(0).getCount() + "," + handler.getStackInSlot(4).getCount();
    }

    /** What a machine or a bag of the original game holds in Forge's own handler, read, saved and read again; the last slot has a stack of none. */
    private static String handler() throws Exception {
        CompoundTag saved = TagParser.parseTag("{Size:3,Items:[{Slot:0,id:\"minecraft:cobblestone\",Count:5b,tag:{own:7}},"
                + "{Slot:1,id:\"minecraft:stick\",Count:2b,ForgeCaps:{\"test:counter\":{value:7}}},{Slot:2,id:\"minecraft:dirt\",Count:0b}]}");
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < 2; i++) {
            var handler = new net.neoforged.neoforge.items.ItemStackHandler();
            handler.deserializeNBT(MigrateContext.provider(), saved);
            CompoundTag tag = ItemStackNbt.getTag(handler.getStackInSlot(0)), caps = handler.getStackInSlot(1).get(CompatComponents.FORGE_CAPS.get());
            line.append(i == 0 ? "" : " again ").append(handler.getStackInSlot(0).getCount()).append(" own ").append(tag == null ? 0 : tag.getInt("own")).append(", ")
                    .append(handler.getStackInSlot(1).getCount()).append(" counter ").append(caps == null ? 0 : caps.getCompound("test:counter").getInt("value")).append(", ")
                    .append(handler.getStackInSlot(2).getCount());
            saved = handler.serializeNBT(MigrateContext.provider());
        }
        return line.toString();
    }

    /** A full and an empty cauldron as 1.16.5 wrote them into a mod's own data. */
    private static String blockState() throws Exception {
        StringBuilder line = new StringBuilder();
        for (int level : new int[] {3, 0}) {
            var state = net.minecraft.nbt.NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),
                    net.minecraft.nbt.TagParser.parseTag("{Name:\"minecraft:cauldron\",Properties:{level:\"" + level + "\"}}"));
            var water = net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL;
            line.append(line.isEmpty() ? "" : " ").append(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
            if (level > 0) line.append(' ').append(state.hasProperty(water) ? state.getValue(water) : "-");
        }
        return line.toString();
    }

    /** The game takes the modifier of a stack away by the id the stack has, whoever asked for it in between. */
    private static String worn() {
        AttributeInstance health = new AttributeInstance(Attributes.MAX_HEALTH, a -> {});
        ResourceLocation id = ResourceLocation.withDefaultNamespace(BONUS.toString());
        health.addTransientModifier(new AttributeModifier(id, 4, ADD));
        String answer = value(health) + " found " + (HolderCompat.getModifier(health, BONUS) != null);
        health.removeModifier(id);
        return answer + " taken off " + value(health);
    }
}
