/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.launch;

import org.spongepowered.asm.mixin.injection.selectors.ElementNode;
import org.spongepowered.asm.mixin.injection.selectors.ISelectorContext;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelector;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorDynamic;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorDynamic.SelectorId;
import org.spongepowered.asm.mixin.injection.selectors.MatchResult;

/**
 * Lets a mixin of ours change a handler of another mod: {@code method = "@weft:handler(kind mod name)"}. Mixin gives every
 * handler a new name at every start, such as {@code handler$abc000$mod$name}, and its own patterns leave handlers out. Our
 * mixin needs a higher priority than the one of the other mod. weft-fabric.mixins.json tells Mixin about this class.
 */
@SelectorId(namespace = "weft", value = "handler")
public final class HandlerSelector implements ITargetSelectorDynamic {
	public static final String START = "@weft:handler(";

	private final String kind;
	private final String end;

	private HandlerSelector(String kind, String mod, String name) {
		this.kind = kind + '$';
		this.end = '$' + mod + '$' + name;
	}

	/**
	 * Called by Mixin.
	 *
	 * @param input what stands between the brackets. The kind is how the new name starts, for example handler for Inject
	 * and localvar for ModifyVariable
	 */
	public static HandlerSelector parse(String input, ISelectorContext context) {
		String[] parts = input.split(" ");
		return new HandlerSelector(parts[0], parts[1], parts[2]);
	}

	@Override
	public <T> MatchResult match(ElementNode<T> node) {
		return node.getName().startsWith(kind) && node.getName().endsWith(end) ? MatchResult.EXACT_MATCH : MatchResult.NONE;
	}

	/** Mixin accepts handlers only for selectors with a limit of one. */
	@Override
	public int getMaxMatchCount() {
		return 1;
	}

	@Override
	public int getMinMatchCount() {
		return 0;
	}

	@Override
	public ITargetSelector next() {
		return null;
	}

	@Override
	public ITargetSelector configure(Configure request, String... arguments) {
		return this;
	}

	@Override
	public ITargetSelector validate() {
		return this;
	}

	@Override
	public ITargetSelector attach(ISelectorContext context) {
		return this;
	}
}
