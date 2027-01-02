package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/** A class renamed for its own interpolation data is a new object: the hierarchy must see what later passes do to it (Fusion's sprite). */
class ReplacedSprite1192Test {
    @Test
    void theHierarchyFollowsTheReplacedClass() {
        ClassNode sprite = node("mod/Sprite", OldSprite1192Pass.SPRITE);
        sprite.fields.add(new FieldNode(0, "data", "L" + OldSprite1192Pass.INTERPOLATION + ";", null, null));
        ClassNode data = node("mod/Data", OldSprite1192Pass.INTERPOLATION);
        List<ClassNode> nodes = new ArrayList<>(List.of(sprite, data));
        Mc1201Hierarchy hierarchy = new Mc1201Hierarchy().add(sprite).add(data);

        OldSprite1192Pass.ownInterpolation(nodes, hierarchy);
        nodes.get(0).superName = OldSprite1192Pass.BASE;

        assertTrue(hierarchy.supers("mod/Sprite").contains(OldSprite1192Pass.BASE));
    }

    private static ClassNode node(String name, String superName) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.name = name;
        node.superName = superName;
        return node;
    }
}
