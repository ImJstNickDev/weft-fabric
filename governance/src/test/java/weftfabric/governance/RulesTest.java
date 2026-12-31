/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

public class RulesTest {
	private static final String SAMPLE = SampleMixin.class.getName();
	private static final MixinConfigFile CONFIG = new MixinConfigFile("mod", "mod.mixins.json", "weftfabric.governance", null, true, 1000, 1, null, List.of("SampleMixin"));

	@TempDir
	Path folder;

	private static Rules leaveOut(String kind, String name) {
		return Rules.parse("[leave-out]\n" + kind + " = [\"" + name + "\"]");
	}

	private static ClassNode sample() throws IOException {
		return ModMixin.parse(new ClassReader(InventoryTest.sample()));
	}

	private static ModMixin inventoried() throws IOException {
		return ModMixin.read(CONFIG, Map.of(), sample());
	}

	/** What Mixin gets must be what we base our decisions on. */
	private static void assertSameEffect(ModMixin expected, ClassNode changed) {
		ModMixin actual = ModMixin.read(CONFIG, Map.of(), changed);
		assertEquals(expected.toString(), actual.toString());
	}

	@Test
	public void writesAFileThatChangesNothingAndKeepsItAfterwards() throws IOException {
		Path file = folder.resolve("config/rules.toml");
		assertEquals(Rules.NONE, Rules.read(file));
		assertEquals(Rules.NONE, Rules.read(file));

		String text = Files.readString(file);
		assertTrue(text.startsWith("# Rules of weft-fabric"));
		assertEquals(new Rules(Map.of("example-feature", "off"), List.of(), List.of(), List.of(), Map.of("com.example.mixin.WorldMixin", 900)), Rules.parse(text.replace("# example-feature", "example-feature").replace("# \"com", "\"com")));

		Files.writeString(file, "[features]\na = \"verify\"\n");
		assertEquals(Map.of("a", "verify"), Rules.read(file).features());
		assertEquals("[features]\na = \"verify\"\n", Files.readString(file));
	}

	@Test
	public void hasNoRulesIfTheFileCannotBeCreated() throws IOException {
		Files.createFile(folder.resolve("config"));
		assertEquals(Rules.NONE, Rules.read(folder.resolve("config/rules.toml")));
	}

	@Test
	public void refusesWhatItDoesNotKnow() throws IOException {
		for (String text : List.of("[feature]\na = \"on\"", "[features]\na = 1", "[leave-out]\nmixin = [\"a\"]", "[leave-out]\nmixins = \"a\"", "[priority]\na = \"900\"")) {
			assertThrows(IllegalArgumentException.class, () -> Rules.parse(text), text);
		}

		Path file = folder.resolve("rules.toml");
		Files.writeString(file, "\n\nbroken");
		assertTrue(assertThrows(IllegalArgumentException.class, () -> Rules.read(file)).getMessage().startsWith(file + ", line 3: "));
		Files.write(file, new byte[]{'#', (byte) 0xE8});
		assertEquals(file + " is not in UTF-8", assertThrows(IllegalArgumentException.class, () -> Rules.read(file)).getMessage());
	}

	@Test
	public void leavesOutConfigsAndMixins() throws IOException {
		assertNull(leaveOut("configs", "mod.mixins.json").apply(inventoried()));

		Rules rules = leaveOut("mixins", SAMPLE);
		assertNull(rules.apply(inventoried()));
		ClassNode node = sample();
		rules.apply(node);
		assertEquals(List.of(), ModMixin.read(CONFIG, Map.of(), node).targets());
	}

	@Test
	public void leavesOutHandlers() throws IOException {
		for (String handler : List.of("onTick", "slower", "grow")) {
			Rules rules = leaveOut("handlers", SAMPLE + '#' + handler);
			ClassNode node = sample();
			rules.apply(node);
			assertTrue(node.methods.stream().noneMatch(method -> method.name.equals(handler)));
			assertSameEffect(rules.apply(inventoried()), node);
		}
	}

	@Test
	public void keepsTheCodeOfAHandlerThatOthersCall() throws IOException {
		ClassNode node = sample();
		node.methods.stream().filter(method -> method.name.equals("run")).findFirst().orElseThrow().instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, node.name, "slower", "(I)I", false));
		leaveOut("handlers", SAMPLE + "#slower").apply(node);

		ModMixin.Change left = ModMixin.read(CONFIG, Map.of(), node).changes().stream().filter(change -> change.name().equals("slower")).findFirst().orElseThrow();
		assertNull(left.annotation());
	}

	@Test
	public void changesPriorities() throws IOException {
		Rules rules = Rules.parse("[priority]\n\"" + SAMPLE + "\" = 5");
		ClassNode node = sample();
		rules.apply(node);
		assertEquals(5, rules.apply(inventoried()).priority());
		assertSameEffect(rules.apply(inventoried()), node);
	}

	@Test
	public void leavesOtherMixinsAlone() throws IOException {
		Rules rules = new Rules(Map.of(), List.of("other.mixins.json"), List.of("other.Mixin"), List.of("other.Mixin#onTick", SAMPLE + "2#onTick"), Map.of("other.Mixin", 1));
		ClassNode node = sample();
		rules.apply(node);
		assertEquals(inventoried(), rules.apply(inventoried()));
		assertSameEffect(inventoried(), node);
	}

	@Test
	public void saysWhichRulesMatch() throws IOException {
		Inventory inventory = new Inventory(List.of());
		inventory.configs.add(CONFIG);
		inventory.mixins.put(SAMPLE, inventoried());

		Rules good = new Rules(Map.of("known", "on"), List.of("mod.mixins.json"), List.of(SAMPLE), List.of(SAMPLE + "#onTick"), Map.of(SAMPLE, 1));
		assertEquals(List.of("leave out config mod.mixins.json", "leave out mixin " + SAMPLE, "leave out handler " + SAMPLE + "#onTick", "priority of " + SAMPLE + " = 1"), List.copyOf(good.matches(inventory, List.of("known")).keySet()));
		assertFalse(good.matches(inventory, List.of("known")).containsValue(false));

		Rules bad = new Rules(Map.of("unknown", "on"), List.of("no.json"), List.of("no.Mixin"), List.of(SAMPLE + "#no", "no.Mixin#onTick", "no"), Map.of("no.Mixin", 1));
		assertEquals(List.of(false, false, false, false, false, false, false), List.copyOf(bad.matches(inventory, List.of("known")).values()));
	}
}
