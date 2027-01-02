package org.kylebeep.legacyconnector.core.drive;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.tags.ItemTags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Nameable;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.kylebeep.legacyconnector.core.CommandOwners;
import org.kylebeep.legacyconnector.core.degraded.GapEvents;
import org.kylebeep.legacyconnector.core.degraded.Gaps;
import org.kylebeep.legacyconnector.core.drive.DriveEngine.Script;
import org.kylebeep.legacyconnector.core.drive.DriveEngine.Step;
import org.kylebeep.legacyconnector.core.drive.DrivePlan.Kind;
import org.kylebeep.legacyconnector.core.drive.DrivePlan.Subject;

/** What the driver does with each kind of thing. Everything goes the way a player's doing goes in the game; no method of a mod is called by name. */
final class DriveScripts {
    private static final long SEED = 20270102L;
    private static final int MENU_SLOTS = 100;
    private static final int COMMANDS_PER_ROOT = 6;

    private final DriveStage stage;
    private final Set<String> mods;
    private final Map<String, List<Item>> ownItems = new HashMap<>();
    private final Map<Item, RecipeHolder<CraftingRecipe>> crafted = new HashMap<>();
    private final Map<String, List<ItemStack>> machineInputs = new HashMap<>();
    private final Map<Module, String> modules = new HashMap<>();
    private final Map<String, Integer> untried = new HashMap<>();
    /** Windows a shift click put something into, until they are judged. */
    private final Set<AbstractContainerMenu> took = new java.util.HashSet<>();
    /** The stacks the mods' creative tabs list beside the plain item (subject id to stack), and a subject's class per registered id. */
    private final Map<String, ItemStack> variants = new LinkedHashMap<>();
    private static final int VARIANTS_PER_ITEM = 8;
    /** Items no creative tab lists bare (a tool that is made of parts): what stands for them, the first listed stack. */
    private final Map<Item, ItemStack> neverBare = new HashMap<>();

    DriveScripts(DriveStage stage, Set<String> mods) {
        this.stage = stage;
        this.mods = mods;
        stage.scripts = this;
    }

    // ---- the subjects ----

    List<Subject> subjects(Gaps.Result marks) {
        for (Gaps.Hook h : marks.notTried()) untried.merge(h.owner(), 1, Integer::sum);
        index();
        List<Subject> out = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (!mods.contains(id.getNamespace())) continue;
            Block b = BuiltInRegistries.BLOCK.get(id);
            note(b.getClass(), id.getNamespace());
            int n = untried(b.getClass());
            BlockEntity be = blockEntityOf(b);
            if (be != null) n += untried(be.getClass());
            out.add(new Subject(id.getNamespace(), Kind.BLOCK, id.toString(), b.getClass().getName() + (be == null ? "" : " " + be.getClass().getName()), n));
        }
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (!mods.contains(id.getNamespace())) continue;
            Item item = BuiltInRegistries.ITEM.get(id);
            note(item.getClass(), id.getNamespace());
            if (item.getClass() == BlockItem.class) continue; // placing the block uses it
            out.add(new Subject(id.getNamespace(), Kind.ITEM, id.toString(), item.getClass().getName(), untried(item.getClass())));
        }
        variants(out);
        for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            if (!mods.contains(id.getNamespace())) continue;
            try {
                Entity made = BuiltInRegistries.ENTITY_TYPE.get(id).create(stage.level);
                if (made == null) continue;
                note(made.getClass(), id.getNamespace());
                out.add(new Subject(id.getNamespace(), Kind.ENTITY, id.toString(), made.getClass().getName(), untried(made.getClass())));
            } catch (RuntimeException | LinkageError e) {
                stage.failed(id.getNamespace(), id.toString(), "constructed", e);
            }
        }
        for (ResourceLocation id : BuiltInRegistries.MOB_EFFECT.keySet()) {
            if (!mods.contains(id.getNamespace())) continue;
            MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(id);
            out.add(new Subject(id.getNamespace(), Kind.EFFECT, id.toString(), effect.getClass().getName(), untried(effect.getClass())));
        }
        stage.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).keySet().stream().filter(id -> mods.contains(id.getNamespace()))
                .forEach(id -> out.add(new Subject(id.getNamespace(), Kind.ENCHANTMENT, id.toString(), id.toString(), 0)));
        // what the mods' world generation makes: trees, plants, ores, and the code of their own feature types
        stage.level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).keySet().stream().filter(id -> mods.contains(id.getNamespace()))
                .sorted().forEach(id -> {
                    var feature = stage.level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(id);
                    String type = feature.feature().getClass().getName();
                    out.add(new Subject(id.getNamespace(), Kind.FEATURE, id.toString(), type, untried(feature.feature().getClass())));
                });
        // once for each mod with things: death, another dimension and a day with them
        for (String mod : out.stream().filter(s -> s.kind() == Kind.ITEM || s.kind() == Kind.BLOCK).map(Subject::mod).distinct().toList()) {
            out.add(new Subject(mod, Kind.PLAYER, mod + ":player", mod, 0));
        }
        for (CommandNode<CommandSourceStack> root : dispatcher().getRoot().getChildren()) {
            String mod = CommandOwners.of(root.getName());
            if (mod == null) mod = modOfCommands(root, 0);
            if (mod != null && mods.contains(mod) && !DriveReport.harmfulWord(root.getName())) out.add(new Subject(mod, Kind.COMMAND, root.getName(), root.getName(), 0));
        }
        for (var advancement : stage.server.getAdvancements().getAllAdvancements()) {
            ResourceLocation id = advancement.id();
            if (!mods.contains(id.getNamespace()) || id.getPath().startsWith("recipes/")) continue;
            out.add(new Subject(id.getNamespace(), Kind.ADVANCEMENT, id.toString(), id.toString(), 0));
        }
        return out;
    }

    /**
     * What the creative tabs list that is not the plain item: subtypes kept as a damage value (Beta) and variants kept as data. Each is used like the
     * item, or placed like the block, after the plain ones of its class.
     */
    private void variants(List<Subject> out) {
        var shown = new CreativeModeTab.ItemDisplayParameters(stage.level.enabledFeatures(), false, stage.level.registryAccess());
        Map<String, String> classes = new HashMap<>();
        for (Subject s : out) classes.put(s.kind() + " " + s.id(), s.classKey());
        Map<Item, List<ItemStack>> found = new LinkedHashMap<>();
        java.util.Set<Item> bare = new java.util.HashSet<>();
        for (ResourceLocation tabId : BuiltInRegistries.CREATIVE_MODE_TAB.keySet().stream().sorted().toList()) {
            CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(tabId);
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
            try {
                tab.buildContents(shown);
                for (ItemStack stack : tab.getDisplayItems()) {
                    Item item = stack.getItem();
                    if (!mods.contains(BuiltInRegistries.ITEM.getKey(item).getNamespace())) continue;
                    if (ItemStack.isSameItemSameComponents(stack, new ItemStack(item))) {
                        bare.add(item);
                        continue;
                    }
                    List<ItemStack> of = found.computeIfAbsent(item, k -> new ArrayList<>());
                    if (of.size() < VARIANTS_PER_ITEM && of.stream().noneMatch(o -> ItemStack.isSameItemSameComponents(o, stack))) of.add(stack.copyWithCount(1));
                }
            } catch (RuntimeException | LinkageError e) {
                Drive.LOG.debug("creative tab {} lists nothing on this side", tabId, e); // a server builds no tabs: nothing a player meets
            }
        }
        found.forEach((item, stacks) -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            Kind kind = item instanceof BlockItem ? Kind.BLOCK : Kind.ITEM;
            ResourceLocation plain = item instanceof BlockItem block ? BuiltInRegistries.BLOCK.getKey(block.getBlock()) : id;
            String cls = classes.getOrDefault(kind + " " + plain, item.getClass().getName());
            // no player ever holds the bare item: mods read data of it that only their listed stacks have
            int untriedOfPlain = 0;
            if (!bare.contains(item)) neverBare.put(item, stacks.get(0));
            // a block of that kind stays a subject of its own: it is placed with what is listed
            if (kind == Kind.ITEM && !bare.contains(item)) {
                for (Subject s : out) {
                    if (s.kind() != kind || !s.id().equals(id.toString())) continue;
                    untriedOfPlain = s.untried();
                    out.remove(s);
                    break;
                }
            }
            for (int i = 0; i < stacks.size(); i++) {
                String subject = id + "#" + (i + 1);
                variants.put(subject, stacks.get(i));
                out.add(new Subject(id.getNamespace(), kind, subject, cls, i == 0 ? untriedOfPlain : 0));
            }
        });
    }

    /** The mods' items, what is crafted by which recipe and what the mods' own recipe types take. */
    private void index() {
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (mods.contains(id.getNamespace()) && !(item instanceof BlockItem)) ownItems.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(item);
        }
        // tools first: what does not stack
        for (List<Item> items : ownItems.values()) items.sort(java.util.Comparator.comparingInt(i -> new ItemStack(i).getMaxStackSize() == 1 ? 0 : 1));
        var recipes = new ArrayList<RecipeHolder<?>>(stage.server.getRecipeManager().getRecipes());
        recipes.sort(java.util.Comparator.comparing(h -> h.id().toString()));
        for (RecipeHolder<?> holder : recipes) {
            try {
                Recipe<?> recipe = holder.value();
                if (recipe instanceof CraftingRecipe crafting) {
                    Item result = crafting.getResultItem(stage.level.registryAccess()).getItem();
                    @SuppressWarnings("unchecked")
                    var typed = (RecipeHolder<CraftingRecipe>) holder;
                    if (mods.contains(BuiltInRegistries.ITEM.getKey(result).getNamespace())) crafted.putIfAbsent(result, typed);
                    continue;
                }
                ResourceLocation type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
                if (type == null || !mods.contains(type.getNamespace())) continue;
                List<ItemStack> inputs = machineInputs.computeIfAbsent(type.getNamespace(), k -> new ArrayList<>());
                for (Ingredient i : recipe.getIngredients()) {
                    ItemStack[] of = i.getItems();
                    if (inputs.size() < 24 && of.length > 0 && inputs.stream().noneMatch(s -> s.is(of[0].getItem()))) inputs.add(of[0].copyWithCount(16));
                }
            } catch (RuntimeException | LinkageError e) {
                stage.failed(holder.id().getNamespace(), holder.id().toString(), "recipe read", e);
            }
        }
    }

    private void note(Class<?> type, String mod) {
        Module module = type.getModule();
        if (module.isNamed() && !type.getName().startsWith("net.minecraft.") && !type.getName().startsWith("net.neoforged.")
                && !type.getName().startsWith("org.kylebeep.") && !type.getName().startsWith("legacyconnector.")) modules.putIfAbsent(module, mod);
    }

    private int untried(Class<?> type) {
        int n = 0;
        for (Class<?> c = type; c != null; c = c.getSuperclass()) n += untried.getOrDefault(c.getName().replace('.', '/'), 0);
        return n;
    }

    private BlockEntity blockEntityOf(Block b) {
        try {
            return b instanceof EntityBlock e ? e.newBlockEntity(BlockPos.ZERO, b.defaultBlockState()) : null;
        } catch (RuntimeException | LinkageError e) {
            return null; // placing it will say
        }
    }

    // ---- the scripts ----

    /** @param brief a further one of a class already driven: only what its own data can change */
    Script script(Subject s, int place, boolean brief) {
        Script script = new Script(s);
        script.add(new Step("prepare", false, false, 1, x -> stage.clear(place, true)));
        ItemStack variant = variants.get(s.id());
        ResourceLocation id = s.kind() == Kind.COMMAND ? null : ResourceLocation.parse(variant == null ? s.id() : s.id().substring(0, s.id().indexOf('#')));
        switch (s.kind()) {
            case BLOCK -> {
                Block block = variant == null ? BuiltInRegistries.BLOCK.get(id) : ((BlockItem) variant.getItem()).getBlock();
                if (brief) briefBlock(script, place, block, variant == null ? held(block.asItem()) : variant);
                else block(script, place, block, variant == null ? held(block.asItem()) : variant);
            }
            case ITEM -> {
                ItemStack proto = variant == null ? held(BuiltInRegistries.ITEM.get(id)) : variant;
                if (brief) briefItem(script, place, proto);
                else item(script, place, proto);
            }
            case ENTITY -> entity(script, place, BuiltInRegistries.ENTITY_TYPE.get(id));
            case EFFECT -> effect(script, place, id);
            case ENCHANTMENT -> enchantment(script, place, id);
            case COMMAND -> command(script, place, s.id());
            case ADVANCEMENT -> advancement(script, place, id);
            case FEATURE -> script.add(alone("generate", 1, () -> generate(id)));
            case PLAYER -> life(script, place, s.mod());
        }
        script.add(new Step("tidy", false, false, 1, x -> stage.clear(place, false)));
        return script;
    }

    /**
     * Lets a configured feature generate: on grass, in water and inside stone, on a patch of its own below the floors, which is emptied again at
     * once, so that no two features share it.
     */
    private void generate(ResourceLocation id) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        var feature = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(id);
        BlockPos at = stage.garden();
        RandomSource random = RandomSource.create(SEED);
        for (int ground = 0; ground < 3; ground++) {
            stage.emptyGarden();
            BlockState under = (ground == 0 ? Blocks.DIRT : Blocks.STONE).defaultBlockState();
            stage.fill(at.offset(-6, -4, -6), at.offset(6, -2, 6), under);
            stage.fill(at.offset(-6, -1, -6), at.offset(6, -1, 6), ground == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : under);
            if (ground == 1) stage.fill(at.offset(-6, 0, -6), at.offset(6, 3, 6), Blocks.WATER.defaultBlockState());
            if (ground == 2) stage.fill(at.offset(-6, 0, -6), at.offset(6, 5, 6), under);
            try {
                feature.place(level, level.getChunkSource().getGenerator(), random, at);
            } finally {
                stage.emptyGarden();
            }
        }
    }

    /** What happens to a player with a mod's things on: death and respawn, the Nether and back, a day and a night, rain. */
    private void life(Script script, int place, String mod) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockPos m = stage.middle(place);
        script.add(new Step("wear and carry", true, true, 25, x -> {
            ready(x, place, "wear and carry");
            dress(mod);
        }));
        script.add(new Step("die", true, true, 5, x -> stage.die()));
        script.add(new Step("respawn", true, true, 10, x -> stage.respawn()));
        // a grave, or whatever else the death left standing
        script.add(new Step("what the death left", true, true, 2, x -> {
            stage.place(m.west(3), Vec3.atCenterOf(m));
            for (BlockPos at : BlockPos.betweenClosed(stage.corner(place), stage.corner(place).offset(DriveStage.SIZE - 1, 3, DriveStage.SIZE - 1))) {
                if (level.getBlockState(at).isAir()) continue;
                BlockPos found = at.immutable();
                stage.place(found.west(2), Vec3.atCenterOf(found));
                stage.useOn(found, Direction.WEST);
                menu(x, "what the death left");
                stage.player.gameMode.destroyBlock(found);
                break;
            }
        }));
        script.add(new Step("pick up what was dropped", true, true, 5, x -> pickUp(place)));
        net.minecraft.server.level.ServerLevel nether = stage.server.getLevel(Level.NETHER);
        if (nether != null) {
            script.add(new Step("to the Nether", true, true, 30, x -> {
                ready(x, place, "to the Nether");
                dress(mod);
                stage.travel(nether, new Vec3(0.5, 130, 0.5));
            }));
            script.add(new Step("back from the Nether", true, true, 5, x -> stage.travel(level, Vec3.atBottomCenterOf(m.west(2)))));
        }
        script.add(new Step("put away", true, false, 1, x -> stage.player.getInventory().clearContent()));
        for (int time : new int[] {23000, 1000, 6000, 12500, 13000, 18000, 23900}) {
            script.add(alone("the time " + time, 5, () -> time(time)));
        }
        script.add(alone("rain and thunder", 20, () -> level.setWeatherParameters(0, 200, true, true)));
        script.add(alone("clear weather", 2, () -> {
            level.setWeatherParameters(6000, 0, false, false);
            time(1000);
        }));
    }

    /** One of each kind of armor and shield of the mod on the player, and its first items in the hands and pockets. */
    private void dress(String mod) {
        int slot = 0;
        for (Item item : own(mod, 200)) {
            ItemStack stack = held(item);
            Equipable wearable = Equipable.get(stack);
            EquipmentSlot at = wearable == null ? null : wearable.getEquipmentSlot();
            if (at != null && at != EquipmentSlot.MAINHAND && stage.player.getItemBySlot(at).isEmpty()) stage.player.setItemSlot(at, stack);
            else if (slot < 18) stage.player.getInventory().setItem(slot++, stack);
        }
    }

    /** Sets the time of day, without going back in days. */
    private void time(int time) {
        long now = stage.level.getDayTime();
        long next = now - now % 24000 + time;
        stage.level.setDayTime(next > now ? next : next + 24000);
        stage.level.updateSkyBrightness();
    }

    /** Readies the player west of the place's middle, looking at it. */
    private void ready(Script script, int place, String step) {
        BlockPos m = stage.middle(place);
        stage.ready(script.subject.id() + " " + step, m.west(2), Vec3.atCenterOf(m.below()));
    }

    /** A step with the player made ready; a window it opens is gone through afterwards. */
    private Step player(int place, String name, int wait, Runnable action) {
        return new Step(name, true, false, wait, script -> {
            ready(script, place, name);
            action.run();
            menu(script, name);
        });
    }

    private static Step alone(String name, int wait, Runnable action) {
        return new Step(name, false, false, wait, script -> action.run());
    }

    /** What a player would hold of {@code item}. */
    private ItemStack held(Item item) {
        ItemStack listed = neverBare.get(item);
        return listed != null ? listed.copy() : new ItemStack(item);
    }

    private List<Item> own(String mod, int most) {
        List<Item> all = ownItems.getOrDefault(mod, List.of());
        return all.subList(0, Math.min(most, all.size()));
    }

    private void block(Script script, int place, Block b, ItemStack placing) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockPos m = stage.middle(place);
        // the default one until the placing tells better: a placing that throws must not leave the later steps with nothing to set
        BlockState[] placed = {b.defaultBlockState()};
        // the other parts of a block of two or more (a door, a bed, a tall plant): a mod reads them and finds air when only one is set back
        Map<BlockPos, BlockState> parts = new LinkedHashMap<>();
        Runnable set = () -> {
            parts.forEach((at, state) -> level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            level.setBlock(m, placed[0], Block.UPDATE_ALL);
        };
        Runnable restore = () -> {
            if (!level.getBlockState(m).is(b) || parts.keySet().stream().anyMatch(at -> !level.getBlockState(at).is(b))) {
                stage.clear(place, true);
                set.run();
            }
        };
        script.add(new Step("place", true, false, 3, x -> {
            ready(x, place, "place");
            if (!placing.isEmpty()) {
                stage.hold(placing.copy());
                stage.useOn(m.below(), Direction.UP);
            }
            if (!level.getBlockState(m).is(b)) set(m, b, placing);
            if (!level.getBlockState(m).is(b)) {
                x.stop(); // it does not stay on a stone floor
                return;
            }
            placed[0] = level.getBlockState(m);
            for (BlockPos at : BlockPos.betweenClosed(m.offset(-2, 0, -2), m.offset(2, 3, 2))) {
                if (!at.equals(m) && level.getBlockState(at).is(b)) parts.put(at.immutable(), level.getBlockState(at));
            }
        }));
        script.add(player(place, "use with empty hand", 1, () -> use(place, ItemStack.EMPTY, false, restore)));
        script.add(player(place, "sneak use", 1, () -> use(place, ItemStack.EMPTY, true, restore)));
        List<Item> with = new ArrayList<>(List.of(Items.WATER_BUCKET, Items.BUCKET, Items.BONE_MEAL, Items.FLINT_AND_STEEL, Items.SHEARS, Items.STICK,
                Items.GLASS_BOTTLE, Items.IRON_INGOT, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_HOE));
        with.addAll(own(script.subject.mod(), 6));
        for (Item item : with) {
            script.add(player(place, "use with " + BuiltInRegistries.ITEM.getKey(item).getPath(), 1, () -> use(place, held(item), false, restore)));
        }
        script.add(alone("fall on it", 20, () -> {
            restore.run();
            EntityType.PIG.spawn(level, m.above(3), MobSpawnType.COMMAND);
        }));
        script.add(player(place, "walk on it", 2, () -> {
            stage.place(m.above(2), Vec3.atCenterOf(m));
            stage.player.setOnGround(false);
            for (Vec3 step : new Vec3[] {new Vec3(0, -2, 0), new Vec3(0.4, -0.1, 0), new Vec3(-0.4, -0.1, 0)}) {
                stage.player.move(MoverType.SELF, step);
                stage.player.doCheckFallDamage(step.x, step.y, step.z, stage.player.onGround());
            }
        }));
        script.add(alone("neighbour change", 3, () -> {
            stage.clear(place, true);
            set.run();
            level.setBlock(m.east(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(m.east(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }));
        script.add(alone("redstone", 6, () -> {
            restore.run();
            level.setBlock(m.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        }));
        script.add(alone("redstone off", 4, () -> level.setBlock(m.north(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)));
        script.add(alone("random tick", 2, () -> {
            restore.run();
            RandomSource random = RandomSource.create(SEED);
            for (int i = 0; i < 4 && level.getBlockState(m).is(b) && level.getBlockState(m).isRandomlyTicking(); i++) {
                level.getBlockState(m).randomTick(level, m, random);
            }
            // a crop, a sapling or a fire may tick only at some ages: the first few states that do
            b.getStateDefinition().getPossibleStates().stream().filter(s -> parts.isEmpty() && s.isRandomlyTicking()).limit(4).forEach(state -> {
                stage.clear(place, true);
                level.setBlock(m, state, Block.UPDATE_ALL);
                if (level.getBlockState(m).is(b)) level.getBlockState(m).randomTick(level, m, random);
            });
        }));
        script.add(alone("scheduled tick", 2, () -> {
            restore.run();
            level.getBlockState(m).tick(level, m, RandomSource.create(SEED));
        }));
        script.add(alone("comparator", 6, () -> {
            restore.run();
            comparator(m, b);
        }));
        if (b instanceof EntityBlock) blockEntity(script, place, restore);
        if (bed(b)) sleep(script, place, restore);
        // something built against it and planted on it: may it be replaced, does it hold a plant
        script.add(player(place, "build against it", 1, () -> use(place, new ItemStack(Items.COBBLESTONE), false, restore)));
        script.add(player(place, "plant on it", 1, () -> {
            restore.run();
            stage.hold(new ItemStack(Items.OAK_SAPLING));
            stage.useOn(m, Direction.UP);
        }));
        // a structure that holds it, placed turned and mirrored: what /place, jigsaws and structure mods do
        script.add(alone("structure turned and mirrored", 4, () -> {
            stage.clear(place, true);
            set.run();
            StructureTemplate template = new StructureTemplate();
            BlockPos from = m, to = m;
            for (BlockPos at : parts.keySet()) {
                from = BlockPos.min(from, at);
                to = BlockPos.max(to, at);
            }
            template.fillFromWorld(level, from, to.subtract(from).offset(1, 1, 1), false, Blocks.STRUCTURE_VOID);
            turned(template, m.east(3), Rotation.CLOCKWISE_90, Mirror.LEFT_RIGHT);
            turned(template, m.south(3), Rotation.COUNTERCLOCKWISE_90, Mirror.FRONT_BACK);
            // a second time over the first: a block entity that is replaced is emptied first
            turned(template, m.east(3), Rotation.CLOCKWISE_90, Mirror.LEFT_RIGHT);
        }));
        // dust connects to it (canConnectRedstone) and reads its signal
        script.add(alone("redstone dust beside it", 4, () -> {
            stage.clear(place, true);
            set.run();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos at = m.relative(d);
                level.setBlock(at, Block.updateFromNeighbourShapes(Blocks.REDSTONE_WIRE.defaultBlockState(), level, at), Block.UPDATE_ALL);
            }
            level.updateNeighborsAt(m, b);
        }));
        // the middle click of a player, and what its aim finds (the outline and the interaction shape)
        script.add(player(place, "pick block", 1, () -> {
            restore.run();
            BlockState state = level.getBlockState(m);
            state.getCloneItemStack(new BlockHitResult(Vec3.atCenterOf(m), Direction.WEST, m, false), level, m, stage.player);
        }));
        script.add(player(place, "look at it", 1, () -> {
            restore.run();
            level.getBlockState(m).getRenderShape(); // asked on both sides
            for (Vec3 from : new Vec3[] {stage.player.getEyePosition(), Vec3.atCenterOf(m.above(2)), Vec3.atCenterOf(m.north(2))}) {
                // the ray goes on past the middle: a thin or low shape is still met
                Vec3 to = from.add(Vec3.atCenterOf(m).add(0, -0.4, 0).subtract(from).scale(1.5));
                level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, stage.player));
            }
            // what a mob's path asks of it
            for (PathComputationType way : PathComputationType.values()) level.getBlockState(m).isPathfindable(way);
        }));
        script.add(alone("piston", 6, () -> {
            stage.clear(place, true);
            set.run();
            level.setBlock(m.west(), Blocks.PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
            level.setBlock(m.west(2), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        }));
        script.add(alone("explosion", 3, () -> {
            stage.clear(place, true);
            set.run();
            level.explode(null, m.getX() + 2.5, m.getY() + 0.5, m.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.BLOCK);
        }));
        breaking(script, place, b, restore);
        script.add(player(place, "pick up the drops", 1, () -> pickUp(place)));
    }

    private boolean bed(Block b) {
        try {
            return b instanceof BedBlock || b.defaultBlockState().isBed(stage.level, BlockPos.ZERO, stage.player);
        } catch (RuntimeException | LinkageError e) {
            return false; // it wants to be in the world to answer
        }
    }

    private void sleep(Script script, int place, Runnable restore) {
        script.add(new Step("sleep in it", true, true, 110, x -> {
            ready(x, place, "sleep");
            restore.run();
            time(13000);
            use(place, ItemStack.EMPTY, false, restore);
            // a monster near by or the like: lie down all the same, as a mod's own way of sleeping would
            if (!stage.player.isSleeping()) stage.player.startSleeping(stage.middle(place));
        }));
        script.add(new Step("wake up", true, false, 5, x -> {
            if (stage.player.isSleeping()) stage.player.stopSleepInBed(true, true);
            time(1000);
        }));
    }

    /** A comparator south of the block, told that the block's signal may have changed. */
    private void comparator(BlockPos m, Block b) {
        stage.level.setBlock(m.south(), Blocks.COMPARATOR.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        stage.level.updateNeighbourForOutputSignal(m, b);
    }

    private void turned(StructureTemplate template, BlockPos at, Rotation rotation, Mirror mirror) {
        template.placeInWorld(stage.level, at, at, new StructurePlaceSettings().setRotation(rotation).setMirror(mirror),
                RandomSource.create(SEED), Block.UPDATE_ALL);
    }

    private void use(int place, ItemStack held, boolean sneak, Runnable restore) {
        restore.run();
        stage.hold(held);
        stage.player.setShiftKeyDown(sneak);
        stage.useOn(stage.middle(place), Direction.WEST);
        stage.player.setShiftKeyDown(false);
    }

    private void breaking(Script script, int place, Block b, Runnable restore) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockPos m = stage.middle(place);
        script.add(new Step("start breaking", true, true, 0, x -> {
            ready(x, place, "break");
            restore.run();
            BlockState state = level.getBlockState(m);
            if (!state.is(b)) return;
            holdToolFor(state, m);
            Runnable dropped = drops(script, place, m, b);
            float progress = state.getDestroyProgress(stage.player, level, m);
            int ticks = progress >= 1 || progress <= 0 ? 0 : Math.min(30, (int) Math.ceil(0.7F / progress));
            stage.player.gameMode.handleBlockBreakAction(m, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.WEST,
                    level.getMaxBuildHeight(), 1);
            x.then(List.of(new Step("breaking", true, true, ticks, y -> {}), new Step("stop breaking", true, false, 2, y -> {
                if (level.getBlockState(m).is(b)) {
                    stage.player.gameMode.handleBlockBreakAction(m, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, Direction.WEST,
                            level.getMaxBuildHeight(), 2);
                    if (level.getBlockState(m).is(b)) stage.player.gameMode.destroyBlock(m);
                }
                dropped.run();
            })));
        }));
    }

    private void pickUp(int place) {
        for (ItemEntity e : stage.entities(place, ItemEntity.class)) {
            e.setNoPickUpDelay();
            e.playerTouch(stage.player);
        }
    }

    private void blockEntity(Script script, int place, Runnable restore) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockPos m = stage.middle(place);
        // a machine with something in it and power, and what it was then
        Object[] fed = {null};
        script.add(alone("put in", 200, () -> {
            stage.clear(place, true);
            restore.run();
            fed[0] = fill(script.subject.mod(), m) ? machine(m) : null;
        }));
        script.add(alone("save and load", 20, () -> {
            BlockEntity be = level.getBlockEntity(m);
            if (be == null) return;
            if (fed[0] != null) {
                stage.observed("machine", script.subject.mod(), script.subject.id(),
                        fed[0].equals(machine(m)) ? "it took items and energy and nothing of it changed in 10 s" : null);
            }
            CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
            // what a client is sent, and the name a window or a look-at overlay shows
            be.getUpdateTag(level.registryAccess());
            be.getUpdatePacket();
            if (be instanceof Nameable named) named.getDisplayName();
            // full now: what a comparator reads
            BlockState placed = level.getBlockState(m);
            if (placed.isAir()) throw new IllegalStateException("a block entity is left where no block is");
            comparator(m, placed.getBlock());
            // placing the comparator updates the block: one that wants a support (a crank, a wire connector) drops, and there is nothing to load
            if (!level.getBlockState(m).is(placed.getBlock()) || !level.getBlockState(m).hasBlockEntity()) return;
            level.removeBlockEntity(m);
            BlockEntity again = BlockEntity.loadStatic(m, level.getBlockState(m), tag, level.registryAccess());
            if (again == null) throw new IllegalStateException("the block entity did not load again from what it saved");
            level.setBlockEntity(again);
        }));
        script.add(player(place, "use it filled", 2, () -> use(place, ItemStack.EMPTY, false, restore)));
        script.add(alone("take out", 2, () -> {
            for (Direction side : sides()) {
                IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, m, side);
                if (items != null) for (int i = 0; i < Math.min(items.getSlots(), 54); i++) items.extractItem(i, 64, false);
                IFluidHandler fluids = level.getCapability(Capabilities.FluidHandler.BLOCK, m, side);
                if (fluids != null) fluids.drain(1_000_000, IFluidHandler.FluidAction.EXECUTE);
                var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, m, side);
                if (energy != null) energy.extractEnergy(1_000_000, false);
            }
            GapEvents.look(stage.server);
        }));
    }

    private static Direction[] sides() {
        Direction[] out = new Direction[7];
        System.arraycopy(Direction.values(), 0, out, 1, 6);
        return out;
    }

    /** Items, fluids and energy into a block entity, from every side; whether it took both items and energy. */
    private boolean fill(String mod, BlockPos m) {
        boolean tookItems = false, tookEnergy = false;
        net.minecraft.server.level.ServerLevel level = stage.level;
        List<ItemStack> stacks = new ArrayList<>(machineInputs.getOrDefault(mod, List.of()));
        for (Item item : List.of(Items.COAL, Items.IRON_INGOT, Items.COBBLESTONE, Items.WHEAT, Items.REDSTONE, Items.SAND, Items.OAK_LOG)) {
            stacks.add(new ItemStack(item, 16));
        }
        for (Item item : own(mod, 4)) stacks.add(held(item));
        List<Fluid> fluids = new ArrayList<>(List.of(Fluids.WATER, Fluids.LAVA));
        BuiltInRegistries.FLUID.keySet().stream().filter(k -> k.getNamespace().equals(mod)).sorted().limit(4)
                .forEach(k -> fluids.add(BuiltInRegistries.FLUID.get(k)));
        Direction[] sides = sides();
        for (int s = 0; s < sides.length; s++) {
            IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, m, sides[s]);
            if (items != null) {
                for (int slot = 0; slot < Math.min(items.getSlots(), 54); slot++) {
                    items.getSlotLimit(slot);
                    items.getStackInSlot(slot);
                    for (int i = 0; i < stacks.size(); i++) {
                        ItemStack stack = stacks.get((slot + s + i) % stacks.size()).copy();
                        if (items.insertItem(slot, stack, false).getCount() < stack.getCount()) {
                            tookItems = true;
                            break;
                        }
                    }
                }
            }
            IFluidHandler tank = level.getCapability(Capabilities.FluidHandler.BLOCK, m, sides[s]);
            if (tank != null) for (Fluid fluid : fluids) tank.fill(new FluidStack(fluid, 4000), IFluidHandler.FluidAction.EXECUTE);
            var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, m, sides[s]);
            if (energy != null) tookEnergy |= energy.receiveEnergy(1_000_000, false) > 0;
        }
        if (level.getBlockEntity(m) instanceof Container box) {
            for (int slot = 0; slot < Math.min(box.getContainerSize(), 54); slot++) {
                ItemStack stack = stacks.get(slot % stacks.size()).copy();
                if (box.getItem(slot).isEmpty() && box.canPlaceItem(slot, stack)) box.setItem(slot, stack);
            }
            level.getBlockEntity(m).setChanged();
        }
        return tookItems && tookEnergy;
    }

    /** What a machine holds and shows: its saved data, its state and the energy of every side; null without a block entity. */
    private String machine(BlockPos m) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockEntity be = level.getBlockEntity(m);
        if (be == null) return null;
        StringBuilder out = new StringBuilder(be.saveWithFullMetadata(level.registryAccess()).toString()).append(level.getBlockState(m));
        for (Direction side : sides()) {
            var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, m, side);
            if (energy != null) out.append(' ').append(energy.getEnergyStored());
        }
        return out.toString();
    }

    /** A window the step opened: every slot shift clicked and clicked, a drag, the buttons, then, some ticks later, closed. */
    private void menu(Script script, String from) {
        AbstractContainerMenu menu = stage.player.containerMenu;
        if (menu == stage.player.inventoryMenu) return;
        if (!script.windows.add(menu.getClass().getName())) { // gone through already: the same window again
            stage.player.closeContainer();
            return;
        }
        script.keepPlayer();
        script.then(List.of(new Step("window of " + from, true, true, 10, x -> clicks(x.subject.mod())),
                new Step("close the window of " + from, true, false, 1, x -> stage.player.closeContainer())));
    }

    private void clicks(String mod) {
        DrivePlayer player = stage.player;
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == player.inventoryMenu) return; // it closed by itself
        int n = 9;
        for (Item item : own(mod, 6)) player.getInventory().setItem(n++, held(item));
        for (ItemStack s : machineInputs.getOrDefault(mod, List.of())) if (n < 30) player.getInventory().setItem(n++, s.copy());
        // not into the hand, and the hand's slot is not clicked: a window opened from the held item stays with it, as a mod's own slot lock has it
        int held = player.getInventory().selected, hand = 0;
        for (ItemStack s : List.of(new ItemStack(Items.COAL, 64), new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.WATER_BUCKET))) {
            if (hand == held) hand++;
            player.getInventory().setItem(hand++, s);
        }
        int slots = Math.min(menu.slots.size(), MENU_SLOTS);
        boolean empty = ownSlots(menu, slots).stream().noneMatch(i -> menu.slots.get(i).hasItem());
        java.util.function.IntPredicate ofHand = i -> menu.slots.get(i).container == player.getInventory() && menu.slots.get(i).getContainerSlot() == held;
        for (int i = 0; i < slots && player.containerMenu == menu; i++) if (!ofHand.test(i)) menu.clicked(i, 0, ClickType.QUICK_MOVE, player);
        // a slot that was filled by a shift click says so now, before the clicks below take it out again
        if (empty && ownSlots(menu, slots).stream().anyMatch(i -> menu.slots.get(i).hasItem())) took.add(menu);
        for (int i = 0; i < slots && player.containerMenu == menu; i++) {
            if (ofHand.test(i)) continue;
            menu.clicked(i, 0, ClickType.PICKUP, player);
            menu.clicked(i, 1, ClickType.PICKUP, player);
            menu.clicked(i, 0, ClickType.PICKUP, player);
        }
        if (player.containerMenu == menu) {
            menu.setCarried(new ItemStack(Items.COBBLESTONE, 16));
            menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, 0), ClickType.QUICK_CRAFT, player);
            for (int i = 0; i < Math.min(slots, 4); i++) menu.clicked(i, AbstractContainerMenu.getQuickcraftMask(1, 0), ClickType.QUICK_CRAFT, player);
            menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, 0), ClickType.QUICK_CRAFT, player);
            menu.setCarried(ItemStack.EMPTY);
        }
        if (player.containerMenu == menu && empty) takes(menu, slots, mod);
        for (int button = 0; button < 8 && player.containerMenu == menu; button++) {
            try {
                menu.clickMenuButton(player, button);
            } catch (IndexOutOfBoundsException e) {
                if (button == 0) throw e;
                break; // the numbers are made up: a menu with three buttons has no seventh
            }
        }
    }

    /** The first slots of a window that are the window's own, not the player's. */
    private List<Integer> ownSlots(AbstractContainerMenu menu, int slots) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < slots; i++) if (menu.slots.get(i).container != stage.player.getInventory()) out.add(i);
        return out;
    }

    /** A window of two or more slots of its own, all empty before: whether any of them takes any of what a player would put in. */
    private void takes(AbstractContainerMenu menu, int slots, String mod) {
        List<Integer> own = ownSlots(menu, slots);
        boolean taken = took.remove(menu);
        if (own.size() < 2) return;
        List<ItemStack> offered = new ArrayList<>(machineInputs.getOrDefault(mod, List.of()));
        for (Item item : own(mod, 6)) offered.add(held(item));
        for (Item item : List.of(Items.COAL, Items.IRON_INGOT, Items.COBBLESTONE, Items.WATER_BUCKET)) offered.add(new ItemStack(item));
        for (int i : own) {
            if (taken || stage.player.containerMenu != menu) break;
            for (ItemStack stack : offered) {
                if (menu.slots.get(i).hasItem() || menu.slots.get(i).mayPlace(stack)) {
                    taken = true;
                    break;
                }
                // a slot that takes by the window's own click code (a filter, a ghost slot)
                menu.setCarried(stack.copy());
                menu.clicked(i, 0, ClickType.PICKUP, stage.player);
                taken = menu.slots.get(i).hasItem();
                menu.setCarried(ItemStack.EMPTY);
                if (taken) break;
            }
        }
        stage.observed("window", mod, menu.getClass().getName(), taken ? null : "none of its " + own.size() + " slots takes anything offered");
    }

    /** What eating or drinking can change of the player. */
    private String eaten() {
        DrivePlayer p = stage.player;
        StringBuilder out = new StringBuilder().append(p.getFoodData().getFoodLevel()).append(' ').append(p.getFoodData().getSaturationLevel())
                .append(' ').append(p.getHealth()).append(' ').append(p.getAbsorptionAmount()).append(' ').append(p.getAirSupply()).append(' ')
                .append(p.getRemainingFireTicks() > 0).append(' ').append(p.blockPosition());
        p.getActiveEffects().forEach(e -> out.append(' ').append(e.getDescriptionId()).append(e.getAmplifier()));
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!stack.isEmpty()) out.append(' ').append(stack.getCount()).append(stack.getItem()).append(stack.getComponentsPatch());
        }
        return out.toString();
    }

    /** Uses the item on the floor; a spawn egg must leave something there that was not. */
    private void egg(Script script, int place, ItemStack proto) {
        stage.hold(proto.copy());
        boolean egg = proto.getItem() instanceof SpawnEggItem || BuiltInRegistries.ITEM.getKey(proto.getItem()).getPath().contains("spawn_egg");
        int before = egg ? stage.entities(place, Entity.class).size() : 0;
        stage.useOn(stage.middle(place).below(), Direction.UP);
        if (egg) {
            stage.observed("spawn egg", script.subject.mod(), script.subject.id(),
                    stage.entities(place, Entity.class).size() > before ? null : "used on a block, no entity appeared");
        }
    }

    /** A pickaxe, axe, shovel or hoe digs what it is for faster than a hand. An empty powered tool may not. */
    private void tool(DrivePlan.Subject subject, ItemStack proto) {
        Item item = proto.getItem();
        BlockState made = item instanceof PickaxeItem || proto.is(ItemTags.PICKAXES) ? Blocks.STONE.defaultBlockState()
                : item instanceof AxeItem || proto.is(ItemTags.AXES) ? Blocks.OAK_LOG.defaultBlockState()
                : item instanceof ShovelItem || proto.is(ItemTags.SHOVELS) ? Blocks.DIRT.defaultBlockState()
                : item instanceof HoeItem || proto.is(ItemTags.HOES) ? Blocks.HAY_BLOCK.defaultBlockState() : null;
        if (made == null) return;
        var energy = proto.getCapability(Capabilities.EnergyStorage.ITEM);
        if (energy != null && energy.getEnergyStored() == 0) return;
        boolean digs = proto.getDestroySpeed(made) > 1 || proto.getDestroySpeed(Blocks.STONE.defaultBlockState()) > 1;
        stage.observed("tool", subject.mod(), subject.id(),
                digs ? null : "a tool that digs " + BuiltInRegistries.BLOCK.getKey(made.getBlock()).getPath() + " no faster than a hand");
    }

    /**
     * Holds the tool a player would break the block with: the one of its mineable tag, else whichever gets its drops (a web's sword, a wool's
     * shears). An empty hand runs no harvest code of a block that wants a tool.
     */
    private void holdToolFor(BlockState state, BlockPos m) {
        Item tagged = state.is(BlockTags.MINEABLE_WITH_AXE) ? Items.NETHERITE_AXE
                : state.is(BlockTags.MINEABLE_WITH_SHOVEL) ? Items.NETHERITE_SHOVEL
                : state.is(BlockTags.MINEABLE_WITH_HOE) ? Items.NETHERITE_HOE : Items.NETHERITE_PICKAXE;
        for (Item tool : new Item[] {tagged, Items.NETHERITE_PICKAXE, Items.NETHERITE_AXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_HOE,
                Items.NETHERITE_SWORD, Items.SHEARS}) {
            stage.hold(new ItemStack(tool));
            if (state.canHarvestBlock(stage.level, m, stage.player)) return;
        }
        stage.hold(new ItemStack(tagged));
    }

    /**
     * Before a block is broken with a fitting tool: what to check once it is gone. A block with an item that drops nothing, and nothing with silk
     * touch either (glass does then), is flagged.
     */
    private Runnable drops(Script script, int place, BlockPos m, Block b) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockState state = level.getBlockState(m);
        if (b.asItem() == Items.AIR) return () -> {};
        if (!stage.player.hasCorrectToolForDrops(state, level, m)) {
            if (state.getDestroySpeed(level, m) >= 0) { // not bedrock: one that wants its own mod's tool, or one whose tool we do not know
                stage.observed("drops", script.subject.mod(), script.subject.id(), "no netherite tool or shears gets its drops");
            }
            return () -> {};
        }
        ItemStack silk = new ItemStack(Items.NETHERITE_PICKAXE);
        silk.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        boolean silkDrops = !Block.getDrops(state, level, m, level.getBlockEntity(m), stage.player, silk).isEmpty();
        Set<Entity> lying = new java.util.HashSet<>(stage.entities(place, Entity.class));
        return () -> {
            if (level.getBlockState(m).is(b)) return; // it was not broken
            boolean dropped = stage.entities(place, Entity.class).stream().anyMatch(e -> !lying.contains(e))
                    || stage.player.getInventory().items.stream().skip(1).anyMatch(st -> !st.isEmpty());
            stage.observed("drops", script.subject.mod(), script.subject.id(),
                    dropped || silkDrops ? null : "broken with a fitting tool, nothing dropped");
        };
    }

    /** Sets the block where placing it by hand did not, and has it set its other parts as a placing would. */
    private void set(BlockPos m, Block b, ItemStack placing) {
        stage.level.setBlock(m, b.defaultBlockState(), Block.UPDATE_ALL);
        if (stage.level.getBlockState(m).is(b)) b.setPlacedBy(stage.level, m, stage.level.getBlockState(m), stage.player, placing.copy());
    }

    /** Placed, used with an empty hand, told of a neighbour, broken. */
    private void briefBlock(Script script, int place, Block b, ItemStack placing) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockPos m = stage.middle(place);
        script.add(player(place, "place", 1, () -> {
            if (!placing.isEmpty()) {
                stage.hold(placing.copy());
                stage.useOn(m.below(), Direction.UP);
            }
            if (!level.getBlockState(m).is(b)) set(m, b, placing);
        }));
        script.add(player(place, "use with empty hand", 1, () -> {
            if (level.getBlockState(m).is(b)) stage.useOn(m, Direction.WEST);
        }));
        script.add(alone("neighbour change", 2, () -> {
            level.setBlock(m.east(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(m.east(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }));
        script.add(player(place, "break", 1, () -> {
            BlockState state = level.getBlockState(m);
            if (!state.is(b)) return;
            holdToolFor(state, m);
            stage.player.gameMode.destroyBlock(m);
        }));
    }

    /** Used on a block and in the air, crafted if a recipe makes it, carried. */
    private void briefItem(Script script, int place, ItemStack proto) {
        BlockPos m = stage.middle(place);
        script.add(new Step("use on a block", true, false, 1, x -> {
            ready(x, place, "use on a block");
            egg(x, place, proto);
            menu(x, "use on a block");
        }));
        script.add(player(place, "use in the air", 1, () -> {
            stage.hold(proto.copy());
            stage.use();
            stage.player.releaseUsingItem();
        }));
        RecipeHolder<CraftingRecipe> recipe = crafted.get(proto.getItem());
        if (recipe != null) script.add(player(place, "craft it", 1, () -> craft(place, recipe.value())));
        script.add(player(place, "carry it", 1, () -> stage.hold(proto.copy())));
    }

    private void item(Script script, int place, ItemStack proto) {
        Item item = proto.getItem();
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockPos m = stage.middle(place);
        script.add(new Step("use on a block", true, false, 2, x -> {
            ready(x, place, "use on a block");
            egg(x, place, proto);
            menu(x, "use on a block");
        }));
        script.add(new Step("use in the air", true, true, 2, x -> {
            ready(x, place, "use in the air");
            stage.place(m.west(2), Vec3.atCenterOf(m.east(4).above()));
            stage.hold(proto.copy());
            stage.player.getInventory().setItem(9, new ItemStack(Items.ARROW, 16));
            stage.player.getFoodData().setFoodLevel(6); // a full player eats nothing
            UseAnim anim = proto.getUseAnimation();
            String fed = proto.has(DataComponents.FOOD) || anim == UseAnim.EAT || anim == UseAnim.DRINK ? eaten() : null;
            stage.use();
            // long enough to finish eating or drinking; what is held longer (a bow) is let go after a second
            int duration = stage.player.isUsingItem() ? stage.player.getUseItem().getUseDuration(stage.player) : 0;
            int hold = duration <= 40 ? duration : 20;
            x.then(List.of(new Step("hold it", true, true, hold, y -> {}), new Step("release it", true, false, 2, y -> {
                // still chewing: too slow to say anything
                if (fed != null && duration <= 40 && !stage.player.isUsingItem()) {
                    stage.observed("food", y.subject.mod(), y.subject.id(), fed.equals(eaten()) ? "eating or drinking it changed nothing" : null);
                }
                if (stage.player.isUsingItem()) stage.player.releaseUsingItem();
                menu(y, "use in the air");
            })));
        }));
        LivingEntity[] target = {null};
        script.add(alone("a target", 2, () -> {
            stage.clear(place, true);
            target[0] = (LivingEntity) EntityType.PIG.spawn(level, m, MobSpawnType.COMMAND);
        }));
        script.add(player(place, "attack with it", 2, () -> {
            stage.hold(proto.copy());
            if (target[0] != null && target[0].isAlive()) {
                beside(target[0]);
                stage.player.attack(target[0]);
            }
        }));
        script.add(player(place, "use on an entity", 2, () -> {
            stage.hold(proto.copy());
            if (target[0] != null && target[0].isAlive()) interact(target[0]);
        }));
        script.add(player(place, "mine with it", 2, () -> {
            stage.clear(place, true);
            level.setBlock(m, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            stage.hold(proto.copy());
            tool(script.subject, proto);
            stage.player.gameMode.destroyBlock(m);
        }));
        RecipeHolder<CraftingRecipe> recipe = crafted.get(item);
        if (recipe != null) script.add(player(place, "craft it", 2, () -> craft(place, recipe.value())));
        ItemStack probe = proto.copy();
        Equipable wearable = Equipable.get(probe);
        EquipmentSlot slot = wearable == null ? null : wearable.getEquipmentSlot();
        script.add(new Step(slot != null && slot.isArmor() ? "wear it" : "carry it", true, true, slot != null && slot.isArmor() ? 12 : 4, x -> {
            ready(x, place, "carry");
            if (slot != null && slot.isArmor()) stage.player.setItemSlot(slot, proto.copy());
            else {
                stage.hold(proto.copy());
                stage.player.getInventory().setItem(9, proto.copy());
            }
            // the bar under its icon: common code, though a client asks
            ItemStack held = proto.copy();
            if (held.isBarVisible()) {
                held.getBarWidth();
                held.getBarColor();
            }
        }));
        script.add(new Step("look at it", true, false, 1, x -> GapEvents.look(stage.server)));
        script.add(player(place, "drop it", 3, () -> stage.player.drop(proto.copy(), false)));
        script.add(player(place, "pick it up", 1, () -> pickUp(place)));
        if (probe.isDamageableItem()) {
            script.add(player(place, "wear it out", 2, () -> {
                stage.clear(place, true);
                level.setBlock(m, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
                ItemStack worn = proto.copy();
                worn.setDamageValue(worn.getMaxDamage() - 1);
                stage.hold(worn);
                stage.player.gameMode.destroyBlock(m);
                stage.useOn(m.below(), Direction.UP);
            }));
        }
    }

    private void craft(int place, CraftingRecipe recipe) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockPos m = stage.middle(place);
        stage.clear(place, true);
        level.setBlock(m, Blocks.CRAFTING_TABLE.defaultBlockState(), Block.UPDATE_ALL);
        stage.useOn(m, Direction.WEST);
        if (!(stage.player.containerMenu instanceof CraftingMenu menu)) return;
        List<Ingredient> in = recipe.getIngredients();
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        for (int i = 0; i < in.size(); i++) {
            ItemStack[] of = in.get(i).getItems();
            if (of.length == 0 || i / width > 2) continue;
            menu.setCarried(of[0].copyWithCount(1));
            menu.clicked(1 + i / width * 3 + i % width, 0, ClickType.PICKUP, stage.player);
        }
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.QUICK_MOVE, stage.player);
        stage.player.closeContainer();
    }

    private void beside(Entity e) {
        BlockPos at = BlockPos.containing(e.getX() - 1.5, e.getY(), e.getZ());
        stage.place(at, e.getBoundingBox().getCenter());
    }

    /** What the client sends for a right click on an entity. */
    private void interact(Entity e) {
        beside(e);
        Vec3 hit = new Vec3(0, e.getBbHeight() / 2, 0);
        stage.player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(e, stage.player.isShiftKeyDown(), InteractionHand.MAIN_HAND, hit));
        stage.player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(e, stage.player.isShiftKeyDown(), InteractionHand.MAIN_HAND));
    }

    private void entity(Script script, int place, EntityType<?> type) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        BlockPos m = stage.middle(place);
        Entity[] it = {null};
        script.add(new Step("spawn", false, false, 60, x -> {
            it[0] = type.spawn(level, m, MobSpawnType.SPAWN_EGG);
            if (it[0] == null) x.stop();
        }));
        script.add(alone("look at it", 1, () -> GapEvents.look(stage.server)));
        script.add(player(place, "use it with an empty hand", 2, () -> {
            if (there(it[0])) interact(it[0]);
        }));
        List<Item> with = new ArrayList<>(List.of(Items.WHEAT, Items.CARROT, Items.WHEAT_SEEDS, Items.BEEF, Items.COD, Items.BONE, Items.APPLE, Items.SADDLE,
                Items.BUCKET, Items.SHEARS, Items.NAME_TAG, Items.LEAD));
        with.addAll(own(script.subject.mod(), 6));
        for (Item item : with) {
            script.add(player(place, "use it with " + BuiltInRegistries.ITEM.getKey(item).getPath(), 1, () -> {
                // several times: taming takes tries
                for (int i = 0; i < (item == Items.BONE || item == Items.COD || item == Items.WHEAT_SEEDS ? 8 : 1) && there(it[0]); i++) {
                    stage.hold(held(item).copyWithCount(16));
                    interact(it[0]);
                }
            }));
        }
        script.add(new Step("mount", true, true, 20, x -> {
            ready(x, place, "mount");
            if (!there(it[0])) return;
            beside(it[0]);
            if (stage.player.getVehicle() == null) stage.player.startRiding(it[0]);
            if (stage.player.getVehicle() == null) return;
            List<Step> keys = new ArrayList<>();
            for (int i = 0; i < 30; i++) {
                int tick = i;
                keys.add(new Step("steer", true, true, 0, y -> stage.steer(tick)));
            }
            x.then(keys);
        }));
        script.add(new Step("dismount", true, false, 2, x -> stage.player.stopRiding()));
        script.add(alone("save and load", 20, () -> {
            if (!there(it[0])) return;
            CompoundTag tag = new CompoundTag();
            if (!it[0].save(tag)) return;
            it[0].discard();
            Entity again = EntityType.create(tag, level).orElse(null);
            if (again == null) throw new IllegalStateException("the entity did not load again from what it saved");
            level.addFreshEntity(again);
            it[0] = again;
        }));
        net.minecraft.server.level.ServerLevel nether = stage.server.getLevel(Level.NETHER);
        if (nether != null) script.add(alone("to the Nether and back", 10, () -> {
            if (!there(it[0])) return;
            Entity away = it[0].changeDimension(new DimensionTransition(nether, new Vec3(0.5, 130, 0.5), Vec3.ZERO, 0, 0, DimensionTransition.DO_NOTHING));
            if (away == null) return; // it may not leave
            it[0] = away.changeDimension(new DimensionTransition(level, Vec3.atBottomCenterOf(m), Vec3.ZERO, 0, 0, DimensionTransition.DO_NOTHING));
        }));
        script.add(player(place, "attack it", 12, () -> {
            stage.hold(new ItemStack(Items.IRON_SWORD));
            if (there(it[0])) {
                beside(it[0]);
                stage.player.attack(it[0]);
            }
        }));
        script.add(player(place, "kill it", 30, () -> {
            if (!there(it[0])) return;
            it[0].invulnerableTime = 0;
            it[0].hurt(level.damageSources().playerAttack(stage.player), 100_000);
            if (it[0] instanceof LivingEntity living ? living.isAlive() && living.getHealth() > 0 : !it[0].isRemoved()) it[0].kill();
        }));
        script.add(player(place, "pick up the drops", 1, () -> pickUp(place)));
    }

    private static boolean there(Entity e) {
        return e != null && !e.isRemoved();
    }

    private void effect(Script script, int place, ResourceLocation id) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        Holder<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.getHolder(id).orElse(null);
        if (effect == null) return;
        script.add(new Step("effect on the player", true, true, 40, x -> {
            ready(x, place, "effect");
            stage.player.addEffect(new MobEffectInstance(effect, 200, 1));
        }));
        script.add(new Step("effect ends", true, false, 1, x -> stage.player.removeAllEffects()));
        // the player first: an effect is written for one. On an animal only what happens within the step, and it never ticks with it
        script.add(alone("effect on a pig", 1, () -> {
            var pig = EntityType.PIG.spawn(level, stage.middle(place), MobSpawnType.COMMAND);
            if (pig == null) return;
            try {
                pig.addEffect(new MobEffectInstance(effect, 30, 0));
                effect.value().applyEffectTick(pig, 0);
                pig.removeAllEffects();
            } finally {
                pig.discard();
            }
        }));
    }

    private void enchantment(Script script, int place, ResourceLocation id) {
        net.minecraft.server.level.ServerLevel level = stage.level;
        Holder<Enchantment> enchantment = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(id).orElse(null);
        if (enchantment == null) return;
        script.add(new Step("enchanted item", true, true, 20, x -> {
            ready(x, place, "enchantment");
            List<Item> items = new ArrayList<>(List.of(Items.IRON_SWORD, Items.IRON_PICKAXE, Items.BOW, Items.IRON_CHESTPLATE, Items.IRON_HELMET,
                    Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.CROSSBOW, Items.TRIDENT, Items.FISHING_ROD, Items.SHEARS));
            items.addAll(own(x.subject.mod(), 40));
            ItemStack stack = items.stream().map(ItemStack::new).filter(s -> enchantment.value().canEnchant(s)).findFirst().orElse(null);
            if (stack == null) return;
            stack.enchant(enchantment, enchantment.value().getMaxLevel());
            Equipable wearable = Equipable.get(stack);
            if (wearable != null && wearable.getEquipmentSlot().isArmor()) {
                stage.player.setItemSlot(wearable.getEquipmentSlot(), stack);
                return;
            }
            stage.hold(stack);
            BlockPos m = stage.middle(place);
            var pig = EntityType.PIG.spawn(level, m, MobSpawnType.COMMAND);
            if (pig != null) {
                beside(pig);
                stage.player.attack(pig);
            }
            level.setBlock(m.north(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            stage.player.gameMode.destroyBlock(m.north());
            stage.use();
            stage.player.stopUsingItem();
        }));
        script.add(new Step("enchanted item put away", true, false, 1, x -> stage.player.getInventory().clearContent()));
    }

    private void advancement(Script script, int place, ResourceLocation id) {
        script.add(player(place, "advancement earned", 1, () -> {
            var holder = stage.server.getAdvancements().get(id);
            if (holder == null) return;
            for (String criterion : holder.value().criteria().keySet()) stage.player.getAdvancements().award(holder, criterion);
        }));
    }

    private CommandDispatcher<CommandSourceStack> dispatcher() {
        return stage.server.getCommands().getDispatcher();
    }

    /** The mod whose code answers a command below this node, or null. */
    private String modOfCommands(CommandNode<CommandSourceStack> node, int depth) {
        if (node.getCommand() != null) {
            String mod = modules.get(node.getCommand().getClass().getModule());
            if (mod != null) return mod;
        }
        if (depth < 4) {
            for (CommandNode<CommandSourceStack> child : node.getChildren()) {
                String mod = modOfCommands(child, depth + 1);
                if (mod != null) return mod;
            }
        }
        return null;
    }

    /** Command lines below a node that need no argument or a simple one. Nothing that generates, reloads or stops. */
    private void lines(CommandNode<CommandSourceStack> node, String line, int depth, Map<String, Boolean> out) {
        if (node.getCommand() != null && out.size() < COMMANDS_PER_ROOT) out.put(line, true);
        if (depth >= 4) return;
        Map<String, CommandNode<CommandSourceStack>> children = new TreeMap<>();
        node.getChildren().forEach(c -> children.put(c.getName(), c));
        for (CommandNode<CommandSourceStack> child : children.values()) {
            String word = child.getName();
            if (child instanceof ArgumentCommandNode<?, ?> argument) {
                Object type = argument.getType();
                word = type instanceof IntegerArgumentType ? "1" : type instanceof BoolArgumentType ? "true" : type instanceof StringArgumentType ? "a"
                        : type instanceof EntityArgument ? "@s" : type instanceof BlockPosArgument ? "~ ~ ~" : null;
            } else if (DriveReport.harmfulWord(word)) {
                word = null;
            }
            if (word != null) lines(child, line + " " + word, depth + 1, out);
        }
    }

    private void command(Script script, int place, String name) {
        CommandNode<CommandSourceStack> root = dispatcher().getRoot().getChild(name);
        if (root == null) return;
        Map<String, Boolean> lines = new java.util.LinkedHashMap<>();
        lines(root, name, 0, lines);
        for (String line : lines.keySet()) {
            script.add(player(place, "/" + line, 1, () -> {
                try {
                    dispatcher().execute(line, stage.player.createCommandSourceStack().withPermission(4));
                } catch (CommandSyntaxException | org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyCommandRuntimeException e) {
                    // the command says no: that is an answer
                }
            }));
        }
    }
}
