/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.puzzlesquiet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

public class KnownListenersTest {
	private static final Map<String, KnownListeners.Mod> READ = Map.of(KnownListenersTest.class.getName(), new KnownListeners.Mod("mod", "1.0"));
	private final Object lambda = (Runnable) () -> { };
	private final Object reference = (Runnable) KnownListenersTest::new;

	private static boolean areKnown(String installed, Object... listeners) {
		return new KnownListeners(READ, Map.of("mod", installed)::get).areAll(listeners);
	}

	@Test
	public void knowsListenersByTheClassThatRegistersThem() {
		assertTrue(areKnown("1.0", lambda, reference));
		assertTrue(areKnown("1.0"));
	}

	@Test
	public void oneStrangerIsEnough() {
		assertFalse(areKnown("1.0", lambda, Function.identity()));
	}

	@Test
	public void anotherVersionIsAStranger() {
		assertFalse(areKnown("1.1", lambda));
	}
}
