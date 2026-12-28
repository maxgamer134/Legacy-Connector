package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.permission.DefaultPermissionLevel;
import org.kylebeep.legacyconnector.v1_16_5.permission.PermissionAPI;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.TagCollection1171;

/** The 1.16.5 link-gap helpers ({@link LinkGaps1165}), Forge 36's permission API stand-in and {@code TagCollection.getIdOrThrow}. */
class LinkGaps1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void hitResultsKeepSubHitAndInfoPerObject() {
        var a = new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false);
        var b = new BlockHitResult(Vec3.ZERO, Direction.UP, BlockPos.ZERO, false);
        assertEquals(-1, LinkGaps1165.subHit(a), "Forge's default");
        assertNull(LinkGaps1165.hitInfo(a));
        LinkGaps1165.setSubHit(a, 3);
        LinkGaps1165.setHitInfo(a, "part");
        assertEquals(3, LinkGaps1165.subHit(a));
        assertEquals("part", LinkGaps1165.hitInfo(a));
        assertEquals(-1, LinkGaps1165.subHit(b));
    }

    @Test
    void shapesBoxesAndCraftingItems() {
        assertEquals(new AABB(-1, -2, -3, 1, 2, 3), LinkGaps1165.aabbOfSize(2, 4, 6));

        var shape = new BitSetDiscreteVoxelShape(2, 2, 2);
        LinkGaps1165.setFull(shape, 1, 0, 1, true, true);
        assertTrue(shape.isFull(1, 0, 1));
        LinkGaps1165.setFull(shape, 1, 0, 1, false, true);
        assertFalse(shape.isFull(1, 0, 1));

        NonNullList<ItemStack> items = NonNullList.withSize(4, ItemStack.EMPTY);
        var grid = new TransientCraftingContainer(null, 2, 2, items);
        assertSame(items, LinkGaps1165.craftingItems(grid), "the live list");
        LinkGaps1165.craftingItems(grid).set(0, new ItemStack(Items.STICK));
        assertEquals(Items.STICK, grid.getItem(0).getItem());
    }

    /** A mod turns a shape on its side with {@code -z} for {@code y}: 1.16's box sorted the corners. */
    @Test
    void theCornersOfABoxComeInAnyOrder() {
        assertEquals(new AABB(0, 0.5, 0.25, 1, 1, 0.75), Misc1165.box(16, 16, 4, 0, 8, 12).bounds());
        assertEquals(new AABB(0, 0.5, 0.25, 1, 1, 0.75), Misc1165.shapesBox(0, 1, 0.75, 1, 0.5, 0.25).bounds());
    }

    @Test
    void permissionNodesFollowTheirDefaultLevel() {
        PermissionAPI.registerNode("testmod.all", DefaultPermissionLevel.ALL, "everyone");
        PermissionAPI.registerNode("testmod.none", DefaultPermissionLevel.NONE, "nobody");
        GameProfile profile = new GameProfile(UUID.randomUUID(), "tester");
        assertTrue(PermissionAPI.hasPermission(profile, "testmod.all", null));
        assertFalse(PermissionAPI.hasPermission(profile, "testmod.none", null));
        assertFalse(PermissionAPI.hasPermission(profile, "testmod.unknown", null));
        assertFalse(PermissionAPI.hasPermission(profile, "testmod.op", null), "no server: not an operator");
        assertTrue(PermissionAPI.getPermissionHandler().getRegisteredNodes().contains("testmod.all"));
    }

    @Test
    void tagCollectionsAnswerTheIdOrThrow() {
        Identifier id = Identifier.fromNamespaceAndPath("testmod", "rods");
        Tag1171<String> tag = Tag1171.fromSet(java.util.Set.of("rod"));
        TagCollection1171<String> tags = TagCollection1171.of(Map.of(id, tag));
        assertEquals(id, tags.getIdOrThrow(tag));
        assertThrows(IllegalStateException.class, () -> tags.getIdOrThrow(Tag1171.fromSet(java.util.Set.of("other"))));
    }

    @Test
    void streamsGossipsAndRegistryKeys() {
        assertEquals(java.util.List.of("a"), LinkGaps1165.toStream(java.util.Optional.of("a")).toList());
        assertEquals(0L, LinkGaps1165.toStream(java.util.Optional.empty()).count());
        var gossips = new net.minecraft.world.entity.ai.gossip.GossipContainer();
        var dynamic = LinkGaps1165.storeGossips(gossips, com.mojang.serialization.JsonOps.INSTANCE);
        assertEquals(com.mojang.serialization.JsonOps.INSTANCE, dynamic.getOps());
        assertTrue(dynamic.getValue().isJsonArray());
    }

    @Test
    void buttonsContextAndNaming() {
        assertTrue(LinkGaps1165.buttonSensitive((net.minecraft.world.level.block.ButtonBlock) net.minecraft.world.level.block.Blocks.OAK_BUTTON));
        assertFalse(LinkGaps1165.buttonSensitive((net.minecraft.world.level.block.ButtonBlock) net.minecraft.world.level.block.Blocks.STONE_BUTTON));
        net.neoforged.fml.ModLoadingContext context = new net.neoforged.fml.ModLoadingContext();
        LinkGaps1165.setActiveContainer(context, null, null);
        assertEquals("minecraft", context.getActiveNamespace());
        assertEquals("func_71410_x", LinkGaps1165.findNameMapping(new Object(), "mcp").orElseThrow().apply(null, "func_71410_x"));
    }
}
