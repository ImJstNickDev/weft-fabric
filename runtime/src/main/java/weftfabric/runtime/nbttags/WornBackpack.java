/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nbttags;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Optional;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Traveler's Backpack keeps the backpack that a player wears in two places. It works with the first one, a component of the
 * player. The second one, an attachment, gets the same stack only while the player is saved. Without that save the file of
 * the player would keep an older backpack there, or even that of somebody else: all players who have no attachment of their
 * own yet share one.
 */
final class WornBackpack {
	private static final String MOD = "travelersbackpack", PACKAGE = "com.tiviacz.travelersbackpack.", ATTACHMENTS = "net.fabricmc.fabric.api.attachment.v1.";
	private static final boolean HAS_MOD = FabricLoader.getInstance().isModLoaded(MOD);
	/** Null if the code of the mod is not what we know. */
	private static final @Nullable Places PLACES = HAS_MOD ? find() : null;

	/**
	 * How to get at both places.
	 *
	 * @param first takes a player and returns a stack
	 * @param attachment takes a player and returns an object, or null if there is none
	 * @param second takes that object and returns a stack
	 */
	private record Places(MethodHandle first, MethodHandle attachment, MethodHandle second) { }

	private WornBackpack() { }

	/** True if saving the player would change the second place. */
	static boolean isOutOfDate(ServerPlayer player) {
		if (!HAS_MOD) return false;
		if (PLACES == null) return true;

		try {
			Object attachment = (Object) PLACES.attachment.invokeExact((Player) player);
			if (attachment == null) return true;

			ItemStack first = (ItemStack) PLACES.first.invokeExact((Player) player);
			ItemStack second = (ItemStack) PLACES.second.invokeExact(attachment);
			return first != second && !(first.isEmpty() && second.isEmpty());
		} catch (Throwable e) {
			return true; // the save asks the mod for the same things, so whatever is wrong shows up there
		}
	}

	private static @Nullable Places find() {
		try {
			MethodHandles.Lookup lookup = MethodHandles.publicLookup();
			MethodHandle component = lookup.unreflect(Class.forName(PACKAGE + "component.ComponentUtils").getMethod("getComponent", Player.class));
			component = MethodHandles.filterReturnValue(component, lookup.findVirtual(Optional.class, "get", MethodType.methodType(Object.class)));
			MethodHandle attachment = lookup.unreflect(Class.forName(ATTACHMENTS + "AttachmentTarget").getMethod("getAttached", Class.forName(ATTACHMENTS + "AttachmentType")));
			attachment = MethodHandles.insertArguments(attachment, 1, Class.forName(PACKAGE + "init.ModAttachmentTypes").getField("TRAVELERS_BACKPACK").get(null));

			return new Places(
					stackOf(component, PACKAGE + "component.ITravelersBackpack"),
					attachment.asType(MethodType.methodType(Object.class, Player.class)),
					stackOf(MethodHandles.identity(Object.class), PACKAGE + "attachment.ITravelersBackpackAttachment")
			);
		} catch (ReflectiveOperationException | RuntimeException e) {
			LogUtils.getLogger().warn("[weft-fabric] nbt-tags saves players as often as the game does, because this version of Traveler's Backpack is not known", e);
			return null;
		}
	}

	/** Asks what {@code owner} returns for its stack. */
	private static MethodHandle stackOf(MethodHandle owner, String type) throws ReflectiveOperationException {
		Class<?> kind = Class.forName(type);
		return MethodHandles.filterReturnValue(owner.asType(owner.type().changeReturnType(kind)), MethodHandles.publicLookup().unreflect(kind.getMethod("getBackpack")));
	}
}
