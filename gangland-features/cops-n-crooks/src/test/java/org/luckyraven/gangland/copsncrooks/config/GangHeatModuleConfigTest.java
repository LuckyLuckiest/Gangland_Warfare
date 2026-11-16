package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMeter;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMessages;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatMessages.Key;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.GangHeatSettings;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.RaidService;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup;
import org.luckyraven.gangland.copsncrooks.wanted.gangheat.TurfOwnerLookup.TurfPlace;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.Wanted;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.data.gang.GangMembershipView;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.gangland.data.region.RegionProvider;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.testkit.PluginMocks;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link GangHeatModuleConfig} (0.22.0): the beans of gang heat and the live hooks that turn the raid service's decisions
 * into wanted levels (cause RAID), gang chat lines and a paused turf income.
 */
@DisplayName("GangHeatModuleConfig - beans and live hooks")
class GangHeatModuleConfigTest {

	private static final int GANG = 7;

	private static final TurfPlace EAST = new TurfPlace(1, GANG, "Eastside");

	@TempDir
	Path tempDir;

	private final UUID alice = UUID.randomUUID();
	private final UUID bob   = UUID.randomUUID();
	private final Map<UUID, Player> online = new java.util.HashMap<>();

	private GangMembership        gangs;
	private TurfOwnerLookup       lookup;
	private UserManager<Player>   users;
	private GangHeatMessages      messages;
	private final List<long[]>   paused = new java.util.ArrayList<>();
	private RaidService.Hooks     hooks;
	private Player                alicePlayer;
	private Wanted                aliceWanted;
	private List<PlaceRegion>     regions;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		regions = new java.util.ArrayList<>();
		regions.add(new PlaceRegion("turf:1", "Eastside", "world", RegionShape.Cuboid.column(0, 0, 100, 100), GANG,
		                            Set.of(PlaceRegion.TAG_TURF)));
		PlaceNames places = new PlaceNames();
		places.register(new RegionProvider() {
			@Override
			public String source() {
				return "test";
			}

			@Override
			public List<PlaceRegion> regionsAt(Location at) {
				return regions;
			}
		});
		lookup = new TurfOwnerLookup(places);

		gangs = new GangMembership();
		gangs.install(new GangMembershipView() {
			@Override
			public int gangIdOf(UUID uuid) {
				return uuid.equals(alice) || uuid.equals(bob) ? GANG : -1;
			}

			@Override
			public boolean gangsAllied(int a, int b) {
				return false;
			}

			@Override
			public Optional<String> nameOf(int gangId) {
				return Optional.empty();
			}

			@Override
			public List<UUID> membersOf(int gangId) {
				return gangId == GANG ? List.of(alice, bob) : List.of();
			}
		});

		users       = mock(UserManager.class);
		messages    = mock(GangHeatMessages.class);
		when(messages.format(any(Key.class), any())).thenReturn("line");

		alicePlayer = mock(Player.class);
		when(alicePlayer.getUniqueId()).thenReturn(alice);
		online.put(alice, alicePlayer);

		aliceWanted = mock(Wanted.class);
		User<Player> aliceUser = mock(User.class);
		when(aliceUser.getWanted()).thenReturn(aliceWanted);
		when(users.getUser(alicePlayer)).thenReturn(aliceUser);

		hooks = GangHeatModuleConfig.hooks(gangs, lookup, users, messages,
		                                   (turfId, until) -> paused.add(new long[]{turfId, until}), online::get);
	}

	private GangHeatModuleConfig config() {
		return new GangHeatModuleConfig(mock(JavaPlugin.class), mock(DependencyContainer.class));
	}

	private FileManager fileManagerWith(String name, String yaml) throws IOException {
		JavaPlugin  plugin  = PluginMocks.plugin(tempDir);
		FileManager manager = new FileManager(plugin);
		Path        file    = tempDir.resolve(name);
		Files.writeString(file, yaml, StandardCharsets.UTF_8);
		manager.addFile(new FileHandler(plugin, file.toFile()), false);
		return manager;
	}

	@Test
	@DisplayName("onlineMembers lists the gang's members that are online, no offline one")
	void onlineMembersSkipsOfflineMembers() {
		assertEquals(List.of(alice), hooks.onlineMembers(GANG));
		assertEquals(List.of(), hooks.onlineMembers(99));
	}

	@Test
	@DisplayName("gangOf answers from the gang membership holder, -1 for a stranger")
	void gangOfUsesMembership() {
		assertEquals(GANG, hooks.gangOf(alice));
		assertEquals(-1, hooks.gangOf(UUID.randomUUID()));
	}

	@Test
	@DisplayName("inside is true when the player stands in the owned turf of that number, false in another turf, in none or offline")
	void insideComparesTheTurfNumber() {
		Location here = mock(Location.class);
		World    world = mock(World.class);
		when(world.getName()).thenReturn("world");
		when(here.getWorld()).thenReturn(world);
		when(alicePlayer.getLocation()).thenReturn(here);

		assertTrue(hooks.inside(alice, 1));
		assertFalse(hooks.inside(alice, 2));
		assertFalse(hooks.inside(bob, 1), "bob is offline");

		regions.clear();
		assertFalse(hooks.inside(alice, 1));
	}

	@Test
	@DisplayName("P-JAIL-5: a jailed member standing in the owned turf is not inside, so no raid raises him")
	void insideIsFalseForAJailedMember() {
		Location here  = mock(Location.class);
		World    world = mock(World.class);
		when(world.getName()).thenReturn("world");
		when(here.getWorld()).thenReturn(world);
		when(alicePlayer.getLocation()).thenReturn(here);

		RaidService.Hooks jailedHooks = GangHeatModuleConfig.hooks(gangs, lookup, users, messages, (t, u) -> {
		}, online::get, p -> p == alicePlayer, u -> {
		});

		assertFalse(jailedHooks.inside(alice, 1));
		assertTrue(hooks.inside(alice, 1), "the 6-arg factory treats nobody as jailed");
	}

	@Test
	@DisplayName("a RAID raise that took effect starts the safety-net decay clock; an unchanged level starts nothing")
	void raiseWantedStartsTheDecayClock() {
		List<User<Player>> started = new java.util.ArrayList<>();
		RaidService.Hooks  clocked = GangHeatModuleConfig.hooks(gangs, lookup, users, messages, (t, u) -> {
		}, online::get, p -> false, started::add);

		when(aliceWanted.getLevel()).thenReturn(0, 2);
		clocked.raiseWanted(alice, 2);
		assertEquals(1, started.size(), "raised 0 -> 2 starts the clock once");

		when(aliceWanted.getLevel()).thenReturn(2, 2);
		clocked.raiseWanted(alice, 2);
		assertEquals(1, started.size(), "a level that did not change starts nothing");
	}

	@Test
	@DisplayName("wantedLevel reads the player's stars; an offline or unloaded player has none")
	void wantedLevelReadsTheUser() {
		when(aliceWanted.getLevel()).thenReturn(3);

		assertEquals(3, hooks.wantedLevel(alice));
		assertEquals(0, hooks.wantedLevel(bob));

		Player carolPlayer = mock(Player.class);
		UUID   carol       = UUID.randomUUID();
		online.put(carol, carolPlayer);
		assertEquals(0, hooks.wantedLevel(carol), "no user loaded for carol");
	}

	@Test
	@DisplayName("raiseWanted sets the stars through the Wanted entry point with cause RAID; an offline player is a no-op")
	void raiseWantedUsesCauseRaid() {
		hooks.raiseWanted(alice, 2);
		verify(aliceWanted).setLevel(2, WantedCause.RAID);

		hooks.raiseWanted(bob, 2);
		verify(aliceWanted, never()).setLevel(2, WantedCause.UNKNOWN);
	}

	@Test
	@DisplayName("announce sends the formatted line with %turf% to every online member of the gang only")
	void announceTellsOnlineMembers() {
		when(messages.format(Key.RAID_START, Map.of("turf", "Eastside"))).thenReturn("Police raid on Eastside!");

		hooks.announce(GANG, Key.RAID_START, EAST);

		verify(alicePlayer).sendMessage("Police raid on Eastside!");
	}

	@Test
	@DisplayName("pauseIncome forwards the turf number and the until time to the income pause callback (the turf distributor's)")
	void pauseIncomeReachesTheDistributor() {
		hooks.pauseIncome(1, 123_456L);

		assertEquals(1, paused.size());
		assertEquals(1L, paused.get(0)[0]);
		assertEquals(123_456L, paused.get(0)[1]);
	}

	@Test
	@DisplayName("gangHeatSettings reads gang_heat.yml through the FileManager")
	void settingsBeanReadsTheFile() throws IOException {
		FileManager manager = fileManagerWith("gang_heat.yml", "Gang_Heat:\n   Raid_At: 900\n");

		GangHeatSettings.Source source = config().gangHeatSettings(manager);

		assertEquals(900, source.get().raidAt());
	}

	@Test
	@DisplayName("gangHeatMessages builds the messages over gang_heat_messages.yml")
	void messagesBean() throws IOException {
		FileManager manager = fileManagerWith("gang_heat_messages.yml", "Raid_Start: \"&cRaid on %turf%\"\n");

		GangHeatMessages built = config().gangHeatMessages(manager);

		assertTrue(built.format(Key.RAID_START, Map.of("turf", "Docks")).contains("Raid on Docks"));
	}

	@Test
	@DisplayName("turfOwnerLookup is built over the PlaceNames bean and resolves an owned turf")
	void lookupBean() {
		PlaceNames places = new PlaceNames();
		places.register(new RegionProvider() {
			@Override
			public String source() {
				return "test";
			}

			@Override
			public List<PlaceRegion> regionsAt(Location at) {
				return regions;
			}
		});
		Location here  = mock(Location.class);
		World    world = mock(World.class);
		when(world.getName()).thenReturn("world");
		when(here.getWorld()).thenReturn(world);

		assertEquals(Optional.of(EAST), config().turfOwnerLookup(places).at(here));
	}

	@Test
	@DisplayName("gangHeatMeter warns the owner gang with Heat_Warning when a turf climbs past 75% of Raid_At")
	void meterBeanWarnsTheOwnerGang() {
		RaidService.Hooks mocked = mock(RaidService.Hooks.class);
		GangHeatSettings.Source source = new GangHeatSettings.Source(
				new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 2, 180, 10, 60));

		GangHeatMeter meter = config().gangHeatMeter(source, mocked);
		meter.add(EAST, 1200);

		verify(mocked).announce(GANG, Key.HEAT_WARNING, EAST);
	}

	@Test
	@DisplayName("raidService is built over the hooks and the meter: a hot turf with nobody on it becomes a pending raid")
	void raidServiceBean() {
		RaidService.Hooks mocked = mock(RaidService.Hooks.class);
		when(mocked.onlineMembers(GANG)).thenReturn(List.of());
		GangHeatSettings.Source source = new GangHeatSettings.Source(
				new GangHeatSettings(true, 1.0, 1500, 10, 0.75, 2, 180, 10, 60));
		GangHeatMeter meter = config().gangHeatMeter(source, mocked);

		RaidService service = config().raidService(source, meter, mocked);
		meter.add(EAST, 2000);
		service.onHeat(EAST);

		assertEquals(Optional.of(RaidService.State.PENDING), service.stateOf(1));
	}

	@Test
	@DisplayName("startRaids is the @PostConstruct that starts the RaidService bean on the plugin")
	void startRaidsStartsTheService() throws NoSuchMethodException {
		JavaPlugin          plugin    = mock(JavaPlugin.class);
		DependencyContainer container = mock(DependencyContainer.class);
		RaidService         service   = mock(RaidService.class);
		when(container.getInstance(RaidService.class)).thenReturn(service);

		new GangHeatModuleConfig(plugin, container).startRaids();

		verify(service).start(plugin);
		Method method = GangHeatModuleConfig.class.getMethod("startRaids");
		assertNotNull(method.getAnnotation(PostConstruct.class), "startRaids lacks @PostConstruct");
	}
}
