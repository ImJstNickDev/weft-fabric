/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.DefaultEventLoopGroup;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.local.LocalChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Two areas send to the same player, with real code of the game and a real connection, up to where the bytes would leave. */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class PacketsTest {
	private static final int TURNS = 2000, PACKETS = 5;

	static {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static final MethodHandle SEND = FinalCode.sending();

	@TempDir
	private Path folder;

	private final TwoAreas areas = new TwoAreas();
	private final EventLoopGroup network = new DefaultEventLoopGroup(1);
	private final Channel channel = new LocalChannel();
	/** Like the number of flushes this belongs to the thread of the network. */
	private final List<Long> sent = new ArrayList<>();
	private int flushes;
	private final ServerGamePacketListenerImpl player = Hollow.make(ServerGamePacketListenerImpl.class);

	@BeforeEach
	void connect() {
		Guard.start(folder.resolve("stopped.txt"));
		areas.land.join(0, 0, null);
		areas.land.join(TwoAreas.FAR, 0, null);

		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		channel.pipeline().addLast(new ChannelOutboundHandlerAdapter() {
			@Override
			public void write(ChannelHandlerContext context, Object packet, ChannelPromise promise) {
				sent.add(((ClientboundKeepAlivePacket) packet).getId());
			}

			@Override
			public void flush(ChannelHandlerContext context) {
				flushes++;
			}
		}, connection);
		network.register(channel).syncUninterruptibly();
		channel.pipeline().fireChannelActive();
		Hollow.set(player, "connection", connection);
	}

	@AfterEach
	void disconnect() {
		network.shutdownGracefully();
		Guard.start(folder.resolve("other.txt"));
	}

	/** Every turn sends a few packets, and what has arrived is looked at when the network has done all its work. */
	private void sendAll(AreaForm form, Consumer<Packet<?>> way) {
		Hollow.set(player, "server", Hollow.server(Thread.currentThread()));
		player.suspendFlushing(); // as at the start of every tick
		sent.clear();
		flushes = 0;

		areas.run(form, TURNS, member -> {
			for (int i = 0; i < PACKETS; i++) way.accept(new ClientboundKeepAlivePacket(member.number() * PACKETS + i));
		});

		channel.eventLoop().submit(() -> { }).syncUninterruptibly();
		assertFalse(Guard.isStopped());
		assertEquals(TURNS * PACKETS, new TreeSet<>(sent).size(), "nothing is lost");
		assertEquals(TURNS * PACKETS, sent.size(), "nothing comes twice");

		for (int area = 0; area < 2; area++) {
			int number = area;
			List<Long> ofArea = sent.stream().filter(id -> id / PACKETS % 2 == number).toList();
			assertEquals(ofArea.stream().sorted().toList(), ofArea, "in the order in which the area has sent them");
		}
	}

	@Test
	void whatATurnSendsGoesOutWithTheTick() {
		for (AreaForm form : AreaForm.values()) {
			for (int i = 0; i < 10; i++) {
				sendAll(form, this::send);
				assertEquals(0, flushes, form.toString());
			}
		}
	}

	private void send(Packet<?> packet) {
		try {
			SEND.invoke((ServerCommonPacketListenerImpl) player, packet, null);
		} catch (Throwable e) {
			throw new AssertionError(e);
		}
	}

	/** Each of these would be a call of the operating system. */
	@Test
	void theGameItselfSendsEachPacketOfAnotherThreadAlone() {
		sendAll(AreaForm.ONE, player::send);
		assertEquals(0, flushes);
		sendAll(AreaForm.THREADS, player::send);
		assertEquals(TURNS * PACKETS, flushes);
	}
}
