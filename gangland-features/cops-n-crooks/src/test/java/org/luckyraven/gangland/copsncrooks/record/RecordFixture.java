package org.luckyraven.gangland.copsncrooks.record;

import org.bukkit.Location;
import org.bukkit.World;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.gangland.data.region.RegionProvider;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.message.MessageProvider;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Shared test setup of the 0.22.0 record lane: the spec's {@code record.yml} values written out (never read from
 * {@link RecordSettings#DEFAULT}, so a test fails on its own assertion while the skeleton is neutral), a movable clock,
 * a {@link FakeRepository} and a real {@link CriminalRecord}.
 */
public final class RecordFixture {

	public static final long DAY = 86_400_000L;
	public static final long T0  = 1_700_000_000_000L;

	public static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	public static final UUID ALEX  = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

	public final AtomicLong                  clock    = new AtomicLong(T0);
	public final FakeRepository<RecordEntry> repo     = new FakeRepository<>();
	public volatile RecordSettings           settings = spec();
	public final CriminalRecord              record   = new CriminalRecord(repo, () -> settings, clock::get);

	/** The shipped record.yml values of SPEC-0.22.0 section 3. */
	public static RecordSettings spec() {
		return new RecordSettings(true, 10.0, 1000, 10000, 0.25, "City", 8.0, 1.0, 24.0, 120);
	}

	public static RecordSettings with(boolean enabled, double bountyPerHeat, int recognized, int deadOrAlive,
	                                  double cool, double multiplier) {
		return new RecordSettings(enabled, bountyPerHeat, recognized, deadOrAlive, cool, "City", 8.0, multiplier, 24.0,
		                          120);
	}

	/**
	 * Colouring a line reads {@code Settings.moneySymbol} (only a loaded settings.yml sets it) and a COMMAND-style line
	 * reads the command prefix through {@code Messages}: a {@code @BeforeAll} of a test that renders real text calls this
	 * so it never depends on another test class having run first.
	 */
	public static void primeMessageStatics() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		if (field.get(null) == null) {
			field.set(null, "$");
		}
		Messages.init(new MessageProvider() {
			@Override
			public String getString(String path) {
				return path;
			}

			@Override
			public List<String> getStringList(String path) {
				return List.of();
			}
		});
	}

	/** The spec values with only {@code Payoff.Station_Radius} changed. */
	public static RecordSettings withRadius(double stationRadius) {
		return new RecordSettings(true, 10.0, 1000, 10000, 0.25, "City", stationRadius, 1.0, 24.0, 120);
	}

	/** A {@link PlaceNames} that answers one district at every location, plus any extra non-district regions. */
	public static PlaceNames placesWith(PlaceRegion... regions) {
		PlaceNames names = new PlaceNames();
		names.register(new RegionProvider() {
			@Override
			public String source() {
				return "test";
			}

			@Override
			public List<PlaceRegion> regionsAt(Location at) {
				return List.of(regions);
			}
		});
		return names;
	}

	public static PlaceRegion district(String name, double radius) {
		return new PlaceRegion("test:" + name, name, "world", new RegionShape.Sphere(0, 0, 0, radius), PlaceRegion.NO_OWNER,
		                       Set.of(PlaceRegion.TAG_DISTRICT));
	}

	public static PlaceRegion plain(String name, double radius) {
		return new PlaceRegion("test:" + name, name, "world", new RegionShape.Sphere(0, 0, 0, radius), PlaceRegion.NO_OWNER,
		                       Set.of());
	}

	public static World world(String name) {
		World world = mock(World.class);
		when(world.getName()).thenReturn(name);
		return world;
	}
}
