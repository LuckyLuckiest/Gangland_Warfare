package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.npc.entity.EntitySpawner;
import org.luckyraven.keystone.npc.entity.EntitySpawnerPoint;
import org.luckyraven.keystone.npc.entity.SpawnConfigProvider;
import org.luckyraven.keystone.persistence.repository.IRepository;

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

		private final Supplier<HunterSettings>      settings;
		private final Supplier<SpawnConfigProvider> cops;

		public Config(Supplier<HunterSettings> settings, Supplier<SpawnConfigProvider> cops) {
			this.settings = settings;
			this.cops     = cops;
		}

		@Override
		public double getMinSpawnDistance() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public double getMaxSpawnDistance() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public double getPhase1MinDistance() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public double getSpawnRadiusShrinkStep() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public int getVerticalSearchRange() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public int getSpawnYOffset() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public double getMaxSpawnYDiff() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public double getSpawnerMaxYDiff() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public int getMinOpenHorizontalSides() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public double getSpawnerPreferenceRadius() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public double getVisibilityCheckDistance() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public int getSpawnPhase1Attempts() {
			throw new UnsupportedOperationException("TDD stub");
		}

		@Override
		public int getSpawnPhase2Attempts() {
			throw new UnsupportedOperationException("TDD stub");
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
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A spot Min_Distance..Max_Distance from the target, out of every player's sight; null when none. */
	@Nullable
	public Location locate(Player target) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Whether the spot is out of sight of every online player. */
	public boolean unseenByAll(Location at) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	protected NoPoint createSpawnerPoint(int id, Location location) {
		return new NoPoint(id, location);
	}
}
