package com.antkorwin.xsync;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.hibernate.validator.internal.util.ConcurrentReferenceHashMap;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Characterization tests for XSync, XMutex, XMutexFactoryImpl and MutexSorter.
 */
public class XSyncCharacterizationTest {

	@Test
	public void executeAndEvaluateSingleKey() {
		XSync<String> xsync = new XSync<>();
		AtomicInteger counter = new AtomicInteger();
		xsync.execute("a", counter::incrementAndGet);
		assertThat(counter.get()).isEqualTo(1);
		assertThat(xsync.evaluate("a", () -> "res")).isEqualTo("res");
	}

	@Test
	public void twoKeysDifferentAndSame() {
		XSync<String> xsync = new XSync<>();
		AtomicInteger counter = new AtomicInteger();
		xsync.execute("a", "b", counter::incrementAndGet);
		xsync.execute("a", "a", counter::incrementAndGet);
		assertThat(counter.get()).isEqualTo(2);
		assertThat(xsync.evaluate("a", "b", () -> 1)).isEqualTo(1);
		assertThat(xsync.evaluate("a", "a", () -> 2)).isEqualTo(2);
		// equal-by-value keys that are distinct instances share one mutex
		assertThat(xsync.evaluate(new String("x"), new String("x"), () -> 3)).isEqualTo(3);
	}

	@Test
	public void collectionOfKeys() {
		XSync<String> xsync = new XSync<>();
		AtomicInteger counter = new AtomicInteger();
		xsync.execute(Arrays.asList("a", "b", "c"), counter::incrementAndGet);
		xsync.execute(Arrays.asList("a", "a"), counter::incrementAndGet);
		xsync.execute(Collections.singletonList("z"), counter::incrementAndGet);
		assertThat(counter.get()).isEqualTo(3);
		assertThat(xsync.evaluate(Arrays.asList("a", "b"), () -> "ok")).isEqualTo("ok");
		assertThat(xsync.evaluate(Arrays.asList("a", "a", "a"), () -> "dup")).isEqualTo("dup");
		assertThat(xsync.evaluate(Collections.singletonList("q"), () -> 7)).isEqualTo(7);
	}

	@Test
	public void emptyCollectionRejected() {
		XSync<String> xsync = new XSync<>();
		assertThatThrownBy(() -> xsync.execute(Collections.<String>emptyList(), () -> { }))
				.isExactlyInstanceOf(RuntimeException.class)
				.hasMessage("Empty key list");
		assertThatThrownBy(() -> xsync.evaluate(Collections.<String>emptyList(), () -> 1))
				.isExactlyInstanceOf(RuntimeException.class)
				.hasMessage("Empty key list");
	}

	@Test
	public void exceptionsPropagateAndReleaseLock() {
		XSync<String> xsync = new XSync<>();
		assertThatThrownBy(() -> xsync.execute("a", () -> { throw new IllegalStateException("boom"); }))
				.isInstanceOf(IllegalStateException.class).hasMessage("boom");
		assertThatThrownBy(() -> xsync.evaluate("a", "b", () -> { throw new IllegalStateException("x"); }))
				.isInstanceOf(IllegalStateException.class);
		assertThat(xsync.evaluate("a", () -> 1)).isEqualTo(1);
	}

	@Test
	public void sharedFactoryConstructor() {
		XMutexFactoryImpl<String> factory = new XMutexFactoryImpl<>();
		XSync<String> one = new XSync<>(factory);
		XSync<String> two = new XSync<>(factory);
		XMutex<String> held = factory.getMutex("k");
		assertThat(one.evaluate("k", () -> factory.getMutex("k"))).isSameAs(held);
		assertThat(two.evaluate("k", () -> factory.getMutex("k"))).isSameAs(held);
		assertThat(factory.size()).isEqualTo(1L);
	}

	@Test
	public void xMutexValueSemantics() {
		XMutex<String> a = XMutex.of("a");
		XMutex<String> a2 = new XMutex<>("a");
		XMutex<String> b = XMutex.of("b");
		assertThat(a.getKey()).isEqualTo("a");
		assertThat(a).isEqualTo(a2);
		assertThat(a).isNotEqualTo(b);
		assertThat(a).isNotEqualTo(null);
		assertThat(a).isNotEqualTo("a");
		assertThat(a.hashCode()).isEqualTo(a2.hashCode());
		assertThat(a.hashCode()).isEqualTo(java.util.Objects.hash("a"));
		assertThat(XMutex.of(null).getKey()).isNull();
		assertThat(XMutex.of(null)).isEqualTo(XMutex.of(null));
	}

	@Test
	public void factoryCustomSettingsAndSize() {
		XMutexFactoryImpl<Integer> factory =
				new XMutexFactoryImpl<>(4, ConcurrentReferenceHashMap.ReferenceType.SOFT);
		assertThat(factory.size()).isEqualTo(0L);
		XMutex<Integer> m1 = factory.getMutex(1);
		XMutex<Integer> m2 = factory.getMutex(2);
		assertThat(factory.getMutex(1)).isSameAs(m1);
		assertThat(m1).isNotSameAs(m2);
		assertThat(factory.size()).isEqualTo(2L);
		factory.purgeUnreferenced();
		assertThat(factory.size()).isEqualTo(2L);
	}

	@Test
	public void mutexSorter() {
		XMutexFactoryImpl<String> factory = new XMutexFactoryImpl<>();
		MutexSorter<String> sorter = new MutexSorter<>(factory);
		List<XMutex<String>> sorted = sorter.getOrderedMutexList(Arrays.asList("a", "b", "c", "d"));
		assertThat(sorted).hasSize(4);
		for (int i = 1; i < sorted.size(); i++) {
			assertThat(System.identityHashCode(sorted.get(i - 1)))
					.isLessThanOrEqualTo(System.identityHashCode(sorted.get(i)));
		}
		// same order regardless of input order
		List<XMutex<String>> reversed = sorter.getOrderedMutexList(Arrays.asList("d", "c", "b", "a"));
		for (int i = 0; i < 4; i++) {
			assertThat(reversed.get(i)).isSameAs(sorted.get(i));
		}

		List<XMutex<String>> same = sorter.getOrderedMutexList(Arrays.asList("a", "a"));
		assertThat(same).hasSize(2);
		assertThat(sorter.existCollision(same)).isTrue();

		XMutex<String> m = factory.getMutex("a");
		assertThat(sorter.existCollision(new ArrayList<>(Collections.singletonList(m)))).isFalse();
		assertThat(sorter.existCollision(new ArrayList<XMutex<String>>())).isFalse();
	}
}
