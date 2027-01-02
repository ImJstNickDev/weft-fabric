/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Something that somebody has to read: a field that a turn can change, or a method where reading the code of others is not enough. */
final class Finding {
	/** Class and field as people know them. A method has brackets behind its name. */
	final String type;
	final String member;
	/** What it is, and what else is known about it. */
	final Set<String> kinds = new TreeSet<>();
	/** The code that has to be read. */
	final Set<MethodInfo> code = new LinkedHashSet<>();
	/** The fields that hold the changed objects, where that matters. */
	final Set<String> holders = new TreeSet<>();
	/** One way from a turn to this. */
	List<MethodInfo> path = List.of();

	Finding(String type, String member) {
		this.type = type;
		this.member = member;
	}

	@Override
	public String toString() {
		return type + " " + member;
	}
}
