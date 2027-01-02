/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

public class HandlerSelectorTest {
	private static boolean finds(String method) {
		return ModMixin.Selector.of("@weft:handler(handler some-mod tick)", Map.of()).matches(new Member("Owner", method, "()V"));
	}

	@Test
	public void findsOnlyTheHandlerOfThatMod() {
		assertTrue(finds("handler$abc000$some-mod$tick"));
		assertFalse(finds("handler$abc000$other-mod$tick"));
		assertFalse(finds("handler$abc000$some-mod$tick$1"), "another handler of the same name");
		assertFalse(finds("handler$abc000$some-mod$afterTick"));
		assertFalse(finds("wrapWithCondition$abc000$some-mod$tick"));
		assertFalse(finds("tick"));
	}
}
