/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * Hears what the game writes into the log as a warning or an error. Most of what can go wrong while it saves ends there, and
 * whoever has asked for the save is not told.
 */
final class LoggedProblems extends AbstractAppender implements AutoCloseable {
	private static final int MOST = 20;

	private final Logger root = (Logger) LogManager.getRootLogger();
	private final List<String> texts = new ArrayList<>();

	private LoggedProblems() {
		super("weft-fabric save", null, null, true, Property.EMPTY_ARRAY);
	}

	static LoggedProblems listen() {
		LoggedProblems ret = new LoggedProblems();
		ret.start();
		ret.root.addAppender(ret);
		return ret;
	}

	/** On any thread. */
	@Override
	public void append(LogEvent event) {
		if (!event.getLevel().isMoreSpecificThan(Level.WARN)) return;

		synchronized (texts) {
			if (texts.size() < MOST) texts.add(event.getMessage().getFormattedMessage() + (event.getThrown() == null ? "" : ": " + event.getThrown()));
		}
	}

	List<String> texts() {
		synchronized (texts) {
			return List.copyOf(texts);
		}
	}

	@Override
	public void close() {
		root.removeAppender(this);
		stop();
	}
}
