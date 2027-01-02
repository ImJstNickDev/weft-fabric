/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.faults;

import java.util.List;
import java.util.UUID;

import weftfabric.runtime.areas.EngineDoor;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** One thing that a turn does although it must not. Nothing of it changes what lies in a container. */
enum Fault {
	BLOCK(scene -> scene.level.setBlock(scene.far, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)),
	BLOCK_ENTITY(scene -> scene.level.blockEntityChanged(scene.far)),
	NEW_ENTITY(scene -> scene.addMarker(scene.far, UUID.randomUUID())),
	/** Into the section above it. There it still has its turn and can take part in the faults that follow. */
	MOVED_ENTITY(scene -> scene.victim.setPos(scene.victim.position().add(0, 16, 0))),
	REMOVED_ENTITY(scene -> scene.victim.discard()),
	SCHEDULED_TICK(scene -> scene.level.scheduleTick(scene.far, Blocks.STONE, 1)),
	SENT_BLOCK(scene -> scene.level.getChunkSource().blockChanged(scene.far)),
	HURT(scene -> scene.victim.hurtServer(scene.level, scene.level.damageSources().generic(), 1)),

	FOREIGN_CHUNK(scene -> scene.level.getChunk(scene.far.getX() >> 4, scene.far.getZ() >> 4)),
	TELEPORT(scene -> scene.actor.teleport(new TeleportTransition(scene.level, scene.actor.position().add(0, 1, 0), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING))),
	COMMAND(scene -> scene.level.getServer().getCommands().performPrefixedCommand(scene.source(), "time query day")),
	FUNCTION(scene -> scene.level.getServer().getFunctions().execute(function(scene.source()), scene.source())),
	GAME_RULE(scene -> scene.level.getGameRules().getRule(GameRules.RULE_DISABLE_RAIDS).set(false, scene.level.getServer())),
	SLEEPERS(scene -> scene.level.updateSleepingPlayerList()),
	PLAYER_MOVES(scene -> scene.level.getChunkSource().move(scene.level.getServer().getPlayerList().getPlayers().getFirst())),
	TASK(scene -> scene.level.getServer().execute(() -> { })),
	LOCK(scene -> {
		synchronized (Fault.class) {
			EngineDoor.leave(() -> { });
		}
	}),

	TRANSACTION(scene -> Transactions.during(() -> EngineDoor.leave(() -> { }))),
	/** The call for this turn changes something around another turn that stands in the middle too. */
	WAITING_TURN(Meeting::meet),
	/** Whoever comes later in this loop is marked as if he had had his turn. */
	SECOND_TURN(scene -> scene.changeTurn(false)),
	/** And the other way round. */
	FORGOTTEN_TURN(scene -> scene.changeTurn(true)),
	NOTE(scene -> EngineDoor.addNote(() -> {
		throw new IllegalStateException("for the test");
	})),
	SAME_UUID(scene -> scene.addMarker(EngineDoor.ownPlace(scene.actor), new UUID(20, 27))),

	/** These are allowed. */
	KNOWN_CALL(scene -> EngineDoor.leave(() -> { })),
	MISSING_CHUNK(scene -> Transactions.during(scene::loadChunk)),

	/** From here on with an end of their own. First the same as {@link #BLOCK}. */
	BROKEN_ENTITY(BLOCK.action),
	CRASH(BLOCK.action),
	STUCK(scene -> {
		BLOCK.action.run(scene);
		while (true) Thread.onSpinWait();
	});

	/** {@code far} is a place in another area, and the victim lives there. */
	record Scene(ServerLevel level, Entity actor, BlockPos far, LivingEntity victim) {
		private CommandSourceStack source() {
			return level.getServer().createCommandSourceStack().withSuppressedOutput();
		}

		private void addMarker(BlockPos pos, UUID id) {
			Marker marker = new Marker(EntityType.MARKER, level);
			marker.setUUID(id);
			marker.setPos(Vec3.atCenterOf(pos));
			level.addFreshEntity(marker);
			Faults.removeLater(marker);
		}

		private void changeTurn(boolean had) {
			boolean[] hadTurn = EngineDoor.hadTurn();
			List<?> members = EngineDoor.members();

			for (int i = 0; i < hadTurn.length; i++) {
				if (hadTurn[i] == had && members.get(i) instanceof Entity entity && entity != actor && !EngineDoor.isForeign(entity)) {
					hadTurn[i] = !had;
					return;
				}
			}

			throw new IllegalStateException("there is nobody whose turn could be changed");
		}

		/** One that nobody has. Each time another one. */
		private void loadChunk() {
			level.getChunk(Faults.nextMissingChunk(), 300);
		}
	}

	interface Action {
		void run(Scene scene);
	}

	final Action action;

	Fault(Action action) {
		this.action = action;
	}

	private static CommandFunction<CommandSourceStack> function(CommandSourceStack source) {
		return CommandFunction.fromLines(ResourceLocation.fromNamespaceAndPath("weft", "fault"), source.dispatcher(), source, List.of("time query day"));
	}
}
