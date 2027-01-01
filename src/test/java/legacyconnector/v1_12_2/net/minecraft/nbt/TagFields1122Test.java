package legacyconnector.v1_12_2.net.minecraft.nbt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** NBTTagList kept its tags in an ArrayList and NBTTagCompound in a HashMap; mods read the private fields, cast what they get and change it. */
class TagFields1122Test {
    private static NBTTagList three() {
        NBTTagList list = new NBTTagList();
        for (String s : new String[] {"a", "b", "c"}) list.appendTag(new NBTTagString(s));
        return list;
    }

    private static String text(NBTTagList list) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < list.tagCount(); i++) out.append(list.getStringTagAt(i));
        return out.toString();
    }

    private static NBTTagString tag(String s) {
        return new NBTTagString(s);
    }

    /** Forestry 1.12.2 asks for the field by its place (1), others by name; both cast to ArrayList. */
    @Test
    @SuppressWarnings("unchecked")
    void theListIsAnArrayList() {
        NBTTagList list = three();
        ArrayList<NBTBase> byPlace = legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(NBTTagList.class, list, 1);
        ArrayList<NBTBase> byName = legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(NBTTagList.class, list, "tagList", "field_74747_a");
        assertEquals(3, byPlace.size());
        byPlace.add(tag("d"));
        byName.remove(0);
        byName.set(0, tag("B"));
        assertEquals("Bcd", text(list));
        byName.removeIf(t -> text(t).equals("c"));
        assertEquals("Bd", text(list));
        byName.addAll(0, List.of(tag("x"), tag("y")));
        byName.sort(java.util.Comparator.comparing(TagFields1122Test::text));
        assertEquals("Bdxy", text(list));
        byName.replaceAll(t -> tag(text(t) + "1"));
        byName.removeLast();
        byName.addFirst(tag("0"));
        assertEquals("0B1d1x1", text(list));
        List<NBTBase> copy = (List<NBTBase>) byName.clone();
        copy.clear();
        assertEquals(4, list.tagCount());
        byName.clear();
        assertEquals(0, list.tagCount());
    }

    private static String text(NBTBase tag) {
        return tag.mcc$modern().getAsString();
    }

    /** A tag a mod puts into the list goes on being written. */
    @Test
    @SuppressWarnings("unchecked")
    void aTagPutInStaysTheSame() {
        NBTTagList list = new NBTTagList();
        NBTTagCompound in = new NBTTagCompound();
        ((List<NBTBase>) NBTTagList.mcc$get$tagList(list)).add(in);
        in.setInteger("Amount", 3000);
        assertEquals(3000, list.getCompoundTagAt(0).getInteger("Amount"));
    }

    @Test
    void aListPutInTheField() {
        NBTTagList list = three();
        NBTTagList.mcc$set$tagList(list, new ArrayList<>(List.of(tag("n"), tag("m"))));
        assertEquals("nm", text(list));
        NBTTagList.mcc$set$tagList(list, NBTTagList.mcc$get$tagList(list));
        assertEquals("nm", text(list));
    }

    @Test
    void theMapIsAHashMap() {
        NBTTagCompound c = new NBTTagCompound();
        c.setInteger("one", 1);
        c.setInteger("two", 2);
        HashMap<String, NBTBase> map = legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(NBTTagCompound.class, c, "tagMap", "field_74784_a");
        map.computeIfAbsent("three", k -> new NBTTagInt(3));
        map.putIfAbsent("one", new NBTTagInt(9));
        map.merge("two", new NBTTagInt(5), (a, b) -> b);
        assertEquals("1 5 3", c.getInteger("one") + " " + c.getInteger("two") + " " + c.getInteger("three"));
        map.entrySet().removeIf(e -> e.getKey().equals("one"));
        map.keySet().remove("two");
        assertFalse(c.hasKey("one") || c.hasKey("two"));
        for (Map.Entry<String, NBTBase> e : map.entrySet()) e.setValue(new NBTTagInt(7));
        assertEquals(7, c.getInteger("three"));
        map.values().clear();
        assertTrue(map.isEmpty() && c.hasNoTags());
        NBTTagCompound.mcc$set$tagMap(c, new HashMap<>(Map.of("four", new NBTTagInt(4))));
        NBTTagCompound.mcc$set$tagMap(c, NBTTagCompound.mcc$get$tagMap(c));
        assertEquals(4, c.getInteger("four"));
    }
}
