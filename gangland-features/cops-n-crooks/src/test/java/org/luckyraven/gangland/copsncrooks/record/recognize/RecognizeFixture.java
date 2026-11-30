package org.luckyraven.gangland.copsncrooks.record.recognize;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.Wanted;
import org.luckyraven.gangland.data.region.PlaceNames;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Shared setup of the 0.22.0 recognized lane: one record holder ("Steve") standing at the origin of a mocked world, the
 * spec's {@code record.yml} values (never {@code RecordSettings.DEFAULT}, so a test fails on its own assertion while the
 * skeleton is neutral), a movable clock, a real {@link org.luckyraven.gangland.copsncrooks.record.CriminalRecord}, mocked
 * users, messages and cops. Message text is {@code "TITLE:<district>"} / {@code "DOA:<district>"}.
 */
final class RecognizeFixture {

	static final UUID STEVE = RecordFixture.STEVE;
	static final UUID ALEX  = RecordFixture.ALEX;

	final RecordFixture                fx       = new RecordFixture();
	final AtomicLong                   clock    = new AtomicLong(RecordFixture.T0);
	final World                        world    = RecordFixture.world("world");
	final JavaPlugin                   plugin   = mock(JavaPlugin.class);
	@SuppressWarnings("unchecked")
	final UserManager<Player>          users    = mock(UserManager.class);
	final RecordMessages               messages = mock(RecordMessages.class);
	final List<Player>                 online   = new ArrayList<>();
	final List<CopNpc>                 cops     = new ArrayList<>();

	Player player;
	User<Player> user;
	Wanted wanted;
	PlaceNames places = RecordFixture.placesWith(RecordFixture.district("Market", 1000));

	RecognizeFixture() {
		when(messages.format(eq(RecordMessages.Key.RECOGNIZED_TITLE), anyMap())).thenAnswer(
				invocation -> "TITLE:" + ((Map<?, ?>) invocation.getArgument(1)).get("district"));
		when(messages.format(eq(RecordMessages.Key.DEAD_OR_ALIVE_MESSAGE), anyMap())).thenAnswer(
				invocation -> "DOA:" + ((Map<?, ?>) invocation.getArgument(1)).get("district"));
		when(world.rayTraceBlocks(any(Location.class), any(Vector.class), anyDouble(), any(FluidCollisionMode.class),
		                          anyBoolean())).thenReturn(null);
		player = addPlayer(STEVE, "Steve", 0.0, 0);
		user   = userOf(player, 0);
		wanted = user.getWanted();
	}

	/** An online player standing {@code x} blocks east of the origin; its user is not registered until {@link #userOf}. */
	Player addPlayer(UUID id, String name, double x, int level) {
		Player created = mock(Player.class);
		when(created.getUniqueId()).thenReturn(id);
		when(created.getName()).thenReturn(name);
		when(created.isValid()).thenReturn(true);
		when(created.getWorld()).thenReturn(world);
		when(created.getLocation()).thenReturn(new Location(world, x, 64, 0));
		when(created.getEyeLocation()).thenReturn(new Location(world, x, 65.6, 0));
		online.add(created);
		return created;
	}

	/** Registers a user with a wanted record at {@code level} stars for {@code who}. */
	@SuppressWarnings("unchecked")
	User<Player> userOf(Player who, int level) {
		User<Player> created = mock(User.class);
		Wanted       stars   = mock(Wanted.class);
		setLevel(stars, level);
		when(created.getWanted()).thenReturn(stars);
		when(users.getUser(who)).thenReturn(created);
		return created;
	}

	static void setLevel(Wanted stars, int level) {
		when(stars.getLevel()).thenReturn(level);
		when(stars.isWanted()).thenReturn(level > 0);
	}

	/** Writes one crime of {@code heat} (bounty = heat x 10) for Steve in {@code district} and returns the bounty. */
	long crime(String district, int heat) {
		fx.record.write(STEVE, "Kill_Cop", heat, district);
		return heat * 10L;
	}

	/** A live cop whose eyes are {@code x} blocks east of the origin, in {@code in}. */
	CopNpc cop(String callsign, double x, World in) {
		CopNpc       cop    = mock(CopNpc.class);
		LivingEntity entity = mock(LivingEntity.class);
		when(entity.getWorld()).thenReturn(in);
		when(entity.getLocation()).thenReturn(new Location(in, x, 64, 0));
		when(entity.getEyeLocation()).thenReturn(new Location(in, x, 65.6, 0));
		when(cop.getEntity()).thenReturn(entity);
		when(cop.isValid()).thenReturn(true);
		when(cop.getCallsign()).thenReturn(callsign);
		return cop;
	}

	/** Makes {@code cop}'s combat-forced flag stateful, the way the real setter and getter behave. */
	static AtomicBoolean statefulFlag(CopNpc cop) {
		AtomicBoolean flag = new AtomicBoolean(false);
		doAnswer(invocation -> {
			flag.set(invocation.getArgument(0));
			return null;
		}).when(cop).setCombatForced(anyBoolean());
		when(cop.isCombatForced()).thenAnswer(invocation -> flag.get());
		return flag;
	}

	/** Every line of sight from now on is blocked by a wall. */
	void wallBetween() {
		when(world.rayTraceBlocks(any(Location.class), any(Vector.class), anyDouble(), any(FluidCollisionMode.class),
		                          anyBoolean())).thenReturn(mock(RayTraceResult.class));
	}
}
