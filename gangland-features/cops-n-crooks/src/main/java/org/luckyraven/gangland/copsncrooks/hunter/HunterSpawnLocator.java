package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.npc.entity.EntitySpawner;
import org.luckyraven.keystone.npc.entity.EntitySpawnerPoint;
import org.luckyraven.keystone.npc.entity.SpawnConfigProvider;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.function.Supplier;

/**
 * Finds the out-of-sight ring spot a hunter spawns at (0.22.0, P-HUNT-1): Keystone's {@code findHiddenSpawnLocation}
 * with the three distances of {@code hunters.yml}; every other spawn knob is the cops spawn provider's. It owns no
 * spawner points (the {@link IRepository} is a no-op); only the ring angle is random.
 *
 * @since 0.22.0
 */
public final class HunterSpawnLocator extends EntitySpawner<HunterSpawnLocator.NoPoint> {

	/** The point type the base class insists on; never created. */
	public static final class NoPoint extends EntitySpawnerPoint {

		private NoPoint(int id, Location location) {
			super(id, location);
		}
	}

	/** {@code hunters.yml} distances over the cops spawn provider, which answers everything else. */
	public static final class Config implements SpawnConfigProvider {

		private final Supplier<HunterSettings>       settings;
		private final Supplier<SpawnConfigProvider> cops;

		public Config(Supplier<HunterSettings> settings, Supplier<SpawnConfigProvider> cops) {
			this.settings = settings;
			this.cops     = cops;
		}

		@Override
		public double getMinSpawnDistance() {
			return settings.get().spawn().minDistance();
		}

		@Override
		public double getMaxSpawnDistance() {
			return settings.get().spawn().maxDistance();
		}

		@Override
		public double getPhase1MinDistance() {
			return settings.get().spawn().phase1MinDistance();
		}

		@Override
		public double getSpawnRadiusShrinkStep() {
			return cops.get().getSpawnRadiusShrinkStep();
		}

		@Override
		public int getVerticalSearchRange() {
			return cops.get().getVerticalSearchRange();
		}

		@Override
		public int getSpawnYOffset() {
			return cops.get().getSpawnYOffset();
		}

		@Override
		public double getMaxSpawnYDiff() {
			return cops.get().getMaxSpawnYDiff();
		}

		@Override
		public double getSpawnerMaxYDiff() {
			return cops.get().getSpawnerMaxYDiff();
		}

		@Override
		public int getMinOpenHorizontalSides() {
			return cops.get().getMinOpenHorizontalSides();
		}

		@Override
		public double getSpawnerPreferenceRadius() {
			return cops.get().getSpawnerPreferenceRadius();
		}

		@Override
		public double getVisibilityCheckDistance() {
			return cops.get().getVisibilityCheckDistance();
		}

		@Override
		public int getSpawnPhase1Attempts() {
			return cops.get().getSpawnPhase1Attempts();
		}

		@Override
		public int getSpawnPhase2Attempts() {
			return cops.get().getSpawnPhase2Attempts();
		}
	}

	public HunterSpawnLocator(SpawnConfigProvider config, IRepository<NoPoint> repository) {
		super(config, repository);
	}

	/**
	 * The bean factory: a locator over {@link Config} and a no-op repository (it owns no spawner points), so the
	 * {@code BeanLifecycle} calls of {@link EntitySpawner} (initialize, reload, clear) are harmless.
	 */
	public static HunterSpawnLocator create(Supplier<HunterSettings> settings, Supplier<SpawnConfigProvider> cops) {
		return new HunterSpawnLocator(new Config(settings, cops), noOpRepository());
	}

	/** A spot Min_Distance..Max_Distance from the target, out of every player's sight; null when none. */
	@Nullable
	public Location locate(Player target) {
		try {
			return findHiddenSpawnLocation(target, loc -> true);
		} catch (IllegalStateException exception) {
			// cops.yml is mid-reload (HunterModuleConfig's provider supplier says so): no spot this tick, the next one retries
			return null;
		}
	}

	/** Whether the spot is out of sight of every online player. */
	public boolean unseenByAll(Location at) {
		// ponytail: players x retirees x per-player line-of-sight work, every tick; isOutOfSight is Keystone's, so the
		// per-world part cannot be hoisted from here. Cap the posse size, or move the check upstream, if it shows in a profile
		for (Player player : Bukkit.getOnlinePlayers()) {
			if (!isOutOfSight(at, player)) {
				return false;
			}
		}
		return true;
	}

	@Override
	protected NoPoint createSpawnerPoint(int id, Location location) {
		return new NoPoint(id, location);
	}

	@SuppressWarnings("unchecked")
	private static IRepository<NoPoint> noOpRepository() {
		return (IRepository<NoPoint>) Proxy.newProxyInstance(IRepository.class.getClassLoader(),
		                                                     new Class<?>[]{IRepository.class},
		                                                     (proxy, method, args) -> emptyAnswer(method.getReturnType()));
	}

	/** An empty collection for any collection type, zero/false for a primitive, else null (void, objects). */
	@Nullable
	private static Object emptyAnswer(Class<?> returnType) {
		if (Collection.class.isAssignableFrom(returnType)) {
			// ponytail: only List- and Set-compatible return types; a concrete exotic collection would ClassCastException
			return returnType.isAssignableFrom(ArrayList.class) ? new ArrayList<>() : new HashSet<>();
		}
		if (returnType.isPrimitive() && returnType != void.class) {
			return Array.get(Array.newInstance(returnType, 1), 0);
		}
		return null;
	}
}
