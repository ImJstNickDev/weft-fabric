/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the part of TOML that rules.toml describes: comments, {@code [table]}, and {@code key = value} with plain or
 * quoted keys, where a value is a string, a whole number or a list of strings that may span lines.
 */
final class Toml {
	private final String text;
	private int position;

	private Toml(String text) {
		this.text = text;
	}

	/** Table name to key to value, which is a String, an Integer or a list of strings. */
	static Map<String, Map<String, Object>> read(String text) {
		return new Toml(text).tables();
	}

	private Map<String, Map<String, Object>> tables() {
		Map<String, Map<String, Object>> ret = new LinkedHashMap<>();
		Map<String, Object> table = null;

		for (skipBlank(true); position < text.length(); skipBlank(true)) {
			if (accept('[')) {
				String name = key();
				expect(']');
				table = new LinkedHashMap<>();
				if (ret.put(name, table) != null) throw problem("table [" + name + "] appears twice");
			} else {
				if (table == null) throw problem("a key needs a [table] above it");

				String key = key();
				expect('=');
				if (table.put(key, value()) != null) throw problem("key " + key + " appears twice");
			}

			skipBlank(false);
			if (position < text.length() && text.charAt(position) != '\n') throw problem("expected the end of the line");
		}

		return ret;
	}

	private String key() {
		skipBlank(false);
		if (position < text.length() && text.charAt(position) == '"') return string();

		String ret = take("[A-Za-z0-9_-]");
		if (ret.isEmpty()) throw problem("expected a name");
		return ret;
	}

	private Object value() {
		skipBlank(false);
		if (accept('[')) return list();
		if (position < text.length() && text.charAt(position) == '"') return string();

		try {
			return Integer.valueOf(take("[0-9+-]"));
		} catch (NumberFormatException e) {
			throw problem("expected \"text\", a whole number or a list");
		}
	}

	private List<String> list() {
		List<String> ret = new ArrayList<>();
		skipBlank(true);

		while (!accept(']')) {
			ret.add(string());
			skipBlank(true);
			if (!accept(',') && (position >= text.length() || text.charAt(position) != ']')) throw problem("expected , or ]");
			skipBlank(true);
		}

		return ret;
	}

	private String string() {
		if (!accept('"')) throw problem("expected \"text\"");

		int end = position;
		while (end < text.length() && text.charAt(end) != '"' && text.charAt(end) != '\n') end++;
		if (end == text.length() || text.charAt(end) == '\n') throw problem("the closing \" is missing");

		String ret = text.substring(position, end);
		if (ret.indexOf('\\') >= 0) throw problem("\\ is not supported");
		position = end + 1;
		return ret;
	}

	private String take(String allowed) {
		int start = position;
		while (position < text.length() && String.valueOf(text.charAt(position)).matches(allowed)) position++;
		return text.substring(start, position);
	}

	private boolean accept(char wanted) {
		if (position >= text.length() || text.charAt(position) != wanted) return false;

		position++;
		return true;
	}

	private void expect(char wanted) {
		skipBlank(false);
		if (!accept(wanted)) throw problem("expected " + wanted);
	}

	/** Skips white space and comments. */
	private void skipBlank(boolean lines) {
		for (; position < text.length(); position++) {
			char next = text.charAt(position);

			if (next == '#') {
				while (position + 1 < text.length() && text.charAt(position + 1) != '\n') position++;
			} else if (next != ' ' && next != '\t' && next != '\r' && !(lines && next == '\n')) {
				return;
			}
		}
	}

	private IllegalArgumentException problem(String message) {
		return new IllegalArgumentException("line " + (1 + text.substring(0, Math.min(position, text.length())).chars().filter(next -> next == '\n').count()) + ": " + message);
	}
}
