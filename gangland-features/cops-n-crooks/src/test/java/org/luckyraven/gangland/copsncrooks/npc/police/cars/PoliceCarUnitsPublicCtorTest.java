package org.luckyraven.gangland.copsncrooks.npc.police.cars;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T-1055/T-1056 lessons applied to {@link PoliceCarUnits} up front: it has ONE constructor and it is public (every
 * other test builds the unit through it, so a dropped {@code handlerOf}/{@code horseOf} turns them red), and that
 * constructor links in a class loader that has no {@code net.citizensnpcs} class at all (a server without Citizens).
 */
@DisplayName("PoliceCarUnits public constructor (T-1055, T-1056 shape)")
class PoliceCarUnitsPublicCtorTest {

	@Test
	@DisplayName("publicCtor_isTheOnlyConstructor: exactly one constructor, public, of the ten seam parameters")
	void publicCtor_isTheOnlyConstructor() {
		assertEquals(1, PoliceCarUnits.class.getDeclaredConstructors().length);
		Constructor<?> ctor = PoliceCarUnits.class.getDeclaredConstructors()[0];
		assertTrue(Modifier.isPublic(ctor.getModifiers()));
		assertEquals(10, ctor.getParameterCount());
		assertEquals(Supplier.class, ctor.getParameterTypes()[1]);
		assertEquals(ToIntFunction.class, ctor.getParameterTypes()[4]);
		assertEquals(LongSupplier.class, ctor.getParameterTypes()[5]);
		assertEquals(Supplier.class, ctor.getParameterTypes()[6]);
		assertEquals(Predicate.class, ctor.getParameterTypes()[7]);
		assertEquals(Predicate.class, ctor.getParameterTypes()[8]);
		assertEquals(BiPredicate.class, ctor.getParameterTypes()[9]);
	}

	@Test
	@DisplayName("publicCtor_citizensBlind: the public constructor links without any net.citizensnpcs class")
	void publicCtor_citizensBlind() throws Exception {
		try (URLClassLoader blind = citizensBlind()) {
			Class<?> type = Class.forName(PoliceCarUnits.class.getName(), true, blind);
			Class<?>[] sig = new Class<?>[]{
					Class.forName("org.bukkit.plugin.java.JavaPlugin", false, blind), Supplier.class,
					Class.forName("org.luckyraven.gangland.copsncrooks.npc.police.CopManager", false, blind),
					Class.forName("org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager", false, blind),
					ToIntFunction.class, LongSupplier.class, Supplier.class, Predicate.class, Predicate.class,
					BiPredicate.class};
			Object[] args = new Object[sig.length];
			assertDoesNotThrow(() -> {
				try {
					type.getConstructor(sig).newInstance(args);
				} catch (InvocationTargetException e) {
					throw e.getCause();
				}
			});
		}
	}

	private static URLClassLoader citizensBlind() {
		List<URL> urls = new ArrayList<>();
		for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
			try {
				urls.add(new File(entry).toURI().toURL());
			} catch (MalformedURLException ignored) {
				// not a path segment, skipped like the JVM would
			}
		}
		return new URLClassLoader(urls.toArray(new URL[0]), ClassLoader.getPlatformClassLoader()) {
			@Override
			protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
				if (name.startsWith("net.citizensnpcs.")) {
					throw new ClassNotFoundException(name);
				}
				return super.loadClass(name, resolve);
			}
		};
	}
}
