/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.crowds;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.phys.AABB;

/** The crowd of one section, which exists only as long as there are enough members and somebody asks who touches him. */
public final class Crowds<T> {
	private static final String FEATURE = "crowds";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private final ClassInstanceMultiMap<T> section;
	private @Nullable Crowd<T> crowd;

	public Crowds(ClassInstanceMultiMap<T> section) {
		this.section = section;
	}

	public void added(T member) {
		if (crowd != null) crowd.add(member);
	}

	public void removed(T member) {
		if (crowd == null || crowd.remove(member) && !crowd.isSmall()) return;
		crowd.end();
		crowd = null;
	}

	/**
	 * Everybody who touches the box, in the order of the section, and perhaps some others. The caller asks each of them if they do.
	 *
	 * @param all everybody whom the caller would ask
	 */
	public Iterator<T> near(AABB box, Iterator<T> all) {
		if (crowd == null) crowd = Crowd.of(section, section.size());
		if (crowd == null) return all;
		if (VERIFY == null) return crowd.near(box);

		compare(box);
		return all;
	}

	private void compare(AABB box) {
		List<T> expected = new ArrayList<>(), found = new ArrayList<>();

		for (T member : section) {
			if (((Crowd.Member) member).weft$box().intersects(box)) expected.add(member);
		}

		crowd.near(box).forEachRemaining(member -> {
			if (((Crowd.Member) member).weft$box().intersects(box)) found.add(member);
		});
		VERIFY.compare(true, expected.equals(found), () -> box + " touches " + expected + " and not " + found);
	}
}
