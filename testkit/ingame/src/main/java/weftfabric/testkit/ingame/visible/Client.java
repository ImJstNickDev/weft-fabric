/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.visible;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundDisconnectPacket;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A player without a network. Writes down what arrives about chunks, and knows what its screen shows of each entity. */
final class Client extends Connection {
	static final String PASSENGERS = "passengers";
	static final String PLACE = "place";

	/** About chunks and its own place. These packets do not wait for the tick. */
	final List<String> received = new ArrayList<>();
	/** What the client knows about the entities that it has. */
	final Int2ObjectMap<Map<String, Object>> shown = new Int2ObjectOpenHashMap<>();
	int packets;
	int appeared;
	int disappeared;
	ServerPlayer player;
	/** What a real client answers: the last order to be somewhere, and the chunks that have arrived. */
	int teleport;
	int chunkBatches;

	Client() {
		super(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(this); // mods ask for the channel
	}

	@Override
	public void send(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush) {
		packets++;

		switch (packet) {
		case ClientboundBundlePacket bundle -> bundle.subPackets().forEach(part -> send(part, null, false));
		case ClientboundAddEntityPacket add -> {
			appeared++;
			Map<String, Object> entity = new TreeMap<>();
			shown.put(add.getId(), entity);
			entity.put("type", add.getType().toShortString());
			setPlace(entity, new Vec3(add.getX(), add.getY(), add.getZ()));
			entity.put("rotation", rotation(add.getYRot(), add.getXRot()));
			entity.put("head", add.getYHeadRot());
		}
		case ClientboundRemoveEntitiesPacket remove -> remove.getEntityIds().forEach((int id) -> {
			disappeared++;
			shown.remove(id);
		});
		case ClientboundSetPassengersPacket set -> know(set.getVehicle(), PASSENGERS, passengers(set.getPassengers()));
		case ClientboundEntityPositionSyncPacket sync -> {
			if (shown.containsKey(sync.id())) setPlace(shown.get(sync.id()), sync.values().position());
			know(sync.id(), "rotation", rotation(sync.values().yRot(), sync.values().xRot()));
		}
		case ClientboundMoveEntityPacket move -> {
			Map<String, Object> entity = shown.get(move.entityId);
			if (entity != null && move.hasPosition()) setPlace(entity, place(entity).decode(move.getXa(), move.getYa(), move.getZa()));
			if (move.hasRotation()) know(move.entityId, "rotation", rotation(move.getYRot(), move.getXRot()));
		}
		case ClientboundRotateHeadPacket rotate -> know(rotate.entityId, "head", rotate.getYHeadRot());
		case ClientboundSetEntityDataPacket data -> data.packedItems().forEach(item -> {
			boolean isPlain = item.value() instanceof Number || item.value() instanceof Boolean || item.value() instanceof Enum;
			know(data.id(), "data " + item.id(), isPlain ? item.value() : "something"); // the two copies have different objects
		});
		case ClientboundSetEntityMotionPacket motion -> know(motion.getId(), "motion", motion.getMovement());
		case ClientboundSetEntityLinkPacket link -> know(link.getSourceId(), "leash", link.getDestId() == 0 ? null : link.getDestId());
		case ClientboundSetEquipmentPacket equipment -> equipment.getSlots().forEach(slot ->
				know(equipment.getEntity(), slot.getFirst().getName(), slot.getSecond().isEmpty() ? null : slot.getSecond().toString()));
		case ClientboundLevelChunkWithLightPacket chunk -> note("chunk", chunk.getX(), chunk.getZ());
		case ClientboundForgetLevelChunkPacket chunk -> note("forget chunk", chunk.pos());
		case ClientboundChunkBatchFinishedPacket batch -> chunkBatches++;
		case ClientboundSetChunkCacheCenterPacket center -> note("center", center.getX(), center.getZ());
		case ClientboundPlayerPositionPacket position -> {
			teleport = position.id();
			note("be at", position.change().position());
		}
		case ClientboundDisconnectPacket disconnect -> {
			// some mods want to throw out whoever does not have them, and say so in plain text; this client stays
			boolean isMistake = disconnect.reason().getContents() instanceof TranslatableContents reason && !reason.getKey().equals("multiplayer.disconnect.server_shutdown");
			if (isMistake) throw new IllegalStateException("thrown out: " + disconnect.reason().getString());
		}
		default -> { }
		}
	}

	static @Nullable String passengers(int[] ids) {
		return ids.length == 0 ? null : Arrays.toString(ids);
	}

	/** As a real client does, it ignores what it hears about an entity that it does not have. */
	private void know(int id, String what, @Nullable Object value) {
		Map<String, Object> entity = shown.get(id);
		if (entity == null) return;

		if (value == null) {
			entity.remove(what);
		} else {
			entity.put(what, value);
		}
	}

	/** In steps of 1/4096 block: who sees an entity a moment earlier gets its moves in such steps, the other one the exact place. */
	private static void setPlace(Map<String, Object> entity, Vec3 place) {
		entity.put(PLACE, new Vec3(inSteps(place.x), inSteps(place.y), inSteps(place.z)));
	}

	/** Steps are sent as differences, in small units. */
	/** In steps of 360/256 degrees: most packets have no more, only the full position does. */
	private static String rotation(float y, float x) {
		return Mth.packDegrees(y) + " " + Mth.packDegrees(x);
	}

	private static double inSteps(double value) {
		return Math.round(value * 4096.0) / 4096.0;
	}

	private static VecDeltaCodec place(Map<String, Object> entity) {
		VecDeltaCodec ret = new VecDeltaCodec();
		ret.setBase((Vec3) entity.get(PLACE));
		return ret;
	}

	private void note(String what, Object... values) {
		received.add(what + " " + Arrays.toString(values));
	}

	@Override
	public boolean isConnected() {
		return true;
	}

	@Override
	public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocol, T listener) { }

	@Override
	public void setReadOnly() { }

	@Override
	public void disconnect(DisconnectionDetails details) { }

	@Override
	public void handleDisconnection() { }
}
