/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

/** A method or field of one class. The owner is written with slashes, as in bytecode. */
record Member(String owner, String name, String desc) {
	@Override
	public String toString() {
		return owner.replace('/', '.') + '.' + name + desc;
	}
}
