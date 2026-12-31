/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.criteria;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.jetbrains.annotations.Nullable;

import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

/**
 * The open criteria of one player for one trigger, in the order of the HashSet that vanilla uses.
 *
 * <p>Data packs add hundreds or thousands of criteria that are asked on every tick. Here a criterion is only handed to
 * the vanilla loop if it can be met: those that wait for another advancement are left out until one of these changes,
 * and a condition that many criteria share is evaluated once.
 */
public final class PlayerListeners extends HashSet<CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>> {
	private static final String FEATURE = "player-criteria";
	public static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	private static final long NEVER = -1;
	private static final byte MET = 1, NOT_MET = 2;

	/** A criterion with the numbers of its conditions in {@link #conditions}, or null if it has to be asked every time. */
	private record Candidate(CriterionTrigger.Listener<PlayerTrigger.TriggerInstance> listener, int @Nullable [] conditions) { }

	private final PlayerAdvancements owner;
	private final ProgressWatch watch;
	private final Set<ResourceLocation> watched = new HashSet<>();
	private final List<CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>> added = new ArrayList<>();
	/** Everything except the waiting ones, in the order of this set. */
	private Candidate[] candidates = new Candidate[0];
	private LootItemCondition[] conditions = new LootItemCondition[0];
	private byte[] answers = new byte[0];
	private boolean modified = true;
	private long seenRestarts = NEVER;
	/** The state of {@link #watch} in which no waiting criterion was met. */
	private long unmetSince = NEVER;
	/** Only for verify mode: what would have been asked. */
	private @Nullable Set<Object> asked;

	public PlayerListeners(PlayerAdvancements owner) {
		this.owner = owner;
		this.watch = ((ProgressWatch.Owner) owner).weft$watch();
	}

	/** The criteria to ask now. Called once per trigger, before the first one is asked. */
	public Iterator<CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>> toAsk(ServerPlayer player, LootContext context) {
		MinecraftServer server = player.level().getServer();
		if (modified || seenRestarts != watch.restarts()) refresh(server);

		boolean askWaiting = unmetSince != watch.changes();
		unmetSince = watch.changes();
		asked = null;
		if (askWaiting) return super.iterator();

		List<CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>> possible = possible(context);
		if (VERIFY == null) return possible.iterator();

		VERIFY.countComparison();
		asked = Collections.newSetFromMap(new IdentityHashMap<>());
		asked.addAll(possible);
		return super.iterator();
	}

	/** Called for every criterion that is met, before any of them is awarded. */
	public void met(CriterionTrigger.Listener<PlayerTrigger.TriggerInstance> listener, ServerPlayer player) {
		if (asked != null && !asked.contains(listener)) VERIFY.report(() -> "left out " + listener.advancement().id() + " " + listener.criterion());

		// A waiting one has to be asked again until it is awarded and gone.
		if (!conditionsOf(listener, player.level().getServer()).waitsFor().isEmpty()) unmetSince = NEVER;
	}

	private List<CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>> possible(LootContext context) {
		List<CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>> possible = List.of();
		Arrays.fill(answers, (byte) 0);

		for (Candidate candidate : candidates) {
			if (candidate.conditions != null && !allMet(candidate.conditions, context)) continue;
			if (possible.isEmpty()) possible = new ArrayList<>();

			possible.add(candidate.listener);
		}

		return possible;
	}

	private boolean allMet(int[] numbers, LootContext context) {
		for (int number : numbers) {
			if (answers[number] == 0) answers[number] = conditions[number].test(context) ? MET : NOT_MET;
			if (answers[number] == NOT_MET) return false;
		}

		return true;
	}

	private void refresh(MinecraftServer server) {
		if (seenRestarts != watch.restarts()) {
			seenRestarts = watch.restarts();
			watched.clear();
			unmetSince = NEVER;
		}

		// What a new criterion waits for may have happened already.
		if (added.stream().anyMatch(listener -> !conditionsOf(listener, server).waitsFor().isEmpty())) unmetSince = NEVER;
		added.clear();

		List<Candidate> found = new ArrayList<>();
		List<LootItemCondition> distinct = new ArrayList<>();
		Object2IntOpenHashMap<String> numbers = new Object2IntOpenHashMap<>();
		numbers.defaultReturnValue(-1);

		for (Iterator<CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>> all = super.iterator(); all.hasNext();) {
			CriterionTrigger.Listener<PlayerTrigger.TriggerInstance> listener = all.next();
			CriterionConditions known = conditionsOf(listener, server);

			if (!known.waitsFor().isEmpty()) {
				for (ResourceLocation id : known.waitsFor()) {
					if (watched.add(id)) startWatching(id, server);
				}

				continue;
			}

			int[] own = null;

			if (!known.shared().isEmpty()) {
				own = new int[known.shared().size()];

				for (int i = 0; i < own.length; i++) {
					CriterionConditions.Shared shared = known.shared().get(i);
					own[i] = numbers.getInt(shared.key());

					if (own[i] == -1) {
						own[i] = distinct.size();
						numbers.put(shared.key(), own[i]);
						distinct.add(shared.condition());
					}
				}
			}

			found.add(new Candidate(listener, own));
		}

		candidates = found.toArray(new Candidate[0]);
		conditions = distinct.toArray(new LootItemCondition[0]);
		answers = new byte[conditions.length];
		modified = false;
	}

	private void startWatching(ResourceLocation id, MinecraftServer server) {
		AdvancementHolder advancement = server.getAdvancements().get(id);
		// An advancement that does not exist is never done, and new ones only come with a reload.
		if (advancement != null) ((ProgressWatch.Watched) owner.getOrStartProgress(advancement)).weft$reportTo(watch);
	}

	private static CriterionConditions conditionsOf(CriterionTrigger.Listener<PlayerTrigger.TriggerInstance> listener, MinecraftServer server) {
		return ((CriterionConditions.Remembering) (Object) listener.trigger()).weft$conditions(server.reloadableRegistries().lookup());
	}

	@Override
	public boolean add(CriterionTrigger.Listener<PlayerTrigger.TriggerInstance> listener) {
		if (!super.add(listener)) return false;

		modified = true;
		added.add(listener);
		return true;
	}

	@Override
	public boolean remove(Object listener) {
		boolean removed = super.remove(listener);
		modified |= removed;
		return removed;
	}

	@Override
	public void clear() {
		super.clear();
		modified = true;
	}

	/** For everybody else. The caller may remove elements through it. */
	@Override
	public Iterator<CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>> iterator() {
		modified = true;
		return super.iterator();
	}
}
