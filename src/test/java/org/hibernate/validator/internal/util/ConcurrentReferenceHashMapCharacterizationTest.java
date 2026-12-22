package org.hibernate.validator.internal.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Characterization tests: record the current behaviour of ConcurrentReferenceHashMap.
 * All keys/values use STRONG references (or are held by locals) so GC does not matter.
 */
public class ConcurrentReferenceHashMapCharacterizationTest {

	private static ConcurrentReferenceHashMap<String, Integer> strongMap() {
		return new ConcurrentReferenceHashMap<>(16, 0.75f, 4,
		                                        ConcurrentReferenceHashMap.ReferenceType.STRONG,
		                                        ConcurrentReferenceHashMap.ReferenceType.STRONG,
		                                        null);
	}

	@Test
	public void emptyMap() {
		ConcurrentReferenceHashMap<String, Integer> map = strongMap();
		assertThat(map.isEmpty()).isTrue();
		assertThat(map.size()).isEqualTo(0);
		assertThat(map.get("a")).isNull();
		assertThat(map.containsKey("a")).isFalse();
		assertThat(map.containsValue(1)).isFalse();
		assertThat(map.keySet()).isEmpty();
		assertThat(map.values()).isEmpty();
		assertThat(map.entrySet()).isEmpty();
		assertThat(map.keys().hasMoreElements()).isFalse();
		assertThat(map.elements().hasMoreElements()).isFalse();
	}

	@Test
	public void putGetRemoveAndReplace() {
		ConcurrentReferenceHashMap<String, Integer> map = strongMap();
		assertThat(map.put("a", 1)).isNull();
		assertThat(map.put("a", 2)).isEqualTo(1);
		assertThat(map.get("a")).isEqualTo(2);
		assertThat(map.putIfAbsent("a", 3)).isEqualTo(2);
		assertThat(map.putIfAbsent("b", 4)).isNull();
		assertThat(map.size()).isEqualTo(2);
		assertThat(map.contains(4)).isTrue();
		assertThat(map.containsValue(2)).isTrue();
		assertThat(map.containsValue(99)).isFalse();

		assertThat(map.replace("a", 10)).isEqualTo(2);
		assertThat(map.replace("zzz", 10)).isNull();
		assertThat(map.replace("a", 10, 11)).isTrue();
		assertThat(map.replace("a", 10, 12)).isFalse();
		assertThat(map.replace("zzz", 1, 2)).isFalse();

		assertThat(map.remove("b", 5)).isFalse();
		assertThat(map.remove("b", 4)).isTrue();
		assertThat(map.remove("a")).isEqualTo(11);
		assertThat(map.remove("a")).isNull();
		assertThat(map.isEmpty()).isTrue();
	}

	@Test
	public void nullHandling() {
		ConcurrentReferenceHashMap<String, Integer> map = strongMap();
		assertThatThrownBy(() -> map.put("a", null)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> map.get(null)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> map.containsValue(null)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> map.contains(null)).isInstanceOf(NullPointerException.class);
	}

	@Test
	public void invalidConstructorArguments() {
		ConcurrentReferenceHashMap.ReferenceType s = ConcurrentReferenceHashMap.ReferenceType.STRONG;
		assertThatThrownBy(() -> new ConcurrentReferenceHashMap<String, String>(16, 0f, 1, s, s, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ConcurrentReferenceHashMap<String, String>(-1, 0.75f, 1, s, s, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ConcurrentReferenceHashMap<String, String>(16, 0.75f, 0, s, s, null))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	public void otherConstructors() {
		assertThat(new ConcurrentReferenceHashMap<String, String>().isEmpty()).isTrue();
		assertThat(new ConcurrentReferenceHashMap<String, String>(5).isEmpty()).isTrue();
		assertThat(new ConcurrentReferenceHashMap<String, String>(5, 0.5f).isEmpty()).isTrue();
		assertThat(new ConcurrentReferenceHashMap<String, String>(
				5,
				ConcurrentReferenceHashMap.ReferenceType.SOFT,
				ConcurrentReferenceHashMap.ReferenceType.WEAK).isEmpty()).isTrue();

		Map<String, String> src = new HashMap<>();
		src.put("x", "1");
		src.put("y", "2");
		ConcurrentReferenceHashMap<String, String> copy = new ConcurrentReferenceHashMap<>(src);
		assertThat(copy.size()).isEqualTo(2);
		assertThat(copy.get("x")).isEqualTo("1");
		assertThat(copy.get("y")).isEqualTo("2");
	}

	@Test
	public void putAllAndClear() {
		ConcurrentReferenceHashMap<String, Integer> map = strongMap();
		Map<String, Integer> src = new HashMap<>();
		for (int i = 0; i < 100; i++) {
			src.put("k" + i, i);
		}
		map.putAll(src);
		assertThat(map.size()).isEqualTo(100);
		for (int i = 0; i < 100; i++) {
			assertThat(map.get("k" + i)).isEqualTo(i);
		}
		map.clear();
		assertThat(map.size()).isEqualTo(0);
		assertThat(map.isEmpty()).isTrue();
		assertThat(map.get("k1")).isNull();
	}

	@Test
	public void rehashKeepsAllEntries() {
		ConcurrentReferenceHashMap<Integer, Integer> map = new ConcurrentReferenceHashMap<>(
				1, 0.75f, 1,
				ConcurrentReferenceHashMap.ReferenceType.STRONG,
				ConcurrentReferenceHashMap.ReferenceType.STRONG,
				null);
		for (int i = 0; i < 1000; i++) {
			map.put(i, i * 2);
		}
		assertThat(map.size()).isEqualTo(1000);
		for (int i = 0; i < 1000; i++) {
			assertThat(map.get(i)).isEqualTo(i * 2);
		}
	}

	@Test
	public void iterationViews() {
		ConcurrentReferenceHashMap<String, Integer> map = strongMap();
		map.put("a", 1);
		map.put("b", 2);
		map.put("c", 3);

		assertThat(new TreeSet<>(map.keySet())).containsExactly("a", "b", "c");
		assertThat(new TreeSet<>(map.values())).containsExactly(1, 2, 3);
		Map<String, Integer> copy = new TreeMap<>();
		for (Map.Entry<String, Integer> e : map.entrySet()) {
			copy.put(e.getKey(), e.getValue());
		}
		assertThat(copy).containsOnlyKeys("a", "b", "c");
		assertThat(copy.get("b")).isEqualTo(2);

		List<String> keys = new ArrayList<>();
		Enumeration<String> ke = map.keys();
		while (ke.hasMoreElements()) {
			keys.add(ke.nextElement());
		}
		Collections.sort(keys);
		assertThat(keys).containsExactly("a", "b", "c");

		List<Integer> vals = new ArrayList<>();
		Enumeration<Integer> ve = map.elements();
		while (ve.hasMoreElements()) {
			vals.add(ve.nextElement());
		}
		Collections.sort(vals);
		assertThat(vals).containsExactly(1, 2, 3);

		assertThat(map.keySet().contains("a")).isTrue();
		assertThat(map.keySet().contains("zz")).isFalse();
		assertThat(map.keySet().size()).isEqualTo(3);
		assertThat(map.values().contains(2)).isTrue();
		assertThat(map.values().size()).isEqualTo(3);
		assertThat(map.entrySet().size()).isEqualTo(3);
	}

	@Test
	public void viewMutation() {
		ConcurrentReferenceHashMap<String, Integer> map = strongMap();
		map.put("a", 1);
		map.put("b", 2);
		map.put("c", 3);

		assertThat(map.keySet().remove("a")).isTrue();
		assertThat(map.keySet().remove("a")).isFalse();
		assertThat(map.containsKey("a")).isFalse();

		Iterator<Integer> it = map.values().iterator();
		assertThatThrownBy(it::remove).isInstanceOf(IllegalStateException.class);
		it.next();
		it.remove();
		assertThat(map.size()).isEqualTo(1);

		map.clear();
		map.put("q", 5);
		Map.Entry<String, Integer> entry = map.entrySet().iterator().next();
		assertThat(entry.getKey()).isEqualTo("q");
		assertThat(entry.getValue()).isEqualTo(5);
		assertThat(entry.setValue(6)).isEqualTo(5);
		assertThat(map.get("q")).isEqualTo(6);
		assertThatThrownBy(() -> entry.setValue(null)).isInstanceOf(NullPointerException.class);
		assertThat(entry.toString()).isEqualTo("q=6");
		assertThat(entry.hashCode()).isEqualTo("q".hashCode() ^ 6);
		assertThat(entry.equals(new java.util.AbstractMap.SimpleEntry<>("q", 6))).isTrue();
		assertThat(entry.equals(new java.util.AbstractMap.SimpleEntry<>("q", 7))).isFalse();
		assertThat(entry.equals("q=6")).isFalse();

		map.entrySet().clear();
		assertThat(map.isEmpty()).isTrue();
	}

	@Test
	public void simpleEntry() {
		ConcurrentReferenceHashMap.SimpleEntry<String, Integer> e =
				new ConcurrentReferenceHashMap.SimpleEntry<>("k", 1);
		ConcurrentReferenceHashMap.SimpleEntry<String, Integer> copy =
				new ConcurrentReferenceHashMap.SimpleEntry<>(e);
		assertThat(copy.getKey()).isEqualTo("k");
		assertThat(copy.getValue()).isEqualTo(1);
		assertThat(copy).isEqualTo(e);
		assertThat(copy.setValue(2)).isEqualTo(1);
		assertThat(copy).isNotEqualTo(e);
		ConcurrentReferenceHashMap.SimpleEntry<String, Integer> nulls =
				new ConcurrentReferenceHashMap.SimpleEntry<>(null, null);
		assertThat(nulls.hashCode()).isEqualTo(0);
		assertThat(nulls.toString()).isEqualTo("null=null");
		assertThat(nulls).isEqualTo(new ConcurrentReferenceHashMap.SimpleEntry<String, Integer>(null, null));
	}

	@Test
	public void identityComparisons() {
		ConcurrentReferenceHashMap<String, Integer> map = new ConcurrentReferenceHashMap<>(
				16, 0.75f, 2,
				ConcurrentReferenceHashMap.ReferenceType.STRONG,
				ConcurrentReferenceHashMap.ReferenceType.STRONG,
				EnumSet.of(ConcurrentReferenceHashMap.Option.IDENTITY_COMPARISONS));
		String k1 = new String("key");
		String k2 = new String("key");
		map.put(k1, 1);
		assertThat(map.get(k1)).isEqualTo(1);
		assertThat(map.get(k2)).isNull();
		map.put(k2, 2);
		assertThat(map.size()).isEqualTo(2);
	}

	@Test
	public void equalityComparisonsByDefault() {
		ConcurrentReferenceHashMap<String, Integer> map = strongMap();
		map.put(new String("key"), 1);
		assertThat(map.get(new String("key"))).isEqualTo(1);
	}

	@Test
	public void weakAndSoftReferenceTypesWorkWhileReferenced() {
		for (ConcurrentReferenceHashMap.ReferenceType type :
				Arrays.asList(ConcurrentReferenceHashMap.ReferenceType.WEAK,
				              ConcurrentReferenceHashMap.ReferenceType.SOFT)) {
			ConcurrentReferenceHashMap<String, String> map =
					new ConcurrentReferenceHashMap<>(16, 0.75f, 2, type, type, null);
			String key = new String("k");
			String value = new String("v");
			map.put(key, value);
			assertThat(map.get(key)).isSameAs(value);
			assertThat(map.containsKey(key)).isTrue();
			assertThat(map.containsValue(value)).isTrue();
			assertThat(map.size()).isEqualTo(1);
			assertThat(map.keySet().iterator().next()).isSameAs(key);
			assertThat(map.values().iterator().next()).isSameAs(value);
			map.purgeStaleEntries();
			assertThat(map.size()).isEqualTo(1);
			assertThat(map.remove(key)).isSameAs(value);
			assertThat(map.isEmpty()).isTrue();
		}
	}

	@Test
	public void referenceTypeAndOptionEnums() {
		assertThat(ConcurrentReferenceHashMap.ReferenceType.values())
				.containsExactly(ConcurrentReferenceHashMap.ReferenceType.STRONG,
				                 ConcurrentReferenceHashMap.ReferenceType.WEAK,
				                 ConcurrentReferenceHashMap.ReferenceType.SOFT);
		assertThat(ConcurrentReferenceHashMap.Option.valueOf("IDENTITY_COMPARISONS"))
				.isEqualTo(ConcurrentReferenceHashMap.Option.IDENTITY_COMPARISONS);
	}
}
