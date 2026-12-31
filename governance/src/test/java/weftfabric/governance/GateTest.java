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
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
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
		FeatureSwitch ret = new FeatureSwitch(new FeatureList.Feature(name, true, "", mixins, skips, null, null), new FeatureSwitch.Choice(State.ON, "default", false));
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

	private void decide(String... reviewed) {
		plan = new Plan(inventory, Rules.NONE, features, Set.of(reviewed), null);
		gate = new Gate(plan);
		ClassFiles.Source source = name -> game.containsKey(name.replace('/', '.')) ? game.get(name.replace('/', '.')).bytes() : null;
		refused = gate.decide(transformer, source, source, states -> decided = states);
		assertEquals(List.of(), gate.decide(transformer, source, source, states -> fail("decided twice")));
	}

	@Test
	public void handsOutPreparedClassesOnce() {
		feature("Fast", null, "A", "B");
		transformed.put("A", List.of(with("A", "Fast")));
		transformed.put("B", List.of(with("B", "Fast")));
		decide();

		assertEquals(Map.of("Fast", State.ON), decided);
		assertEquals(List.of(), refused);
		assertEquals(List.of("A", "B"), made);
		assertArrayEquals(with("A", "Fast").bytes(), gate.take("A"));
		assertNull(gate.take("A"));
		assertNull(gate.take("C"));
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
		assertArrayEquals(with("A", "Good").bytes(), gate.take("A"));
		assertNull(gate.take("B"), "no feature changes it any more, so the game makes it");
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
		assertNull(gate.take("A"));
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
		gate = new Gate(new Plan(inventory, Rules.NONE, features, Set.of(), null));
		assertFalse(gate.isNeededFor(transformer, "B"));
		assertTrue(gate.isNeededFor(transformer, "A"));

		decide();
		assertTrue(feature.isOn());
		assertFalse(gate.isNeededFor(transformer, "A"));
	}

	@Test
	public void givesUpAFeatureWhoseClassAPluginLoads() {
		FeatureSwitch feature = feature("Fast", null, "A");
		gate = new Gate(new Plan(inventory, Rules.NONE, features, Set.of(), null));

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
		assertArrayEquals(with("A", "Good").bytes(), gate.take("A"));
		assertNull(gate.take("B"));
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
