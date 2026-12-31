package org.kylebeep.legacyconnector.mixinplugin.late;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.modprobes.ModProbes;
import org.kylebeep.legacyconnector.testsupport.ModJars;

/** Bone meal, an explosion and tools on a block of a mod of each version, through the game's own code; prints what the block was asked. Argument: a folder for the mods' jars. */
public final class BlockQuestionsRun {
    private static String listener = "";

    private BlockQuestionsRun() {}

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        NeoForge.EVENT_BUS.start();
        ((MappedRegistry<?>) BuiltInRegistries.BLOCK).unfreeze();
        NeoForge.EVENT_BUS.addListener(BonemealEvent.class, e -> {
            if (listener.equals("refuses")) e.setSuccessful(false);
            if (listener.equals("reads")) System.out.println("  read " + e.isValidBonemealTarget());
        });
        Path dir = Files.createDirectories(Path.of(args[0]));
        ask("native", new ModProbes.Asked());
        for (String version : List.of("1.14.4", "1.16.5", "1.18.2", "1.19.2", "1.20.1")) {
            ask(version, ModJars.hostedAs(dir, version).get(ModProbes.Asked.class, Block.class).getConstructor().newInstance());
        }
        System.exit(0);
    }

    private static void ask(String name, Block block) throws Exception {
        @SuppressWarnings("unchecked")
        List<String> asked = (List<String>) block.getClass().getField("asked").get(block);
        BlockState state = block.defaultBlockState(), lit = state.setValue(BlockStateProperties.LIT, true);
        BlockPos pos = new BlockPos(0, 64, 0);
        BlocksLevel level = BlocksLevel.of(Map.of(pos, state));
        for (String l : new String[] {"", "refuses", "reads"}) {
            listener = l;
            asked.clear();
            boolean done = BoneMealItem.applyBonemeal(new ItemStack(Items.BONE_MEAL), level, pos, null);
            System.out.println(name + " meal " + l + " " + done + " " + asked);
        }
        Explosion explosion = Allocated.of(Explosion.class);
        Allocated.set(explosion, Explosion.class, "blockInteraction", Explosion.BlockInteraction.DESTROY);
        asked.clear();
        state.onExplosionHit(level, pos, explosion, (stack, at) -> {});
        System.out.println(name + " explosion " + asked);
        System.out.println(name + " speed " + new ItemStack(Items.STONE_SHOVEL).getDestroySpeed(lit) + " " + new ItemStack(Items.STONE_PICKAXE).getDestroySpeed(lit)
                + " " + new ItemStack(Items.STONE_SHOVEL).getDestroySpeed(state) + " " + new ItemStack(Items.STONE_PICKAXE).getDestroySpeed(state)
                + " " + new ItemStack(Items.STICK).getDestroySpeed(lit));
    }
}
