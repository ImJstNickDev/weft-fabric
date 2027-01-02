/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import weftfabric.launch.SharedState;

/**
 * One field or method that a feature wants changed in the final code.
 *
 * @param declaredIn the class with the annotation, with dots
 * @param member with the names of the running game
 * @param count how many reads, writes or questions there have to be, for a lock how many methods of mods inside
 * @param call our method, null for a lock
 * @param writes the same as {@code count} for the writes of CONTEXT
 * @param write our method for them, null if there must be none
 */
record SharedMember(Treatment treatment, String declaredIn, Member member, boolean isStatic, int count, Member call, int writes, Member write) {
	/** The annotations of {@link SharedState}. */
	enum Treatment { LOCK, CONTEXT, THREAD, REPLACE, CHECK }

	boolean isField() {
		return !member.desc().startsWith("(");
	}

	/** Names the declaration in the log, so that somebody can find it. */
	@Override
	public String toString() {
		String name = isField() ? member.owner().replace('/', '.') + '.' + member.name() : member.toString();
		return treatment + " of " + name + " in " + declaredIn;
	}
}
