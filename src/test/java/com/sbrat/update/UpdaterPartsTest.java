package com.sbrat.update;

import com.sbrat.util.Retry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class UpdaterPartsTest {
	@Test
	void releaseNotesKeepBulletsAsPlainText() {
		String md = """
				## What's new
				- **Auto-update** retries [downloads](https://example.com) now
				* Shows `progress` §cabove the hotbar
				Some paragraph.
				1. Numbered item
				- fifth
				""";
		assertEquals(List.of("Auto-update retries downloads now", "Shows progress above the hotbar", "Numbered item"),
				ReleaseNotes.summary(md, 3, 90));
		assertEquals(List.of("Just a sentence."), ReleaseNotes.summary("# Title\n\nJust a sentence.\n", 4, 90));
		assertTrue(ReleaseNotes.summary(null, 4, 90).isEmpty());
		String cut = ReleaseNotes.clean("x".repeat(200), 20);
		assertEquals(20, cut.length());
		assertTrue(cut.endsWith("…"));
	}

	@Test
	void retryOnlyRetriesPassingErrors() throws Exception {
		AtomicInteger calls = new AtomicInteger();
		String ok = Retry.withBackoff(() -> calls.incrementAndGet() < 3
				? CompletableFuture.<String>failedFuture(new IOException("flaky"))
				: CompletableFuture.completedFuture("done"), 3, 1, e -> e instanceof IOException).get(5, TimeUnit.SECONDS);
		assertEquals("done", ok);
		assertEquals(3, calls.get());

		AtomicInteger bad = new AtomicInteger();
		ExecutionException e = assertThrows(ExecutionException.class, () -> Retry.withBackoff(() -> {
			bad.incrementAndGet();
			return CompletableFuture.<String>failedFuture(new IllegalStateException("checksum mismatch"));
		}, 3, 1, x -> x instanceof IOException).get(5, TimeUnit.SECONDS));
		assertEquals(1, bad.get());
		assertInstanceOf(IllegalStateException.class, Retry.unwrap(e));

		AtomicInteger gaveUp = new AtomicInteger();
		assertThrows(ExecutionException.class, () -> Retry.withBackoff(() -> {
			gaveUp.incrementAndGet();
			return CompletableFuture.<String>failedFuture(new IOException("offline"));
		}, 3, 1, x -> x instanceof IOException).get(5, TimeUnit.SECONDS));
		assertEquals(3, gaveUp.get());
	}

	@Test
	void stateRoundTripsAndCountsCrashes(@TempDir Path dir) throws IOException {
		Path file = dir.resolve("state.properties");
		UpdateState s = new UpdateState();
		s.fromVersion = "0.23.0";
		s.fromJar = "sbrat-0.23.0-mc26.2.jar";
		s.toVersion = "0.24.0";
		s.save(file);
		UpdateState back = UpdateState.load(file);
		assertEquals("sbrat-0.23.0-mc26.2.jar", back.fromJar);
		assertFalse(back.countLaunch("0.23.0", 3), "other versions aren't counted");
		assertFalse(back.countLaunch("0.24.0", 3));
		assertFalse(back.countLaunch("0.24.0", 3));
		assertTrue(back.countLaunch("0.24.0", 3), "third start without getting going rolls back");
		back.confirmed = true;
		assertFalse(back.countLaunch("0.24.0", 3), "a confirmed update is never rolled back by itself");
		assertEquals("", UpdateState.load(dir.resolve("missing")).toVersion);
	}

	@Test
	void swapKeepsTheOldJarInTheBackupFolder(@TempDir Path dir) throws IOException {
		Path mods = Files.createDirectories(dir.resolve("mods"));
		Path backup = dir.resolve("updater").resolve(FinishUpdate.BACKUP_DIR_NAME);
		Files.createDirectories(backup);
		Files.writeString(backup.resolve("sbrat-0.1.0.jar"), "ancient");
		Path old = mods.resolve("sbrat-0.23.0-mc26.2.jar");
		Path fin = mods.resolve("sbrat-0.24.0-mc26.2.jar");
		Path pending = mods.resolve("sbrat-0.24.0-mc26.2.jar" + FinishUpdate.PENDING_SUFFIX);
		Files.writeString(old, "old");
		Files.writeString(pending, "new");
		assertTrue(FinishUpdate.apply(old, pending, fin, 1, backup));
		assertEquals("new", Files.readString(fin));
		assertFalse(Files.exists(old));
		assertFalse(Files.exists(pending));
		assertEquals("old", Files.readString(backup.resolve("sbrat-0.23.0-mc26.2.jar")));
		assertFalse(Files.exists(backup.resolve("sbrat-0.1.0.jar")), "only one previous version is kept");
	}

	@Test
	void aSwapThatFailsKeepsTheOldJar(@TempDir Path dir) throws IOException {
		Path mods = Files.createDirectories(dir.resolve("mods"));
		Path backup = dir.resolve("updater").resolve(FinishUpdate.BACKUP_DIR_NAME);
		Path old = mods.resolve("sbrat-0.23.0.jar");
		Path fin = mods.resolve("sbrat-0.24.0.jar");
		Path pending = mods.resolve("sbrat-0.24.0.jar" + FinishUpdate.PENDING_SUFFIX);
		Files.writeString(old, "old");
		Files.writeString(pending, "new");
		Files.createDirectories(fin.resolve("in the way")); // the new jar can't go in
		assertFalse(FinishUpdate.apply(old, pending, fin, 2, backup));
		assertEquals("old", Files.readString(old), "put back after every try");

		Path keep = backup.resolve("sbrat-0.23.0.jar");
		FinishUpdate.backUp(old, keep);
		assertFalse(Files.exists(old));
		FinishUpdate.backUp(old, keep); // the next try, when it couldn't be put back
		assertEquals("old", Files.readString(keep), "the only copy left isn't thrown away");
	}

	@Test
	void addonsDisableRenamesOtherModsOnly(@TempDir Path dir) throws IOException {
		Path mod = dir.resolve("sodium-1.0.jar");
		Files.writeString(mod, "x");
		assertTrue(FinishUpdate.disable(mod, 1));
		assertFalse(Files.exists(mod));
		assertTrue(Files.exists(dir.resolve("sodium-1.0.jar" + FinishUpdate.DISABLED_SUFFIX)));
		Path self = dir.resolve("sbrat-0.30.0.jar");
		Files.writeString(self, "x");
		assertFalse(FinishUpdate.disable(self, 1), "never turns SB-Rat off");
		Path clash = dir.resolve("a.jar");
		Files.writeString(clash, "new");
		Files.writeString(dir.resolve("a.jar" + FinishUpdate.DISABLED_SUFFIX), "old");
		assertFalse(FinishUpdate.disable(clash, 1), "never overwrites an older turned-off copy");
		assertEquals("old", Files.readString(dir.resolve("a.jar" + FinishUpdate.DISABLED_SUFFIX)));
		assertEquals("a.jar", com.sbrat.feature.misc.Addons.baseName("a.jar.disabled"));
		assertEquals("a.jar", com.sbrat.feature.misc.Addons.baseName("a.jar"));
	}

	@Test
	void onlyModsThatLinkThemselvesAreAddons() {
		java.util.function.Function<String, com.google.gson.JsonObject> json =
				t -> com.google.gson.JsonParser.parseString(t).getAsJsonObject();
		assertTrue(com.sbrat.feature.misc.Addons.isAddon(json.apply("{\"entrypoints\":{\"sbrat:addon\":[\"a.B\"]}}")));
		assertTrue(com.sbrat.feature.misc.Addons.isAddon(json.apply("{\"custom\":{\"sbrat:addon\":true}}")));
		assertTrue(com.sbrat.feature.misc.Addons.isAddon(json.apply("{\"custom\":{\"sbrat:addon\":{\"description\":\"x\"}}}")));
		assertFalse(com.sbrat.feature.misc.Addons.isAddon(json.apply("{\"custom\":{\"sbrat:addon\":false}}")));
		assertFalse(com.sbrat.feature.misc.Addons.isAddon(json.apply("{\"id\":\"sodium\",\"entrypoints\":{\"client\":[\"a.B\"]}}")));
		assertFalse(com.sbrat.feature.misc.Addons.isAddon(null));
	}

	@Test
	void swapRefusesOddBackupFolderAndStillUpdates(@TempDir Path dir) throws IOException {
		Path old = dir.resolve("sbrat-0.23.0.jar");
		Path fin = dir.resolve("sbrat-0.24.0.jar");
		Path pending = dir.resolve("sbrat-0.24.0.jar" + FinishUpdate.PENDING_SUFFIX);
		Files.writeString(old, "old");
		Files.writeString(pending, "new");
		assertTrue(FinishUpdate.apply(old, pending, fin, 1, dir.resolve("elsewhere")));
		assertFalse(Files.exists(dir.resolve("elsewhere")));
		assertFalse(Files.exists(old));
	}

	@Test
	void mcSuffixComesFromTheJarName() {
		assertEquals("-mc26.2", UpdateGuard.mcSuffix("sbrat-0.24.0-mc26.2.jar"));
		assertEquals("", UpdateGuard.mcSuffix("sbrat-0.24.0.jar"));
		assertEquals("", UpdateGuard.mcSuffix("SBRat.jar"));
	}

	@Test
	void updaterPicksTheJarForTheRunningMinecraft() {
		assertEquals("26.2", UpdateGuard.pickMinecraft("26.2,26.3", "26.2"));
		assertEquals("26.3", UpdateGuard.pickMinecraft("26.2,26.3", "26.3"));
		assertEquals("26.3", UpdateGuard.pickMinecraft("26.2,26.3", "26.3.1"));
		assertEquals("26.3", UpdateGuard.pickMinecraft("26.2,26.3", "26.3-rc.1"));
		assertEquals("26.3.1", UpdateGuard.pickMinecraft("26.3,26.3.1", "26.3.1"));
		assertEquals("26.2", UpdateGuard.pickMinecraft("26.2", "26.2"));          // older single-version jars
		assertEquals("26.2", UpdateGuard.pickMinecraft("26.2,26.3", "26.4"));     // unknown: first listed
		assertNull(UpdateGuard.pickMinecraft(null, "26.2"));
	}
}
