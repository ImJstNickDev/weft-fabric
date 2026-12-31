/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import weftfabric.launch.Features;
import weftfabric.launch.Features.State;
import weftfabric.launch.LaunchHooks;
import weftfabric.testgame.Block;
import weftfabric.testgame.Log;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.FabricLauncher;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;

/** Goes through a whole start with the real Mixin, but with a game that has one class. */
public class GovernanceTest {
	private static final ClassLoader TESTS = GovernanceTest.class.getClassLoader();
	private static ClassFiles.Source classes;

	@TempDir
	Path server;

	private static byte[] read(String className) throws IOException {
		try (InputStream input = TESTS.getResourceAsStream(className.replace('.', '/') + ".class")) {
			return input == null ? null : input.readAllBytes();
		}
	}

	/** Lets Mixin see only these classes. It can be started once, so tests share it. */
	static void startMixin(ClassFiles.Source source) throws ReflectiveOperationException {
		classes = source;
		if (FabricLauncherBase.getLauncher() != null) return;

		Object launcher = Proxy.newProxyInstance(TESTS, new Class<?>[]{FabricLauncher.class}, (proxy, method, arguments) -> answer(method.getName(), arguments));

		for (var value : Map.of("launcher", launcher, "properties", new HashMap<>()).entrySet()) {
			Field field = FabricLauncherBase.class.getDeclaredField(value.getKey());
			field.setAccessible(true);
			field.set(null, value.getValue());
		}

		MixinBootstrap.init();
	}

	private static Object answer(String method, Object[] arguments) throws IOException {
		return switch (method) {
		case "getClassByteArray" -> classes.read((String) arguments[0]);
		case "getResourceAsStream" -> TESTS.getResourceAsStream((String) arguments[0]);
		case "getTargetClassLoader" -> TESTS;
		case "getEnvironmentType" -> EnvType.SERVER;
		case "isClassLoaded", "isDevelopment" -> false;
		default -> throw new UnsupportedOperationException(method);
		};
	}

	private static Path root(String resource) throws Exception {
		Path file = Path.of(new URI(TESTS.getResource(resource).toString()));
		return Path.of(file.toString().substring(0, file.toString().length() - resource.length()));
	}

	@Test
	public void startsTheGameWithTheFeaturesThatWork() throws Exception {
		Files.createDirectories(server.resolve("config/weft-fabric"));
		Files.writeString(server.resolve("config/weft-fabric/rules.toml"), """
				[features]
				unwanted = "off"
				[leave-out]
				handlers = ["weftfabric.testmod.ForeignMixin#leftOut"]
				""");

		startMixin(GovernanceTest::read);
		Governance governance = (Governance) LaunchHooks.get();
		List<Path> roots = List.of(root("weftfabric/testgame/Block.class"), root("testmod.mixins.json"));
		governance.start(server, server, List.of(), List.of(new ModFiles("weft-fabric", "1.0", roots, List.of(LaunchHooks.RUNTIME_MIXINS)), new ModFiles("testmod", "1.0", roots, List.of("testmod.mixins.json"))));

		for (String config : List.of(LaunchHooks.RUNTIME_MIXINS, "testmod.mixins.json")) {
			assertTrue(governance.acceptMixinConfig(null, config));
			Mixins.addConfiguration(config);
		}

		governance.afterMixinConfigs(null);
		Method finish = FabricLauncherBase.class.getDeclaredMethod("finishMixinBootstrapping");
		finish.setAccessible(true);
		finish.invoke(null);
		IMixinTransformer transformer = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();

		ClassLoader game = new ClassLoader(TESTS) {
			@Override
			protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
				if (!name.equals(Block.class.getName())) return super.loadClass(name, resolve);

				synchronized (this) {
					Class<?> loaded = findLoadedClass(name);
					if (loaded != null) return loaded;

					try {
						byte[] bytes = governance.applyMixins(transformer, name, read(name));
						return defineClass(name, bytes, 0, bytes.length);
					} catch (IOException e) {
						throw new ClassNotFoundException(name, e);
					}
				}
			}
		};

		governance.beforeGame(game);
		((Runnable) game.loadClass(Block.class.getName()).getDeclaredConstructor().newInstance()).run();
		assertEquals(List.of("good", "run", "foreign", "hidden"), Log.LINES);
		assertEquals(Map.of("good", State.ON, "unwanted", State.OFF, "bypassing", State.OFF, "incomplete", State.OFF), Features.all());

		String report = Files.readString(server.resolve("weft-fabric/features.txt"));
		assertTrue(report.contains("weftfabric.runtime.mixin.ForgottenMixin belongs to no feature, so it is not applied"), report);
		assertTrue(report.contains("bypassing: off, other mods changed methods that it leaves out"), report);
		assertTrue(report.contains("incomplete: off, weftfabric.runtime.mixin.IncompleteMixin#lost was not injected into missing of weftfabric.testgame.Block"), report);
		assertTrue(Files.readString(server.resolve("weft-fabric/mixins.txt")).contains("ForeignMixin"));
	}
}
