package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_20_1.Early1201;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A method or constructor a mod looks up by name, called through each kind of row a direct call of it goes through: receiver, order and types. */
class CallRows1201Test {
    /** A game class as the tests' stand-in, with what 1.21.1 has; the rows added below are for what it had. */
    public static class Shop {
        final String made;

        private Shop(String name, int size, boolean open) {
            made = name + ":" + size + ":" + open;
        }

        public Shop() {
            this("shop", 1, true);
        }

        public String sell(String item, int count) {
            return made + " sells " + count + " " + item;
        }

        private String deliver(int count, String item, boolean fast, float weight, String to, Object with) {
            return made + " delivers " + count + " " + item + " " + fast + " " + weight + " to " + to + " with " + with;
        }

        public String owner() {
            return "owner of " + made;
        }

        public static String open(String name, int size) {
            return name + size;
        }

        public String greet(String who) {
            return "shop greets " + who;
        }
    }

    public static class Bakery extends Shop {
        @Override
        public String greet(String who) {
            return "bakery greets " + who;
        }

        static MethodHandles.Lookup lookup() {
            return MethodHandles.lookup();
        }
    }

    // the helpers the rows name
    public static int price(Shop shop, int count, String item) {
        return shop.made.length() + count * 10 + item.length();
    }

    public static String motto(String of) {
        return "motto of " + of;
    }

    public static Shop build(String name) {
        return new Shop(name, 7, false);
    }

    public static String any(Object receiver, int n) {
        return receiver + "#" + n;
    }

    public static String superGreet(Shop shop, String who) {
        return "base row for " + shop.made + " and " + who;
    }

    public static List<String> listed(Shop shop) {
        return List.of(shop.made);
    }

    public static String fails(Shop shop) throws java.io.IOException {
        throw new java.io.IOException("inside");
    }

    public static Object joined(String a, Shop shop) {
        return a + "+" + shop.made;
    }

    public static Object asList(String result) {
        return List.of(result);
    }

    public static String shout(String result) {
        return result.toUpperCase(java.util.Locale.ROOT);
    }

    static final List<String> HOOKED = new ArrayList<>();

    public static void built(Object made, int size) {
        HOOKED.add(((Shop) made).made + "/" + size);
    }

    private static final String T = CallRows1201Test.class.getName().replace('.', '/'), SHOP = T + "$Shop", S = "Ljava/lang/String;";

    private static void row(String name, String desc, String helper, String helperName, String helperDesc, String tag) {
        String args = desc.substring(0, desc.indexOf(')') + 1);
        CallRows1201.rows().computeIfAbsent(SHOP + "." + name + args + tag, k -> new ArrayList<>()).add(new CallRows1201.Row(0, SHOP, name, desc, helper, helperName, helperDesc));
    }

    @BeforeAll
    static void rows() {
        row("price", "(I" + S + ")I", T, "price", null, "");
        row("motto", "(" + S + ")" + S, T, "motto", "(" + S + ")" + S, "");
        row("any", "(I)" + S, T, "any", "(Ljava/lang/Object;I)" + S, "");
        row("fails", "()" + S, T, "fails", null, "");
        row("<init>", "(" + S + ")V", T, "build", null, "");
        row("vend", "(" + S + "I)" + S, "=", "sell", null, "");
        row("vendAny", "(" + S + "I)Ljava/lang/Object;", "=", "sell", "(" + S + "I)" + S, "");
        row("send", "(" + S + "I)" + S, "=args:deliver", "1,0,true,2.5F,this>owner," + T + ".joined@0+this;" + T + ".shout", "(I" + S + "ZF" + S + "Ljava/lang/Object;)" + S, "");
        row("<init>", "(I" + S + ")V", "=args", "1,0,false;" + T + ".built@0", "(" + S + "IZ)V", "");
        row("sellAt", "(" + S + "IJ)" + S, "=pop", "sell", "(" + S + "I)" + S, "");
        row("sellSwapped", "(I" + S + ")" + S, "=swap", "sell", "(" + S + "I)" + S, "");
        row("sold", "(" + S + "I)Ljava/util/List;", "=post:" + T + ".asList", "sell", "(" + S + "I)" + S, "");
        row("open", "(I" + S + ")" + S, "=swap", "-", "(" + S + "I)" + S, "");
        row("hello", "(" + S + ")" + S, "=", "greet", null, "");
        row("bow", "(" + S + ")" + S, T, "price", null, "");
        row("bow", "(" + S + ")" + S, T, "superGreet", null, "@special");
        row("paint", "(I)I", "=colour", "-", null, "");
        row("nod", "(" + S + ")" + S, T, "superGreet", null, "");
        row("nod", "(" + S + ")" + S, "=", "nod", null, "@special");
        row("lost", "()Lnet/minecraft/OfAnOlderVersion;", T, "listed", "(L" + SHOP + ";)Ljava/util/List;", "");
    }

    private static Object invoke(Object target, String name, Class<?>[] params, Object... args) throws Exception {
        return Early1201.methodInvoke(Early1201.classGetDeclaredMethod(Shop.class, name, params), target, args);
    }

    private static Class<?>[] types(Class<?>... types) {
        return types;
    }

    @Test
    void aHelperGetsTheObjectFirst() throws Exception {
        assertEquals("shop:1:true".length() + 30 + 5, invoke(new Shop(), "price", types(int.class, String.class), 3, "bread"));
        assertEquals("motto of x", invoke(null, "motto", types(String.class), "x"));
        assertEquals("motto of x", invoke(new Shop(), "motto", types(String.class), "x"), "a static method ignores the object");
        assertEquals("other#4", invoke("other", "any", types(int.class), 4));
    }

    @Test
    void constructors() throws Exception {
        assertEquals("inn:7:false", ((Shop) Early1201.constructorNewInstance(Early1201.classGetDeclaredConstructor(Shop.class, String.class), "inn")).made);
        HOOKED.clear();
        assertEquals("inn:9:false", ((Shop) Early1201.constructorNewInstance(Early1201.classGetDeclaredConstructor(Shop.class, int.class, String.class), 9, "inn")).made);
        assertEquals(List.of("inn:9:false/9"), HOOKED);
        // the game's own stays the game's own
        assertEquals("a:2:true", ((Shop) open(Early1201.classGetDeclaredConstructor(Shop.class, String.class, int.class, boolean.class)).newInstance("a", 2, true)).made);
    }

    private static java.lang.reflect.Constructor<?> open(java.lang.reflect.Constructor<?> c) {
        c.setAccessible(true);
        return c;
    }

    @Test
    void rowsThatChangeTheCallInPlace() throws Exception {
        Shop shop = new Shop();
        Class<?>[] itemCount = types(String.class, int.class);
        assertEquals("shop:1:true sells 2 bread", invoke(shop, "vend", itemCount, "bread", 2));
        assertEquals("shop:1:true sells 2 bread", invoke(shop, "vendAny", itemCount, "bread", 2));
        assertEquals("shop:1:true delivers 2 bread true 2.5 to owner of shop:1:true with bread+shop:1:true".toUpperCase(java.util.Locale.ROOT),
                invoke(shop, "send", itemCount, "bread", 2));
        assertEquals("shop:1:true sells 2 bread", invoke(shop, "sellAt", types(String.class, int.class, long.class), "bread", 2, 9L));
        assertEquals("shop:1:true sells 2 bread", invoke(shop, "sellSwapped", types(int.class, String.class), 2, "bread"));
        assertEquals(List.of("shop:1:true sells 2 bread"), invoke(shop, "sold", itemCount, "bread", 2));
        assertEquals("inn3", invoke(null, "open", types(int.class, String.class), 3, "inn"));
        // an instance method is called on the object's own class
        assertEquals("bakery greets me", invoke(new Bakery(), "hello", types(String.class), "me"));
    }

    @Test
    void failuresAreThoseOfMethodInvoke() {
        assertThrows(NullPointerException.class, () -> invoke(null, "price", types(int.class, String.class), 3, "bread"));
        assertThrows(IllegalArgumentException.class, () -> invoke("no shop", "price", types(int.class, String.class), 3, "bread"));
        assertThrows(IllegalArgumentException.class, () -> invoke(new Shop(), "price", types(int.class, String.class), 3));
        assertThrows(IllegalArgumentException.class, () -> invoke(new Shop(), "price", types(int.class, String.class), "bread", 3));
        var inside = assertThrows(InvocationTargetException.class, () -> invoke(new Shop(), "fails", types()));
        assertEquals("inside", inside.getCause().getMessage());
    }

    @Test
    void whatNoRowAnswersIsStillMissing() {
        assertThrows(NoSuchMethodException.class, () -> Early1201.classGetDeclaredMethod(Shop.class, "price", int.class));
        assertThrows(NoSuchMethodException.class, () -> Early1201.classGetDeclaredMethod(Shop.class, "paint", int.class));
        assertThrows(NoSuchMethodException.class, () -> Early1201.classGetDeclaredConstructor(Shop.class, long.class));
        // a class asked for its own methods does not answer with its super class's
        assertThrows(NoSuchMethodException.class, () -> Early1201.classGetDeclaredMethod(Bakery.class, "price", int.class, String.class));
    }

    @Test
    void getMethodLooksAtTheSuperClassesToo() throws Exception {
        var method = Early1201.classGetMethod(Bakery.class, "price", int.class, String.class);
        assertEquals("shop:1:true".length() + 10 + 1, Early1201.methodInvoke(method, new Bakery(), 1, "a"));
    }

    @Test
    void methodHandles() throws Throwable {
        var lookup = MethodHandles.lookup();
        var price = CallRows1201.findVirtual(lookup, Shop.class, "price", MethodType.methodType(int.class, int.class, String.class));
        assertEquals("shop:1:true".length() + 11, (int) price.invokeExact(new Shop(), 1, "a"));
        var motto = CallRows1201.findStatic(lookup, Shop.class, "motto", MethodType.methodType(String.class, String.class));
        assertEquals("motto of b", (String) motto.invokeExact("b"));
        var build = CallRows1201.findConstructor(lookup, Shop.class, MethodType.methodType(void.class, String.class));
        assertEquals("c:7:false", ((Shop) build.invokeExact("c")).made);
        var any = CallRows1201.unreflect(lookup, Early1201.classGetDeclaredMethod(Shop.class, "any", int.class));
        assertEquals(MethodType.methodType(String.class, Shop.class, int.class), any.type(), "the object has the class that was asked");
        var made = CallRows1201.unreflectConstructor(lookup, Early1201.classGetDeclaredConstructor(Shop.class, String.class));
        assertEquals("d:7:false", ((Shop) made.invoke("d")).made);
        assertThrows(NoSuchMethodException.class, () -> CallRows1201.findStatic(lookup, Shop.class, "price", MethodType.methodType(int.class, int.class, String.class)));
    }

    @Test
    void aSuperCallGetsTheRowForSuperCalls() throws Throwable {
        MethodType type = MethodType.methodType(String.class, String.class);
        var bow = CallRows1201.findSpecial(Bakery.lookup(), Shop.class, "bow", type, Bakery.class);
        assertEquals("base row for shop:1:true and me", (String) bow.invoke(new Bakery(), "me"));
        // renamed: the super class's body, not the object's own
        var hello = CallRows1201.findSpecial(Bakery.lookup(), Shop.class, "hello", type, Bakery.class);
        assertEquals("shop greets me", (String) hello.invoke(new Bakery(), "me"));
        // a row that leaves super calls alone: not the helper for the object's own method, which would come back here
        assertNotNull(CallRows1201.findVirtual(MethodHandles.lookup(), Shop.class, "nod", type));
        assertThrows(NoSuchMethodException.class, () -> CallRows1201.findSpecial(Bakery.lookup(), Shop.class, "nod", type, Bakery.class));
    }

    /** The result had a class that is gone (1.18.2's {@code RegistryAccess.Writable}): the helper's result, as the direct call gives. */
    @Test
    void aResultOfAClassThatIsGone() throws Exception {
        assertEquals(List.of("shop:1:true"), invoke(new Shop(), "lost", types()));
    }

    private static boolean canBeAsked(CallRows1201.Row row) {
        try {
            MethodType.fromMethodDescriptorString(row.desc().substring(0, row.desc().indexOf(')') + 1) + "V", CallRows1201Test.class.getClassLoader());
            return true;
        } catch (TypeNotPresentException e) {
            return false;   // a lookup names its parameters' classes: without them it fails before it asks
        }
    }

    /** Every answered row leads to a helper or a member of the game that exists, whatever its kind; a lookup must not be answered with a call that fails. */
    @Test
    void everyRowCanBeCalled() {
        org.kylebeep.legacyconnector.GameForTests.living();
        List<String> broken = new ArrayList<>();
        int linked = 0, gone = 0, unasked = 0;
        for (var rows : CallRows1201.rows().values()) {
            for (var row : rows) {
                if (!row.answered() || row.owner().equals(SHOP)) continue;
                Class<?> owner;
                try {
                    owner = Class.forName(row.owner().replace('/', '.'), false, CallRows1201Test.class.getClassLoader());
                } catch (ClassNotFoundException | LinkageError e) {
                    gone++;   // no mod can ask a class that is not there
                    continue;
                }
                if (!canBeAsked(row)) {
                    unasked++;
                    continue;
                }
                try {
                    assertNotNull(CallRows1201.link(owner, row, null));
                    linked++;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    broken.add(row + " " + e);
                }
            }
        }
        java.util.Collections.sort(broken);
        System.out.println("call rows linked: " + linked + ", owner gone: " + gone + ", parameter gone: " + unasked + ", broken: " + broken.size());
        broken.forEach(b -> System.out.println("BROKEN " + b));
        assertTrue(linked > 5000, "linked: " + linked);
        assertTrue(unasked < 20, "not asked: " + unasked);
        assertEquals(List.of(), broken);
    }
}
