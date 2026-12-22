package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.keystone.npc.NpcSupport;
import org.mockito.MockedStatic;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;

/**
 * Gate-fix r1: T-1055 (the public production constructor drops {@code handlerOf}, so a K9 handler is mounted, C-77 and
 * P-MNT-8 dead) and T-1056 (the public constructor's method references name Citizens types, so it throws
 * {@code NoClassDefFoundError} on a server without Citizens).
 */
@DisplayName("MountedUnits public constructor (T-1055, T-1056)")
class MountedUnitsPublicCtorTest {

	@Test
	@DisplayName("T-1055: a cop the handler predicate claims is never mounted, no horse body is created")
	void publicCtor_honoursHandlerPredicate() {
		MountedFixture fx = new MountedFixture();
		CopNpc rider = fx.rider();
		Predicate<CopNpc> handlerOf = cop -> cop == rider;
		MountedUnits units = new MountedUnits(fx.plugin, () -> fx.provider, fx.copManager, fx.spawns, fx.crimes,
		                                      p -> fx.level.get(), location -> fx.turfClaimed.get(), fx.clock::get,
		                                      handlerOf, player -> false);

		try (MockedStatic<NpcSupport> support = mockStatic(NpcSupport.class)) {
			units.tick(fx.target, fx.group);

			support.verify(() -> NpcSupport.create(any(), any()), never());
		}
		assertEquals(false, rider.isMounted());
	}

	@Test
	@DisplayName("T-1056: the public constructor links without any net.citizensnpcs class")
	void publicCtor_citizensBlind() throws Exception {
		try (URLClassLoader blind = citizensBlind()) {
			Class<?> type = Class.forName(MountedUnits.class.getName(), true, blind);
			Class<?>[] sig = new Class<?>[]{
					Class.forName("org.bukkit.plugin.java.JavaPlugin", false, blind), java.util.function.Supplier.class,
					Class.forName("org.luckyraven.gangland.copsncrooks.npc.police.CopManager", false, blind),
					Class.forName("org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager", false, blind),
					Class.forName("org.luckyraven.gangland.crime.CrimeService", false, blind),
					java.util.function.ToIntFunction.class, Predicate.class, java.util.function.LongSupplier.class,
					Predicate.class, Predicate.class};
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
				if (name.startsWith("net.citizensnpcs.")) throw new ClassNotFoundException(name);
				return super.loadClass(name, resolve);
			}
		};
	}
}
