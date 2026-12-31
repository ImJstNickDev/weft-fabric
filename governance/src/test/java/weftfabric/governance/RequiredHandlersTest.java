/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

public class RequiredHandlersTest {
	private final Inventory inventory = new Inventory(List.of());

	private RequiredHandlers required(String handler) {
		inventory.mixins.put("mod.BlockMixin", TestClass.mixin("mod.BlockMixin", "Block", "mod_onTick", "tick"));
		return new RequiredHandlers(List.of("mod mod.BlockMixin " + handler, "absent absent.Mixin onTick"), List.of("mod"), inventory);
	}

	@Test
	public void acceptsAHandlerThatIsCalled() {
		RequiredHandlers required = required("mod_onTick");
		assertEquals(List.of(), required.problems);
		assertEquals(List.of(), required.check("Block", new TestClass("Block", "java/lang/Object").method(Opcodes.ACC_PUBLIC, "tick", "Block.handler$abc000$mod$onTick").merged("mod.BlockMixin", "handler$abc000$mod$onTick").bytes()));
		assertEquals(List.of(), required.check("Other", null));
	}

	@Test
	public void noticesAHandlerThatIsNotThere() {
		assertEquals(List.of("mod.BlockMixin#mod_onTick was not applied to Block"), required("mod_onTick").check("Block", new TestClass("Block", "java/lang/Object").bytes()));
		assertEquals(List.of("mod.BlockMixin#renamed does not exist in the installed version of mod"), required("renamed").problems);
	}
}
