package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolFixture;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.station.Station;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Shared mocks of the 0.22.0 transport tests: a world (via {@link PatrolFixture}), a handcuffed prisoner at (0, 0), a
 * station with a jail at (100, 0), a spawner that hands out stateful leg-cop mocks at (2, 2), and recorders for the
 * three exits of {@link TransportService}. Close in {@code @AfterEach}.
 */
public final class TransportFixture implements AutoCloseable {

	/** Explicit values, not {@link TransportSettings#DEFAULT}, so a test never depends on the shipped defaults. */
	public static final TransportSettings SETTINGS = new TransportSettings(true, 2, 4.0, 300.0, 180, true, 10);

	public final PatrolFixture          fx          = new PatrolFixture();
	public final JavaPlugin             plugin      = mock(JavaPlugin.class);
	public final StationRegistry        stations    = mock(StationRegistry.class);
	public final CopSpawnManager        spawner     = mock(CopSpawnManager.class);
	public final NpcMarkManager         marks       = mock(NpcMarkManager.class);
	public final DetainmentRegistry     registry    = mock(DetainmentRegistry.class);
	public final DetainmentService      detainment  = mock(DetainmentService.class);
	public final TransportAlerts        alerts      = mock(TransportAlerts.class);
	public final TransportMessages      messages    = mock(TransportMessages.class);
	public final Map<UUID, Player>      online      = new HashMap<>();
	public final Map<UUID, DetainedPlayer> detained = new HashMap<>();
	/** Every cop the spawner handed out, in order. */
	public final List<CopNpc>           spawned     = new ArrayList<>();
	public final List<Player>           committed   = new ArrayList<>();
	public final List<Player>           handedBack  = new ArrayList<>();
	public final List<Object[]>         released    = new ArrayList<>();
	public final List<String>           sent        = new ArrayList<>();

	public TransportSettings settings = SETTINGS;
	public boolean           citizens = true;
	public Location          spot;
	public Player            prisoner;
	public DetainedPlayer    row;
	public Station           station;
	public Location          stationAt;

	public TransportFixture() {
		spot      = fx.at(2, 2);
		stationAt = fx.at(100, 0);
		station   = station(7, "Northside Station", stationAt, 3);
		prisoner  = player(0, 0);
		row       = new DetainedPlayer(prisoner.getUniqueId(), null, DetainmentState.HANDCUFFED);
		row.setWantedAtArrest(3);
		detained.put(prisoner.getUniqueId(), row);

		when(registry.getDetainedPlayers()).thenReturn(detained);
		when(detainment.isHandcuffed(any(Player.class))).thenReturn(true);
		when(stations.all()).thenReturn(List.of(station));
		when(spawner.unwatchedNear(any(Location.class))).thenReturn(spot);
		when(spawner.getTierForWantedLevel(anyInt())).thenAnswer(inv -> inv.getArgument(0));
		when(spawner.spawnAtLocation(any(), anyInt(), anyBoolean())).thenAnswer(inv -> {
			Location at  = inv.getArgument(0);
			CopNpc   cop = fx.cop(CopState.IDLE, at.getX(), at.getZ(), at);
			spawned.add(cop);
			return cop;
		});
		when(messages.format(any(), any())).thenAnswer(inv -> inv.getArgument(0) + ":" + inv.getArgument(1));
	}

	/** (x, 64, z) in the fixture's world. */
	public Location at(double x, double z) {
		return fx.at(x, z);
	}

	/** A station with {@code jailId} (null: no jail) anchored at {@code at}. */
	public Station station(int id, String name, Location at, Integer jailId) {
		Station made = mock(Station.class);
		when(made.getId()).thenReturn(id);
		when(made.getName()).thenReturn(name);
		when(made.getLocation()).thenReturn(at);
		when(made.getJailId()).thenReturn(jailId);
		return made;
	}

	/** An online player at (x, 64, z) that records chat lines into {@link #sent}; registered in {@link #online}. */
	public Player player(double x, double z) {
		Player made = fx.player(x, z);
		online.put(made.getUniqueId(), made);
		org.mockito.Mockito.doAnswer(inv -> {
			sent.add(made.getUniqueId() + ":" + inv.getArgument(0));
			return null;
		}).when(made).sendMessage(org.mockito.ArgumentMatchers.anyString());
		return made;
	}

	/**
	 * Makes the spawner hand out the escort spawn spot at (x, 64, z) instead of the default one at (2, 2); call before
	 * {@code service.start}. 0.23.1 pickup tests use a spot far from the prisoner at (0, 0).
	 */
	public Location farSpawn(double x, double z) {
		return spawnAt(fx.at(x, z));
	}

	/** As {@link #farSpawn}, for a spot given as a {@link Location} (for example in another world). */
	public Location spawnAt(Location where) {
		spot = where;
		when(spawner.unwatchedNear(any(Location.class))).thenReturn(spot);
		return spot;
	}

	/** Moves a cop mock's body to (x, 64, z). */
	public void place(CopNpc cop, double x, double z) {
		LivingEntity body = cop.getEntity();
		when(body.getLocation()).thenReturn(fx.at(x, z));
	}

	/** Moves a player mock to (x, 64, z). */
	public void place(Player player, double x, double z) {
		when(player.getLocation()).thenReturn(fx.at(x, z));
	}

	/**
	 * {@code CopState.TRANSPORTING}, looked up by name: the constant is appended by a green chunk, and a test must not
	 * stop compiling before it exists.
	 */
	public static CopState transporting() {
		for (CopState state : CopState.values()) {
			if (state.name().equals("TRANSPORTING")) {
				return state;
			}
		}
		throw new AssertionError("CopState.TRANSPORTING is missing");
	}

	/** A {@link TransportMessages.Key} by constant name, for the same reason. */
	public static TransportMessages.Key key(String name) {
		for (TransportMessages.Key key : TransportMessages.Key.values()) {
			if (key.name().equals(name)) {
				return key;
			}
		}
		throw new AssertionError("TransportMessages.Key." + name + " is missing");
	}

	public void setOrigin(ArrestOrigin origin) {
		row.setOrigin(origin);
	}

	public TransportService.Exits exits() {
		Consumer<Player> commit = committed::add;
		return new TransportService.Exits(commit, (player, reason) -> released.add(new Object[] {player, reason}),
		                                  handedBack::add);
	}

	public TransportService service() {
		return new TransportService(plugin, () -> settings, stations, spawner, marks, registry, detainment, alerts,
		                            messages, online::get, () -> citizens, () -> fx.clock[0], exits());
	}

	/**
	 * Proves {@code cop} was destroyed exactly once and that the callback it got is the service's
	 * {@code markManager::removeMark}: runs it on a body and checks the mark manager was asked to drop that body.
	 */
	@SuppressWarnings("unchecked")
	public void verifyDestroyedWithMark(CopNpc cop) {
		ArgumentCaptor<Consumer<Entity>> callback = ArgumentCaptor.forClass(Consumer.class);
		verify(cop, times(1)).destroy(callback.capture());
		assertNotNull(callback.getValue(), "destroy() got no despawn callback, so the NPC mark would leak");
		Entity body = mock(Entity.class);
		callback.getValue().accept(body);
		verify(marks).removeMark(body);
	}

	/** The reasons the prisoner was released with, in order. */
	public List<ReleaseReason> releaseReasons() {
		List<ReleaseReason> reasons = new ArrayList<>();
		for (Object[] entry : released) {
			reasons.add((ReleaseReason) entry[1]);
		}
		return reasons;
	}

	@Override
	public void close() {
		fx.close();
	}
}
