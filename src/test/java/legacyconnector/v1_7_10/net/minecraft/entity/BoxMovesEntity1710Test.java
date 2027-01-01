package legacyconnector.v1_7_10.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's box is where the position comes from: read in the bytecode of moveEntity, setPosition and setSize. */
class BoxMovesEntity1710Test {
    private PrimedTnt modern;

    @BeforeAll
    static void game() {
        GameForTests.entities();
    }

    @BeforeEach
    void stand() throws ReflectiveOperationException {
        modern = new PrimedTnt(EntityType.TNT, BlocksLevel.of(Map.of()));
        modern.noPhysics = true;
        modern.setPos(0.5, 64, 0.5);
    }

    private Entity view(boolean own) {
        return new Entity(modern) {
            @Override
            public boolean mcc$keepsBox() {
                return own;
            }

            @Override
            public boolean mcc$holdsPosY() {
                return own;
            }
        };
    }

    @Test
    void theNextMoveStartsAtTheBox() {
        Entity view = view(false);
        Entity.mcc$get$boundingBox(view).offset(0, 1, 0);
        view.moveEntity(0.25, 0, 0);
        assertEquals(65, modern.getY(), 1e-9);
        assertEquals(0.75, modern.getX(), 1e-9);
        assertEquals(65, modern.getBoundingBox().minY, 1e-9);
    }

    @Test
    void aChangeOfTheBoxDoesNotHoldBackATeleport() {
        Entity view = view(false);
        Entity.mcc$get$boundingBox(view).minY += 0.25;
        modern.setPos(100.5, 80, 0.5);
        var box = Entity.mcc$get$boundingBox(view);
        assertEquals(80.25, box.minY, 1e-9);
        assertEquals(100.5, (box.minX + box.maxX) / 2, 1e-6);
        assertEquals(modern.getBoundingBox().maxY, box.maxY, 1e-9);
    }

    /** What 1.7.10's moveEntity does without collisions, done by a coremod's hook in its place: the box first, then the three fields from it. */
    @Test
    void aHookInPlaceOfTheMoveMovesInAllDirections() {
        Entity view = view(false);
        boolean moved = Entity.mcc$movedByHook(view, () -> {
            Entity.mcc$get$boundingBox(view).offset(0.25, 0.5, 0.75);
            Entity.mcc$set$posX(view, (Entity.mcc$get$boundingBox(view).minX + Entity.mcc$get$boundingBox(view).maxX) / 2);
            Entity.mcc$set$posY(view, Entity.mcc$get$boundingBox(view).minY + (Entity.mcc$get$posY(view) - modern.getY()));
            Entity.mcc$set$posZ(view, (Entity.mcc$get$boundingBox(view).minZ + Entity.mcc$get$boundingBox(view).maxZ) / 2);
            return true;
        });
        assertEquals(true, moved);
        assertEquals(0.75, modern.getX(), 1e-6);
        assertEquals(64.5, modern.getY(), 1e-6);
        assertEquals(1.25, modern.getZ(), 1e-6);
        assertEquals(64.5, modern.getBoundingBox().minY, 1e-6);
        // afterwards a written position takes the box along again
        Entity.mcc$set$posX(view, 8.5);
        assertEquals(8.5, (modern.getBoundingBox().minX + modern.getBoundingBox().maxX) / 2, 1e-6);
    }

    /** Smart Moving's setHeightOffset(-1), which it calls again every tick: the bottom goes up by one once, and stays there. */
    @Test
    void aRaisedBottomIsRaisedOnce() {
        Entity view = view(true);
        double top = modern.getBoundingBox().maxY;
        Entity.mcc$get$boundingBox(view).minY += 0.5;
        Entity.mcc$set$height(view, 0.48F);
        assertEquals(64.5, modern.getBoundingBox().minY, 1e-9);
        assertEquals(top, modern.getBoundingBox().maxY, 1e-9);
        for (int tick = 0; tick < 3; tick++) {
            view.moveEntity(0, 0, 0);
            assertEquals(64.5, modern.getY(), 1e-9);
            Entity.mcc$get$boundingBox(view).minY -= 0.5;
            Entity.mcc$set$height(view, 0.98F);
            Entity.mcc$get$boundingBox(view).minY += 0.5;
            Entity.mcc$set$height(view, 0.48F);
        }
        view.moveEntity(0, 0, 0);
        assertEquals(64.5, modern.getY(), 1e-9);
    }

    @Test
    void theSizeItHasAlreadyLeavesTheBox() {
        for (boolean own : new boolean[] {true, false}) {
            modern.setPos(0.5, 64, 0.5);
            Entity view = view(own);
            Entity.mcc$get$boundingBox(view).minY += 0.25;
            view.setSize(modern.getBbWidth(), modern.getBbHeight());
            assertEquals(64.25, modern.getBoundingBox().minY, 1e-9);
            assertEquals(64.0 + modern.getBbHeight(), modern.getBoundingBox().maxY, 1e-6);
        }
    }

    @Test
    void aHeldPosYMovesNothingAndEndsWithThePlace() {
        Entity view = view(true);
        double posY = Entity.mcc$get$posY(view), before = Entity.mcc$get$prevPosY(view);
        Entity.mcc$set$posY(view, posY - 1);
        assertEquals(64, modern.getY(), 1e-9);
        assertEquals(posY - 1, Entity.mcc$get$posY(view), 1e-9);
        assertEquals(before - 1, Entity.mcc$get$prevPosY(view), 1e-9);
        modern.setPos(0.5, 90, 0.5);
        assertEquals(90 + posY - 64, Entity.mcc$get$posY(view), 1e-9);
    }
}
