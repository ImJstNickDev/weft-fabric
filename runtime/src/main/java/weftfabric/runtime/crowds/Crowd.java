/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.crowds;

import java.util.Arrays;
import java.util.Iterator;
import java.util.NoSuchElementException;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.AABB;

/**
 * Roughly the boxes of all members of one section, side by side in memory and in the order in which the members came. Each mob asks in
 * every tick who touches it. In a farm a hundred others stand in its section, and to visit them all takes longer than the rest.
 *
 * <p>It belongs to its section, so to the area of that section.
 */
public final class Crowd<T> {
	/** With fewer members it is as fast to visit them. */
	static final int FEWEST = 12;
	private static final int SIDES = 6;

	/** Implemented by whoever can be a member. */
	public interface Member {
		/** @param place the number of its box */
		void weft$join(@Nullable Crowd<?> crowd, int place);

		@Nullable Crowd<?> weft$crowd();

		int weft$placeInCrowd();

		AABB weft$box();
	}

	/** Null where somebody has left. */
	private Object[] members = new Object[2 * FEWEST];
	private int[] boxes = new int[SIDES * members.length];
	private int size, present;

	/** Makes one if it is worth it. The members must not be in a crowd yet. */
	static <T> @Nullable Crowd<T> of(Iterable<T> members, int count) {
		if (count < FEWEST) return null;
		Crowd<T> ret = new Crowd<>();
		for (T member : members) ret.add(member);
		return ret;
	}

	void add(T member) {
		if (size == members.length) makeRoom();
		members[size] = member;
		((Member) member).weft$join(this, size);
		moved(size, ((Member) member).weft$box());
		size++;
		present++;
	}

	/** Returns false if it is not in here. */
	boolean remove(T member) {
		Member leaving = (Member) member;
		if (leaving.weft$crowd() != this) return false;

		members[leaving.weft$placeInCrowd()] = null;
		leaving.weft$join(null, 0);
		present--;
		return true;
	}

	/** So few are left that it is not worth it any more. A little less than {@link #FEWEST}, or it would come and go all the time. */
	boolean isSmall() {
		return present < FEWEST / 2;
	}

	void end() {
		for (int place = 0; place < size; place++) {
			if (members[place] instanceof Member member && member.weft$crowd() == this) member.weft$join(null, 0);
		}
	}

	/** The order stays. */
	private void makeRoom() {
		Object[] old = members;
		if (present > old.length / 2) members = new Object[2 * old.length];
		int[] oldBoxes = boxes;
		boxes = new int[SIDES * members.length];
		int count = size;
		size = 0;

		for (int place = 0; place < count; place++) {
			Object member = old[place];
			if (member == null || ((Member) member).weft$crowd() != this) continue;
			members[size] = member;
			System.arraycopy(oldBoxes, SIDES * place, boxes, SIDES * size, SIDES);
			((Member) member).weft$join(this, size++);
		}

		Arrays.fill(members, size, members.length, null);
	}

	/** Called for every new box of a member. */
	public void moved(int place, AABB box) {
		int[] to = boxes;
		int at = SIDES * place;
		to[at] = rough(box.minX);
		to[at + 1] = rough(box.minY);
		to[at + 2] = rough(box.minZ);
		to[at + 3] = rough(box.maxX);
		to[at + 4] = rough(box.maxY);
		to[at + 5] = rough(box.maxZ);
	}

	/** Of two numbers the smaller one never becomes the bigger one. The whole world fits in. */
	private static int rough(double position) {
		return (int) (position * 64);
	}

	/**
	 * Everybody whose box touches this one (see {@link AABB#intersects(AABB)}), and perhaps some whose box is very close to it.
	 * Nobody may come or leave meanwhile.
	 */
	public Iterator<T> near(AABB box) {
		return new Near(box);
	}

	private final class Near implements Iterator<T> {
		private final int minX, minY, minZ, maxX, maxY, maxZ;
		private int next;

		private Near(AABB box) {
			minX = rough(box.minX);
			minY = rough(box.minY);
			minZ = rough(box.minZ);
			maxX = rough(box.maxX);
			maxY = rough(box.maxY);
			maxZ = rough(box.maxZ);
			next = find(0);
		}

		/** One question for all six sides, because the processor cannot guess the answers: one of them is negative if a side is too far away. */
		private int find(int from) {
			int[] all = boxes;
			int place = from;

			for (int at = SIDES * from; place < size; place++, at += SIDES) {
				int room = maxX - all[at] | maxY - all[at + 1] | maxZ - all[at + 2] | all[at + 3] - minX | all[at + 4] - minY | all[at + 5] - minZ;
				if (room >= 0 && members[place] != null) break;
			}

			return place;
		}

		@Override
		public boolean hasNext() {
			return next < size;
		}

		@SuppressWarnings("unchecked")
		@Override
		public T next() {
			if (!hasNext()) throw new NoSuchElementException();
			T ret = (T) members[next];
			next = find(next + 1);
			return ret;
		}
	}
}
