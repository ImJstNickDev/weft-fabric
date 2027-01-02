/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import weftfabric.launch.Features.State;

/** What a feature has for single mods. */
public class PlanTest {
	@TempDir
	Path folder;

	private ModFiles mod;

	@BeforeEach
	void writeMod() throws IOException {
		mod = new ModFiles("mod", "1.1", List.of(folder.resolve("mod")), List.of());
		write("mod/first/A.class", "one");
		write("mod/second/B.class", "two");
	}

	private void write(String path, String text) throws IOException {
		Files.createDirectories(folder.resolve(path).getParent());
		Files.writeString(folder.resolve(path), text);
	}

	private FeatureSwitch feature(String part, ModFiles... mods) throws IOException {
		write("runtime/" + FeatureList.FILE, "{\"features\": [{\"name\": \"fast\", \"default\": \"on\", \"summary\": \"\", \"mods\": [" + part + "]}]}");
		ModFiles runtime = new ModFiles(Plan.RUNTIME_MOD, "1.0", List.of(folder.resolve("runtime")), List.of());
		List<ModFiles> all = mods.length == 0 ? List.of(runtime) : List.of(runtime, mods[0]);
		return Plan.make(folder, all).features().get(0);
	}

	private static String part(String code) {
		return "{\"mod\": \"mod\", \"version\": \"1.0\", \"code\": \"" + code + "\", \"mixins\": [], \"shared\": []}";
	}

	@Test
	public void isOnForExactlyTheClassesThatWereRead() throws IOException {
		String code = mod.code();
		assertEquals(CodeHash.LENGTH, code.length());
		assertEquals(State.ON, feature(part(code), mod).choice().state());

		write("mod/second/B.class", "changed");
		FeatureSwitch.Choice changed = feature(part(code), mod).choice();
		assertEquals(new FeatureSwitch.Choice(State.OFF, "it is made for mod 1.0 with the code " + code + ", not for 1.1 with the code " + mod.code(), true), changed);
	}

	@Test
	public void theHashCoversNamesAndBytesOfClassesOnly() throws IOException {
		String code = mod.code();
		write("mod/picture.png", "new");
		assertEquals(code, mod.code());

		Files.move(folder.resolve("mod/second/B.class"), folder.resolve("mod/second/C.class"));
		assertNotEquals(code, mod.code());
	}

	@Test
	public void aMissingModChangesNothing() throws IOException {
		String part = "{\"mod\": \"mod\", \"version\": \"1.0\", \"code\": \"\", \"mixins\": [\"GoneMixin\"], \"shared\": [\"GoneShared\"]}";
		FeatureSwitch feature = feature(part);
		assertEquals(State.ON, feature.choice().state());
		assertEquals(List.of(), feature.feature.mixins());
		assertEquals(List.of(), feature.sharedNames());

		assertEquals(List.of("GoneMixin"), feature(part, mod).feature.mixins());
		assertEquals(State.OFF, feature(part, mod).choice().state());
	}

	@Test
	public void aModNeedsItsCode() {
		assertThrows(IOException.class, () -> feature("{\"mod\": \"mod\", \"version\": \"1.0\"}"));
	}
}
