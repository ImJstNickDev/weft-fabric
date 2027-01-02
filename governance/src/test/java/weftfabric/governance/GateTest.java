/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import weftfabric.governance.SharedMember.Treatment;
import weftfabric.launch.Features.State;

public class GateTest {
	private static final String PACKAGE = "weftfabric.runtime.mixin.";
	private static final int PUBLIC = Opcodes.ACC_PUBLIC;

	/** Classes before mixins. */
	private final Map<String, TestClass> game = new HashMap<>();
	/** What Mixin makes of a class, or a RuntimeException. A second entry is for the second time. */
	private final Map<String, List<Object>> transformed = new HashMap<>();
	private final List<FeatureSwitch> features = new ArrayList<>();
	private final Inventory inventory = new Inventory(List.of());
	private final List<String> made = new ArrayList<>();
	private Map<String, State> decided;
	private List<Gate.Invalid> refused;
	private Plan plan;
	private Gate gate;

	@BeforeEach
	public void addAGame() {
		for (String name : List.of("A", "B")) game.put(name, new TestClass(name, "java/lang/Object").method(PUBLIC, "tick", name + ".rare").method(PUBLIC, "rare"));
	}

	/** Adds a feature with one mixin for each target. */
	private FeatureSwitch feature(String name, String skips, String... targets) {
		List<String> mixins = List.of(targets).stream().map(target -> name + target).toList();
		FeatureSwitch ret = new FeatureSwitch(new FeatureList.Feature(name, true, "", mixins, List.of(), skips, null, null, List.of()), new FeatureSwitch.Choice(State.ON, "default", false));
		for (String target : targets) ret.add(TestClass.mixin(PACKAGE + name + target, target, "on" + name, "tick()V"));
		features.add(ret);
		return ret;
	}

	/** A class after the mixins of some features. */
	private static TestClass with(String className, String... names) {
		String[] calls = List.of(names).stream().map(name -> className + ".handler$abc000$mod$on" + name).toArray(String[]::new);
		TestClass ret = new TestClass(className, "java/lang/Object").method(PUBLIC, "tick", calls);
		for (String name : names) ret.merged(PACKAGE + name + className, "handler$abc000$mod$on" + name);
		return ret;
	}

	private final IMixinTransformer transformer = (IMixinTransformer) Proxy.newProxyInstance(GateTest.class.getClassLoader(), new Class<?>[]{IMixinTransformer.class}, (proxy, method, arguments) -> {
		assertTrue(Thread.holdsLock(proxy));
		String name = (String) arguments[1];
		if (arguments[2] == null) return name.equals("Invented") ? new TestClass("Invented", "B").bytes() : null;

		assertArrayEquals(game.get(name).bytes(), (byte[]) arguments[2], "Mixin must always get the bytes before mixins");
		made.add(name);
		List<Object> results = transformed.get(name);
		Object result = results.size() == 1 ? results.get(0) : results.remove(0);
		if (result instanceof RuntimeException e) throw e;
		return ((TestClass) result).bytes();
	});

	private void start(String... reviewed) {
		plan = new Plan(inventory, Rules.NONE, features, Set.of(reviewed), null);
		gate = new Gate(plan);
	}

	private void decide(String... reviewed) {
		if (gate == null) start(reviewed);

		ClassFiles.Source source = name -> {
			if (name.equals("OnlyForClients")) throw new IllegalStateException("the loader refuses it");

			return game.containsKey(name.replace('/', '.')) ? game.get(name.replace('/', '.')).bytes() : null;
		};
		refused = gate.decide(transformer, source, source, states -> decided = states);
		assertEquals(List.of(), gate.decide(transformer, source, source, states -> fail("decided twice")));
	}

	@Test
	public void handsOutTheClassesItPrepared() {
		feature("Fast", null, "A", "B");
		transformed.put("A", List.of(with("A", "Fast")));
		transformed.put("B", List.of(with("B", "Fast")));
		decide();

		assertEquals(Map.of("Fast", State.ON), decided);
		assertEquals(List.of(), refused);
		assertEquals(List.of("A", "B"), made);
		assertArrayEquals(with("A", "Fast").bytes(), gate.get("A"));
		assertArrayEquals(with("A", "Fast").bytes(), gate.get("A"), "loading a class can fail and be tried again");
		assertNull(gate.get("C"));
	}

	@Test
	public void takesBackAFeatureThatIsIncomplete() {
		feature("Good", null, "A");
		FeatureSwitch bad = feature("Bad", null, "A", "B");
		transformed.put("A", new ArrayList<>(List.of(with("A", "Good", "Bad"), with("A", "Good"))));
		transformed.put("B", List.of(with("B")));
		decide();

		assertEquals(Map.of("Good", State.ON, "Bad", State.OFF), decided);
		assertEquals(PACKAGE + "BadB was not applied to B", bad.choice().reason());
		assertEquals(List.of("A", "B", "A"), made);
		assertArrayEquals(with("A", "Good").bytes(), gate.get("A"));
		assertNull(gate.get("B"), "no feature changes it any more, so the game makes it");
	}

	@Test
	public void noticesAHandlerThatNobodyCalls() {
		FeatureSwitch feature = feature("Fast", null, "A");
		transformed.put("A", List.of(new TestClass("A", "java/lang/Object").method(PUBLIC, "tick").method(PUBLIC, "rare", "A.handler$abc000$mod$onFast").merged(PACKAGE + "FastA", "handler$abc000$mod$onFast")));
		decide();
		assertEquals(PACKAGE + "FastA#onFast was not injected into tick()V of A", feature.choice().reason());
	}

	@Test
	public void blamesEveryFeatureOfAClassThatFails() {
		feature("One", null, "A");
		feature("Two", null, "A", "B");
		feature("Three", null, "B");
		transformed.put("A", List.of(new IllegalStateException("test")));
		transformed.put("B", List.of(with("B", "Three")));
		decide();
		assertEquals(Map.of("One", State.OFF, "Two", State.OFF, "Three", State.ON), decided);
		assertNull(gate.get("A"));
	}

	@Test
	public void switchesOffWithoutTheClass() {
		FeatureSwitch feature = feature("Fast", null, "Missing");
		decide();
		assertEquals("there is no class Missing", feature.choice().reason());
	}

	@Test
	public void asksForAReviewOfForeignHandlers() {
		game.put("Skipped", new TestClass("Skipped", "java/lang/Object").method(PUBLIC, "methods", "A.rare"));
		inventory.mixins.put("mod.AMixin", TestClass.mixin("mod.AMixin", "A", "onRare", "rare"));
		transformed.put("B", List.of(with("B", "Fast")));
		FeatureSwitch feature = feature("Fast", "Skipped", "B");

		decide("Fast mod mod.AMixin#onRare 0000000000000000");
		assertEquals(Map.of("Fast", State.OFF), decided);
		assertEquals("other mods changed methods that it leaves out", feature.choice().reason());
		assertTrue(new Report(plan).hasProblems());
		assertTrue(new Report(plan).summary(1).lines().anyMatch("\t\tFast mod mod.AMixin#onRare 0123456789abcdef <why it is harmless>"::equals));
		assertEquals(List.of(), made);

		features.clear();
		gate = null;
		feature("Fast", "Skipped", "B");
		decide("Fast mod mod.AMixin#onRare 0123456789abcdef");
		assertEquals(Map.of("Fast", State.ON), decided);
		assertEquals("weft-fabric: 1 of 1 features are on, 1 ms used\n\t- Fast: on (default)", new Report(plan).summary(1));
	}

	@Test
	public void doesNotBypassWithoutTheList() {
		FeatureSwitch feature = feature("Fast", "Missing", "A");
		decide();
		assertEquals("there is no class Missing", feature.choice().reason());
	}

	@Test
	public void runsBeforeTheFirstChangedClassIsLoaded() {
		FeatureSwitch feature = feature("Fast", null, "A");
		transformed.put("A", List.of(with("A", "Fast")));
		start();
		assertFalse(gate.isNeededFor(transformer, "B"));
		assertTrue(gate.isNeededFor(transformer, "A"));

		decide();
		assertTrue(feature.isOn());
		assertFalse(gate.isNeededFor(transformer, "A"));
	}

	@Test
	public void givesUpAFeatureWhoseClassAPluginLoads() {
		FeatureSwitch feature = feature("Fast", null, "A");
		start();

		synchronized (transformer) {
			assertFalse(gate.isNeededFor(transformer, "A"));
		}

		assertEquals("a mixin plugin loaded A too early", feature.choice().reason());
	}

	@Test
	public void keepsGoingAfterAnErrorOfOurOwn() {
		game.put("Skipped", new TestClass("Skipped", "java/lang/Object"));
		feature("Fast", "Skipped", "A");
		decide();
		assertEquals(Map.of("Fast", State.OFF), decided);
	}

	private static TestClass broken(TestClass type) {
		type.node.methods.get(0).instructions.insert(new InsnNode(Opcodes.POP));
		return type;
	}

	@Test
	public void goesOnWithoutAllCodeThatTheJvmRefuses() {
		game.put("C", new TestClass("C", "java/lang/Object").method(PUBLIC, "tick").method(PUBLIC, "rare"));
		feature("Good", null, "A");
		feature("Bad", null, "B");
		FeatureSwitch worse = feature("Worse", null, "A", "C");
		transformed.put("A", new ArrayList<>(List.of(with("A", "Good", "Worse"), with("A", "Good"))));
		transformed.put("B", List.of(broken(with("B", "Bad"))));
		transformed.put("C", List.of(broken(with("C", "Worse"))));
		decide();

		assertEquals(List.of("B [Bad]", "C [Worse]"), refused.stream().map(invalid -> invalid.className() + " " + invalid.features().stream().map(feature -> feature.feature.name()).toList()).toList());
		assertEquals(VerifyError.class, refused.get(0).error().getClass());
		assertEquals(Map.of("Good", State.ON, "Bad", State.OFF, "Worse", State.OFF), decided);
		assertEquals("the JVM refuses C with its changes", worse.choice().reason());
		assertEquals(List.of("A", "B", "C", "A"), made);
		assertArrayEquals(with("A", "Good").bytes(), gate.get("A"));
		assertNull(gate.get("B"));
	}

	@Test
	public void checksCodeThatNeedsAClassFromMixin() {
		feature("Bad", null, "A");
		TestClass broken = with("A", "Bad");
		InsnList code = new InsnList();
		code.add(new InsnNode(Opcodes.ACONST_NULL));
		code.add(new TypeInsnNode(Opcodes.CHECKCAST, "Invented"));
		code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "A", "take", "(LB;)V"));
		code.add(new InsnNode(Opcodes.POP));
		broken.node.methods.get(0).instructions.insert(code);
		transformed.put("A", List.of(broken));
		decide();
		assertEquals("A", refused.get(0).className());
	}

	/** Wants every read of the static field A.ticks to become a call of a method of ours, and that there are no writes. */
	private FeatureSwitch context(String name, int reads, String... users) {
		FeatureSwitch ret = feature(name, null);
		for (String user : users) ret.add(new SharedMember(Treatment.CONTEXT, PACKAGE + name + "Shared", new Member("A", "ticks", "I"), true, reads, new Member(name, "ticks", "()I"), 0, null), user);
		return ret;
	}

	/** The class A of the game, with its field. */
	private static TestClass owner(String... calls) {
		TestClass ret = new TestClass("A", "java/lang/Object").method(PUBLIC, "tick", calls);
		ret.node.visitField(Opcodes.ACC_STATIC, "ticks", "I", null, null);
		return ret;
	}

	private static List<String> calls(byte[] bytes) {
		return ModMixin.parse(new ClassReader(bytes)).methods.stream().flatMap(method -> Bypassed.calls(method).stream()).map(call -> call.owner() + '.' + call.name()).toList();
	}

	@Test
	public void changesTheFinalCode() {
		FeatureSwitch feature = context("Context", 3, "A", "B", "C");
		game.put("C", new TestClass("C", "java/lang/Object"));
		transformed.put("A", List.of(owner("get A.ticks", "A.handler$abc000$mod$x").merged("mod.AMixin", "handler$abc000$mod$x", "get A.ticks")));
		transformed.put("B", List.of(new TestClass("B", "java/lang/Object").method(PUBLIC, "tick", "get A.ticks")));
		transformed.put("C", List.of(game.get("C")));
		decide();

		assertEquals(new FeatureSwitch.Choice(State.ON, "default", false), feature.choice());
		assertEquals(List.of("Context.ticks", "A.handler$abc000$mod$x", "Context.ticks"), calls(gate.get("A")));
		assertEquals(List.of("Context.ticks"), calls(gate.get("B")));
		assertNull(gate.get("C"), "there is nothing to change, so the game makes it");
		assertEquals(List.of("CONTEXT of A.ticks in " + PACKAGE + "ContextShared", "\treads: A.tick", "\treads: A.handler$abc000$mod$x of mod.AMixin", "\treads: B.tick"), feature.shared.lines());
	}

	@Test
	public void takesBackAFeatureThatCountsSomethingElse() {
		FeatureSwitch bad = context("Bad", 1, "A", "B"), good = feature("Good", null, "A");
		TestClass both = with("A", "Good");
		both.node.visitField(Opcodes.ACC_STATIC, "ticks", "I", null, null);
		both.method(PUBLIC, "rare", "get A.ticks");
		transformed.put("A", List.of(both));
		transformed.put("B", List.of(new TestClass("B", "java/lang/Object").method(PUBLIC, "tick", "get A.ticks")));
		decide();

		assertEquals("CONTEXT of A.ticks in " + PACKAGE + "BadShared: reads: 2 instead of 1, in A.rare, B.tick", bad.choice().reason());
		assertTrue(good.isOn());
		assertEquals(List.of("A", "B", "A"), made);
		assertArrayEquals(both.bytes(), gate.get("A"));
		assertNull(gate.get("B"));
	}

	@Test
	public void countsAgainInAClassThatIsMadeAgain() {
		FeatureSwitch feature = context("Context", 1, "A", "B"), bad = feature("Bad", null, "B");
		transformed.put("A", List.of(owner("get A.ticks")));
		// what a mixin puts into a constructor looks like code of the game, and here it goes away with its feature
		transformed.put("B", new ArrayList<>(List.of(new TestClass("B", "java/lang/Object").method(PUBLIC, "tick", "get A.ticks"), game.get("B"))));
		decide();

		assertFalse(bad.isOn());
		assertEquals(new FeatureSwitch.Choice(State.ON, "default", false), feature.choice());
		assertEquals(List.of("CONTEXT of A.ticks in " + PACKAGE + "ContextShared", "\treads: A.tick"), feature.shared.lines());
	}

	@Test
	public void namesTheDeclarationOfAMissingMember() {
		FeatureSwitch feature = context("Context", 0, "A");
		transformed.put("A", List.of(game.get("A")));
		decide();
		assertEquals("CONTEXT of A.ticks in " + PACKAGE + "ContextShared: there is no such field", feature.choice().reason());
		assertNull(gate.get("A"));
	}

	@Test
	public void needsTheClassOfTheMemberButNotItsUsers() {
		FeatureSwitch user = context("User", 0, "A", "OnlyForClients", "Missing"), owner = feature("Owner", null);
		owner.add(new SharedMember(Treatment.LOCK, PACKAGE + "Tables", new Member("OnlyForClients", "put", "()V"), false, 0, null, 0, null), "OnlyForClients");
		transformed.put("A", List.of(owner()));
		decide();
		assertEquals(new FeatureSwitch.Choice(State.ON, "default", false), user.choice());
		assertEquals("there is no class OnlyForClients (LOCK of OnlyForClients.put()V in " + PACKAGE + "Tables)", owner.choice().reason());
	}

	@Test
	public void givesUpAFeatureWhoseClassIsThereAlready() {
		FeatureSwitch early = context("Early", 1, "A", "B"), good = feature("Good", null, "A");
		start();
		gate.checkLoaded("B"::equals);
		assertEquals("B was loaded too early (CONTEXT of A.ticks in " + PACKAGE + "EarlyShared)", early.choice().reason());
		assertTrue(good.isOn());
	}

	/** A mixin of B that a plugin adds. It reads the field of A. */
	private void addLateMixin() {
		inventory.mixins.put("mod.LateMixin", TestClass.mixin("mod.LateMixin", "B", "onTick", "tick"));
		inventory.late.put("mod.LateMixin", new TestClass("mod/LateMixin", "java/lang/Object").method(PUBLIC, "onTick", "get A.ticks").bytes());
		transformed.put("A", List.of(owner()));
		transformed.put("B", List.of(new TestClass("B", "java/lang/Object").method(PUBLIC, "tick", "B.handler$abc000$mod$onTick").merged("mod.LateMixin", "handler$abc000$mod$onTick", "get A.ticks")));
	}

	@Test
	public void looksIntoMixinsThatPluginsAdd() {
		FeatureSwitch feature = context("Context", 1, "A");
		addLateMixin();
		decide();
		assertEquals(new FeatureSwitch.Choice(State.ON, "default", false), feature.choice());
		assertEquals(List.of("B.handler$abc000$mod$onTick", "Context.ticks"), calls(gate.get("B")));
	}

	@Test
	public void givesUpAFeatureIfTheTargetOfALateMixinIsThereAlready() {
		FeatureSwitch feature = context("Context", 1, "A");
		start();
		assertFalse(gate.isNeededFor(transformer, "B"), "nobody knows yet that B will use the field");
		addLateMixin();
		decide();
		assertEquals("B was loaded too early (CONTEXT of A.ticks in " + PACKAGE + "ContextShared)", feature.choice().reason());
	}

	@Test
	public void namesTheDeclarationIfTheJvmRefusesTheCode() {
		FeatureSwitch bad = feature("Bad", null), good = context("Good", 1, "A");
		bad.add(new SharedMember(Treatment.CHECK, PACKAGE + "BadShared", new Member("A", "depth", "I"), false, 1, new Member("Bad", "check", "(LA;)V"), 0, null), "A");

		// like classes inside of a method: the field is set before the constructor calls super(), and nobody else may see the object yet
		TestClass early = owner("get A.ticks");
		early.node.visitField(PUBLIC, "depth", "I", null, null);
		MethodVisitor constructor = early.node.visitMethod(PUBLIC, "<init>", "()V", null, null);
		constructor.visitVarInsn(Opcodes.ALOAD, 0);
		constructor.visitInsn(Opcodes.ICONST_1);
		constructor.visitFieldInsn(Opcodes.PUTFIELD, "A", "depth", "I");
		constructor.visitVarInsn(Opcodes.ALOAD, 0);
		constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
		constructor.visitInsn(Opcodes.RETURN);
		transformed.put("A", List.of(early));
		decide();

		// both changed the class, so it is not clear whose fault it is
		String refuses = "the JVM refuses A with its changes (";
		assertEquals(refuses + "CHECK of A.depth in " + PACKAGE + "BadShared)", bad.choice().reason());
		assertEquals(refuses + "CONTEXT of A.ticks in " + PACKAGE + "GoodShared)", good.choice().reason());
		assertNull(gate.get("A"));
	}

	static ClassLoader loader(Map<String, byte[]> classes) {
		return new ClassLoader(null) {
			@Override
			protected Class<?> findClass(String name) throws ClassNotFoundException {
				if (!classes.containsKey(name)) throw new ClassNotFoundException(name);

				return defineClass(name, classes.get(name), 0, classes.get(name).length);
			}
		};
	}
}
