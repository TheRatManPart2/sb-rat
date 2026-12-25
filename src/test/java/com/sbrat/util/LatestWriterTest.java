package com.sbrat.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.*;

class LatestWriterTest {
	@Test
	void writesOnlyTheNewestWhileBusy() throws InterruptedException {
		List<String> written = Collections.synchronizedList(new ArrayList<>());
		CountDownLatch started = new CountDownLatch(1), go = new CountDownLatch(1);
		LatestWriter w = new LatestWriter("test", text -> {
			started.countDown();
			try {
				go.await();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			written.add(text);
		});
		w.write("first");
		started.await();
		w.write("second");
		w.write("third");
		assertFalse(w.flush(20), "still writing");
		go.countDown();
		assertTrue(w.flush(5000));
		assertEquals(List.of("first", "third"), written);
	}

	@Test
	void keepsGoingAfterAnError() {
		List<String> written = Collections.synchronizedList(new ArrayList<>());
		LatestWriter w = new LatestWriter("test", text -> {
			if (text.equals("bad")) throw new IllegalStateException("disk full");
			written.add(text);
		});
		w.write("bad");
		assertTrue(w.flush(5000));
		w.write("good");
		assertTrue(w.flush(5000));
		assertEquals(List.of("good"), written);
	}

	@Test
	void flushWithNothingToWriteReturnsRightAway() {
		assertTrue(new LatestWriter("test", text -> { }).flush(0));
	}
}
