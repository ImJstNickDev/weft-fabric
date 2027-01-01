/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.visible;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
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
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.server.level.ServerPlayer;

/** A player without a network. Writes down what arrives about entities and chunks, and knows which entities its screen shows. */
final class Client extends Connection {
	final List<String> received = new ArrayList<>();
	final IntSet shown = new IntOpenHashSet();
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
		switch (packet) {
		case ClientboundBundlePacket bundle -> bundle.subPackets().forEach(part -> send(part, null, false));
		case ClientboundAddEntityPacket add -> {
			shown.add(add.getId());
			note("add", add.getId(), add.getType().toShortString(), add.getX(), add.getY(), add.getZ());
		}
		case ClientboundRemoveEntitiesPacket remove -> {
			shown.removeAll(remove.getEntityIds());
			note("remove", remove.getEntityIds());
		}
		case ClientboundSetPassengersPacket set -> note("passengers", set.getVehicle(), Arrays.toString(set.getPassengers()));
		case ClientboundEntityPositionSyncPacket sync -> note("position", sync.id(), sync.values().position());
		case ClientboundMoveEntityPacket move -> note("move", move.entityId, move.getXa(), move.getYa(), move.getZa());
		case ClientboundRotateHeadPacket rotate -> note("head", rotate.entityId, rotate.getYHeadRot());
		case ClientboundSetEntityDataPacket data -> note("data", data.id(), data.packedItems().size());
		case ClientboundSetEntityMotionPacket motion -> note("motion", motion.getId(), motion.getMovement());
		case ClientboundSetEntityLinkPacket link -> note("leash", link.getSourceId(), link.getDestId());
		case ClientboundSetEquipmentPacket equipment -> note("equipment", equipment.getEntity(), equipment.getSlots().size());
		case ClientboundUpdateAttributesPacket attributes -> note("attributes", attributes.getEntityId(), attributes.getValues().size());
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
