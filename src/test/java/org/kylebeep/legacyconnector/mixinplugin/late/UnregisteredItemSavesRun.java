package org.kylebeep.legacyconnector.mixinplugin.late;

import com.mojang.authlib.GameProfile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.PlayerDataStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** {@link UnregisteredItemSavesMixinTest}'s process. Arguments: the file for the lines, whose the item is ({@code old} or {@code present}), a folder. */
public final class UnregisteredItemSavesRun {
    static final List<String> PLACES = List.of("chest", "handler", "a mod's handler with keys of its own", "bag", "entity", "player's file", "shulker box in a chest", "optional codec",
            "bundle in a chest", "crossbow in a chest", "saved alone", "beside its slot");
    /** Asked when needed: the test reads the names above without a booted game. */
    private static net.minecraft.core.HolderLookup.Provider game() {
        return MigrateContext.provider();
    }

    private static Item never;

    private UnregisteredItemSavesRun() {}

    private interface Place {
        String savedAndRead() throws Exception;
    }

    public static void main(String[] args) throws Exception {
        GameForTests.living(); // with the attributes and fluid types every entity asks for
        try (PrintStream out = new PrintStream(new FileOutputStream(args[0]), true)) {
            OpenItemRegistry open = OpenItemRegistry.open();
            never = new Item(new Item.Properties());
            open.restore();
            if (args[1].equals("old")) builtBy().put(never, "1.16.5"); // what the registry's hook notes while a hosted mod's code builds it
            List<Place> places = List.of(UnregisteredItemSavesRun::chest, () -> handler(new ItemStackHandler(both()), new ItemStackHandler(2)),
                    () -> handler(new OfAMod(both()), new OfAMod(NonNullList.withSize(2, ItemStack.EMPTY))), UnregisteredItemSavesRun::bag, UnregisteredItemSavesRun::entity,
                    () -> playersFile(Path.of(args[2])), UnregisteredItemSavesRun::box, UnregisteredItemSavesRun::optional, UnregisteredItemSavesRun::bundle,
                    UnregisteredItemSavesRun::crossbow, () -> name(ItemStack.parseOptional(game(), (CompoundTag) bad().save(game()))), UnregisteredItemSavesRun::besideItsSlot);
            for (int i = 0; i < places.size(); i++) {
                String found;
                try {
                    found = places.get(i).savedAndRead();
                } catch (IllegalStateException | net.minecraft.ReportedException | com.google.common.util.concurrent.UncheckedExecutionException e) { // the game notes it and goes on without the chest, the entity...
                    e.printStackTrace();
                    found = "not saved";
                }
                out.println(PLACES.get(i) + ": " + found);
            }
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(3);
        }
        System.exit(0);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, String> builtBy() throws ReflectiveOperationException {
        var field = LegacyCallers.class.getDeclaredField("BUILT_BY");
        field.setAccessible(true);
        return (Map<Object, String>) field.get(null);
    }

    private static ItemStack bad() {
        return new ItemStack(never, 2);
    }

    private static ItemStack good() {
        return new ItemStack(Items.APPLE, 5);
    }

    private static NonNullList<ItemStack> both() {
        return NonNullList.of(ItemStack.EMPTY, good(), bad());
    }

    private static String chest() {
        return inAChest(good(), bad()).stream().map(UnregisteredItemSavesRun::name).collect(Collectors.joining(", "));
    }

    /** What a chest with these two has after it was saved as a chunk saves it, and loaded. */
    private static List<ItemStack> inAChest(ItemStack first, ItemStack second) {
        var chest = new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
        chest.setItem(0, first);
        chest.setItem(1, second);
        CompoundTag saved = chest.saveWithFullMetadata(game());
        var read = new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
        read.loadWithComponents(saved, game());
        return List.of(read.getItem(0), read.getItem(1));
    }

    /** A mod's own class over NeoForge's, which writes its slots itself. */
    private static final class OfAMod extends ItemStackHandler {
        private OfAMod(NonNullList<ItemStack> stacks) {
            super(stacks);
        }

        @Override
        public CompoundTag serializeNBT(net.minecraft.core.HolderLookup.Provider provider) {
            CompoundTag tag = new CompoundTag();
            for (int i = 0; i < stacks.size(); i++) tag.put("own" + i, stacks.get(i).saveOptional(provider));
            return tag;
        }

        @Override
        public void deserializeNBT(net.minecraft.core.HolderLookup.Provider provider, CompoundTag tag) {
            for (int i = 0; i < stacks.size(); i++) stacks.set(i, ItemStack.parseOptional(provider, tag.getCompound("own" + i)));
        }
    }

    private static String handler(ItemStackHandler from, ItemStackHandler to) {
        to.deserializeNBT(game(), from.serializeNBT(game()));
        return name(to.getStackInSlot(0)) + ", " + name(to.getStackInSlot(1));
    }

    private static Player player() throws ReflectiveOperationException {
        return new Player(BlocksLevel.of(Map.of()), BlockPos.ZERO, 0.0F, new GameProfile(new UUID(3, 5), "Somebody")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
    }

    private static String bag() throws Exception {
        Player player = player();
        player.getInventory().setItem(0, good());
        player.getInventory().setItem(1, bad());
        return bag(player.getInventory().save(new net.minecraft.nbt.ListTag()));
    }

    private static String bag(net.minecraft.nbt.ListTag saved) throws Exception {
        Inventory read = player().getInventory();
        read.load(saved);
        return name(read.getItem(0)) + ", " + name(read.getItem(1));
    }

    private static String entity() throws Exception {
        var pig = new Pig(EntityType.PIG, BlocksLevel.of(Map.of()));
        pig.setItemSlot(EquipmentSlot.MAINHAND, good());
        pig.setItemSlot(EquipmentSlot.OFFHAND, bad());
        CompoundTag saved = pig.saveWithoutId(new CompoundTag());
        var read = new Pig(EntityType.PIG, BlocksLevel.of(Map.of()));
        read.load(saved);
        return name(read.getMainHandItem()) + ", " + name(read.getOffhandItem());
    }

    /** The game's own writer of the file, which has a stick from an earlier save in it. */
    private static String playersFile(Path dir) throws Exception {
        var storage = Allocated.of(PlayerDataStorage.class);
        Allocated.set(storage, PlayerDataStorage.class, "playerDir", dir.toFile());
        Player player = player();
        player.getInventory().setItem(0, new ItemStack(Items.STICK));
        storage.save(player);
        File file = dir.resolve(player.getStringUUID() + ".dat").toFile();
        if (!file.isFile()) throw new AssertionError("the first save wrote nothing: " + List.of(dir.toFile().list()));
        player.getInventory().setItem(0, good());
        player.getInventory().setItem(1, bad());
        storage.save(player);
        return bag(NbtIo.readCompressed(file.toPath(), NbtAccounter.unlimitedHeap()).getList("Inventory", Tag.TAG_COMPOUND));
    }

    private static String box() {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(good(), bad(), good())));
        var read = inAChest(box, good()).get(0).get(DataComponents.CONTAINER);
        return name(read.getStackInSlot(0)) + ", " + name(read.getStackInSlot(1)) + (read.getSlots() == 3 && read.getStackInSlot(2).is(Items.APPLE) ? "" : ", the third is gone");
    }

    private static String optional() {
        var ops = game().createSerializationContext(NbtOps.INSTANCE);
        return both().stream().map(s -> name(ItemStack.OPTIONAL_CODEC.parse(ops, ItemStack.OPTIONAL_CODEC.encodeStart(ops, s).getOrThrow()).getOrThrow())).collect(Collectors.joining(", "));
    }

    private static String bundle() {
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(bad(), good())));
        return inAChest(bundle, good()).get(0).get(DataComponents.BUNDLE_CONTENTS).itemCopyStream().map(UnregisteredItemSavesRun::name).collect(Collectors.joining(", "));
    }

    private static String crossbow() {
        ItemStack bow = new ItemStack(Items.CROSSBOW);
        bow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(List.of(bad(), good())));
        return inAChest(bow, good()).get(0).get(DataComponents.CHARGED_PROJECTILES).getItems().stream().map(UnregisteredItemSavesRun::name).collect(Collectors.joining(", "));
    }

    private static String besideItsSlot() {
        CompoundTag slot = new CompoundTag();
        slot.putByte("Slot", (byte) 3);
        return bad().save(game(), slot).toString();
    }

    private static String name(ItemStack stack) {
        return stack.isEmpty() ? "none" : stack.getCount() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
