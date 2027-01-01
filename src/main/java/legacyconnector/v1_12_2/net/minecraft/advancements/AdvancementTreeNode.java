package legacyconnector.v1_12_2.net.minecraft.advancements;

import java.util.ArrayList;
import java.util.List;

/** 1.12.2's layout of an advancement tab: every advancement's column is its depth, the rows are spread so that no two lines cross. */
public class AdvancementTreeNode {
    private final Advancement advancement;
    private final AdvancementTreeNode parent;
    private final AdvancementTreeNode sibling;
    private final int index;
    private final List<AdvancementTreeNode> children = new ArrayList<>();
    private AdvancementTreeNode ancestor;
    private AdvancementTreeNode thread;
    private int x;
    private float y;
    private float mod;
    private float change;
    private float shift;

    public AdvancementTreeNode(Advancement advancement, AdvancementTreeNode parent, AdvancementTreeNode sibling, int index, int x) {
        if (advancement.getDisplay() == null) throw new IllegalArgumentException("Can't position an invisible advancement!");
        this.advancement = advancement;
        this.parent = parent;
        this.sibling = sibling;
        this.index = index;
        this.ancestor = this;
        this.x = x;
        this.y = -1.0F;
        AdvancementTreeNode last = null;
        for (Advancement child : advancement.getChildren()) last = buildSubTree(child, last);
    }

    /** An invisible advancement takes no place: its children stand in it. */
    private AdvancementTreeNode buildSubTree(Advancement child, AdvancementTreeNode last) {
        if (child.getDisplay() != null) {
            last = new AdvancementTreeNode(child, this, last, children.size() + 1, x + 1);
            children.add(last);
        } else {
            for (Advancement next : child.getChildren()) last = buildSubTree(next, last);
        }
        return last;
    }

    private void firstWalk() {
        if (children.isEmpty()) {
            y = sibling != null ? sibling.y + 1.0F : 0.0F;
            return;
        }
        AdvancementTreeNode last = null;
        for (AdvancementTreeNode child : children) {
            child.firstWalk();
            last = child.apportion(last == null ? child : last);
        }
        executeShifts();
        float middle = (children.get(0).y + children.get(children.size() - 1).y) / 2.0F;
        if (sibling != null) {
            y = sibling.y + 1.0F;
            mod = y - middle;
        } else {
            y = middle;
        }
    }

    private float secondWalk(float offset, int column, float lowest) {
        y += offset;
        x = column;
        if (y < lowest) lowest = y;
        for (AdvancementTreeNode child : children) lowest = child.secondWalk(offset + mod, column + 1, lowest);
        return lowest;
    }

    private void thirdWalk(float offset) {
        y += offset;
        for (AdvancementTreeNode child : children) child.thirdWalk(offset);
    }

    private void executeShifts() {
        float shifted = 0.0F;
        float changed = 0.0F;
        for (int i = children.size() - 1; i >= 0; i--) {
            AdvancementTreeNode child = children.get(i);
            child.y += shifted;
            child.mod += shifted;
            changed += child.change;
            shifted += child.shift + changed;
        }
    }

    private AdvancementTreeNode getFirstChild() {
        return thread != null ? thread : children.isEmpty() ? null : children.get(0);
    }

    private AdvancementTreeNode getLastChild() {
        return thread != null ? thread : children.isEmpty() ? null : children.get(children.size() - 1);
    }

    private AdvancementTreeNode apportion(AdvancementTreeNode last) {
        if (sibling == null) return last;
        AdvancementTreeNode innerRight = this;
        AdvancementTreeNode outerRight = this;
        AdvancementTreeNode innerLeft = sibling;
        AdvancementTreeNode outerLeft = parent.children.get(0);
        float innerRightMod = mod;
        float outerRightMod = mod;
        float innerLeftMod = innerLeft.mod;
        float outerLeftMod = outerLeft.mod;
        while (innerLeft.getLastChild() != null && innerRight.getFirstChild() != null) {
            innerLeft = innerLeft.getLastChild();
            innerRight = innerRight.getFirstChild();
            outerLeft = outerLeft.getFirstChild();
            outerRight = outerRight.getLastChild();
            outerRight.ancestor = this;
            float apart = innerLeft.y + innerLeftMod - (innerRight.y + innerRightMod) + 1.0F;
            if (apart > 0.0F) {
                innerLeft.getAncestor(this, last).moveSubtree(this, apart);
                innerRightMod += apart;
                outerRightMod += apart;
            }
            innerLeftMod += innerLeft.mod;
            innerRightMod += innerRight.mod;
            outerLeftMod += outerLeft.mod;
            outerRightMod += outerRight.mod;
        }
        if (innerLeft.getLastChild() != null && outerRight.getLastChild() == null) {
            outerRight.thread = innerLeft.getLastChild();
            outerRight.mod += innerLeftMod - outerRightMod;
        } else {
            if (innerRight.getFirstChild() != null && outerLeft.getFirstChild() == null) {
                outerLeft.thread = innerRight.getFirstChild();
                outerLeft.mod += innerRightMod - outerLeftMod;
            }
            last = this;
        }
        return last;
    }

    private void moveSubtree(AdvancementTreeNode right, float by) {
        float between = right.index - index;
        if (between != 0.0F) {
            right.change -= by / between;
            change += by / between;
        }
        right.shift += by;
        right.y += by;
        right.mod += by;
    }

    private AdvancementTreeNode getAncestor(AdvancementTreeNode of, AdvancementTreeNode otherwise) {
        return ancestor != null && of.parent.children.contains(ancestor) ? ancestor : otherwise;
    }

    private void updatePosition() {
        advancement.mcc$place(x, y);
        for (AdvancementTreeNode child : children) child.updatePosition();
    }

    /** Places the advancements of a tab. */
    public static void layout(Advancement root) {
        if (root.getDisplay() == null) throw new IllegalArgumentException("Can't position children of an invisible root!");
        AdvancementTreeNode node = new AdvancementTreeNode(root, null, null, 1, 0);
        node.firstWalk();
        float lowest = node.secondWalk(0.0F, 0, node.y);
        if (lowest < 0.0F) node.thirdWalk(-lowest);
        node.updatePosition();
    }
}
