/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blackbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

class PassTest {
	private final Pass pass = new Pass(1);

	@Test
	void aWaitIsForTheChunkThatWasRequestedJustBefore() {
		pass.requests(null, null, null);
		pass.waitsForChunk(() -> {
			Pass.ChunkRequest first = pass.awaited;
			assertNotNull(first);
			pass.requests(null, null, null);
			assertSame(first, pass.awaited);
			pass.waitsForChunk(() -> assertNotSame(first, pass.awaited));
			assertSame(first, pass.awaited);
		});
		assertNull(pass.awaited);
	}

	@Test
	void aWaitWithoutARequestNamesNoChunk() {
		pass.requests(null, null, null);
		pass.waitsForChunk(() -> { });
		pass.waitsForChunk(() -> assertNull(pass.awaited));

		pass.requests(null, null, null);
		pass.enters("save", null);
		pass.waitsForChunk(() -> assertNull(pass.awaited));
	}

	/** As vanilla numbers them: the reward of an advancement that a command of the first function grants is two deeper. */
	@Test
	void aFunctionThatHasEndedIsNotAmongTheCallers() {
		ResourceLocation outer = ResourceLocation.withDefaultNamespace("outer");
		ResourceLocation reward = ResourceLocation.withDefaultNamespace("reward");
		pass.calls(outer, 0);
		pass.calls(ResourceLocation.withDefaultNamespace("ended"), 1);
		pass.runs("say hello", 2);
		pass.runs("advancement grant", 1);
		pass.calls(reward, 2);

		assertEquals(3, pass.depth);
		assertEquals(Arrays.asList(outer, null, reward), Arrays.asList(pass.functions).subList(0, 3));
	}

	@Test
	void functionsMayCallEachOtherVeryDeeply() {
		for (int depth = 0; depth < 1000; depth++) pass.calls(null, depth);
		pass.runs("say hello", 2000);
		assertEquals(2000, pass.depth);
	}

	@Test
	void aNewStepForgetsTheOneBefore() {
		pass.ticks(null, "a block");
		pass.calls(null, 0);
		pass.runs("say hello", 1);
		assertEquals("a block", pass.block);
		assertEquals("say hello", pass.command);
		assertEquals(1, pass.depth);

		pass.enters("connection", null);
		assertNull(pass.block);
		assertNull(pass.command);
		assertEquals(0, pass.depth);
	}
}
