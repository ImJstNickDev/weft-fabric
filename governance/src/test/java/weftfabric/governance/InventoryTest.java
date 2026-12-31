/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

public class InventoryTest {
	private static final String CLASS_FILE = SampleMixin.class.getName().replace('.', '/') + ".class";

	@TempDir
	Path mod;

	static byte[] sample() throws IOException {
		try (InputStream input = InventoryTest.class.getClassLoader().getResourceAsStream(CLASS_FILE)) {
			return input.readAllBytes();
		}
	}

	private Inventory read(String config) throws IOException {
		Files.createDirectories(mod.resolve(CLASS_FILE).getParent());
		Files.write(mod.resolve(CLASS_FILE), sample());
		Files.writeString(mod.resolve("mod.mixins.json"), config);
		Files.writeString(mod.resolve("mod.refmap.json"), """
				{"mappings": {"weftfabric/governance/SampleMixin": {
					"tick": "Lgame/Block;method_1(I)V",
					"name": "field_1:Ljava/lang/String;",
					"Lgame/Block;grow()V": "Lgame/Block;method_2()V"
				}}}""");
		return new Inventory(List.of(new ModFiles("mod", "1.0", List.of(mod), List.of("mod.mixins.json"))));
	}

	@Test
	public void listsWhatAMixinDoes() throws IOException {
		Inventory inventory = read("""
				{
					// Mixin allows comments
					"required": true, "package": "weftfabric.governance", "plugin": "example.Plugin", "refmap": "mod.refmap.json",
					"mixins": [], "client": ["ClientMixin"], "server": ["SampleMixin", "Missing"], "injectors": {"defaultRequire": 1}
				}""");

		String text = inventory.text();
		assertEquals("""

				mod mod, config mod.mixins.json, required, injectors require 1, plugin example.Plugin
					weftfabric.governance.SampleMixin -> game.Block, game.Block$Part (class, priority 1200)
						adds interface java.lang.Runnable
						adds field ticks J
						@Accessor("field_1:Ljava/lang/String;") getName()Ljava/lang/String; [#]
						@Inject(method = {"Lgame/Block;method_1(I)V", "update()V"}, at = @At(value = "INVOKE", target = "Lgame/Block;method_2()V", ordinal = 1), slice = @Slice(from = @At("HEAD")), cancellable = true, require = 1) onTick(ILorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V [#]
						@ModifyConstant(method = "Lgame/Block;method_1(I)V", constant = @Constant(intValue = 5)) slower(I)I [#]
						@Overwrite grow()V [#]
						adds count(I)V [#]
						adds run()V [#]
				""".replace("[#]", "[0123456789abcdef]"), text.substring(text.indexOf("\n\n") + 1).replaceAll("\\[[0-9a-f]{16}]", "[0123456789abcdef]"));
		assertEquals(List.of("mod mod.mixins.json: no mixin class weftfabric.governance.Missing"), inventory.problems);
	}

	/** Mixin's own reader accepts all of this. */
	@Test
	public void readsConfigsLikeMixin() throws IOException {
		Inventory inventory = read("""
				{"required": "true", "package": "weftfabric.governance.", "plugin": null, "refmap": null, "mixinPriority": "900", "injectors": null, "mixins": ["SampleMixin", null], "server": null}""");
		assertEquals(List.of(), inventory.problems);
		assertEquals(List.of(new MixinConfigFile("mod", "mod.mixins.json", "weftfabric.governance", null, true, 900, 0, null, List.of("SampleMixin"))), inventory.configs);
	}

	/** Libraries put their own annotations next to those of Mixin, and they say where a handler goes and what it gets. */
	@Test
	public void countsEveryAnnotationOfAHandler() throws IOException {
		ModMixin.Change original = handler(method -> { });
		ModMixin.Change expression = handler(method -> method.visitAnnotation("Llibrary/Expression;", false).visit("value", "a > 5"));
		ModMixin.Change local = handler(method -> method.visitParameterAnnotation(0, "Llibrary/Local;", false).visit("ordinal", 1));
		assertEquals(original.annotation() + " @Expression(\"a > 5\")", expression.annotation());
		assertEquals(3, Set.of(original.hash(), expression.hash(), local.hash()).size());
	}

	private static ModMixin.Change handler(Consumer<MethodNode> change) throws IOException {
		ClassNode node = ModMixin.parse(new ClassReader(sample()));
		change.accept(node.methods.stream().filter(method -> method.name.equals("slower")).findFirst().orElseThrow());
		return ModMixin.read(MixinConfigFile.UNKNOWN, Map.of(), node).changes().stream().filter(next -> next.name().equals("slower")).findFirst().orElseThrow();
	}

	/** Mixin reads classes with debug information. */
	@Test
	public void readsLateMixinsLikeAllOthers() throws IOException {
		String config = """
				{"package": "weftfabric.governance", "refmap": "mod.refmap.json", "mixins": [%s]}""";
		Inventory early = read(config.formatted("\"SampleMixin\"")), late = read(config.formatted(""));
		assertFalse(late.isChanged());

		ClassNode node = new ClassNode();
		new ClassReader(sample()).accept(node, 0);
		node.methods.removeIf(method -> method.name.equals("onlyForClients")); // the loader did that before
		assertTrue(late.addLate(node));
		assertTrue(late.isChanged());
		assertEquals(early.text(), late.text());
		assertFalse(late.addLate(new TestClass("NoMixin", "java/lang/Object").node));
	}

	@Test
	public void goesOnAfterABrokenConfig() throws IOException {
		Inventory inventory = read("{\"package\": 1");
		assertEquals(1, inventory.problems.size());
		assertEquals(List.of(), inventory.configs);
	}
}
