package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.dispatch.Dispatcher;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.EvasionClock;
import org.luckyraven.gangland.copsncrooks.wanted.payroll.PayrollBuffs;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserLookupContract;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.data.region.PlaceRegion;
import org.luckyraven.gangland.data.region.RegionProvider;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.turf.powerups.ActiveBuffManager;
import org.luckyraven.gangland.turf.powerups.EffectType;
import org.luckyraven.gangland.turf.powerups.PowerupRegistry;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 payroll wiring: {@code PayrollModuleConfig} produces {@link PayrollBuffs} and setter-injects its two scales
 * into the dispatcher and the evasion clock (their own bean methods are not edited). Driven with real lookups and mocked
 * collaborators; the scales it installs must read the live buff for the player's position.
 */
@DisplayName("PayrollModuleConfig - bean and setter wiring")
class PayrollModuleConfigTest {

	private static final int OWNER = 5;
	private static final int TURF  = 7;

	private Dispatcher       dispatcher;
	private EvasionClock     clock;
	private ActiveBuffManager buffs;
	private UserLookupContract users;
	private Player           player;
	private Location         inside;
	private PayrollBuffs     payroll;
	private User<Player>     user;
	private GangMembership   membership;
	private PowerupRegistry  registry;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		World world = mock(World.class);
		when(world.getName()).thenReturn("world");
		inside = new Location(world, 5, 64, 5);
		player = mock(Player.class);
		when(player.getLocation()).thenReturn(inside);

		user = mock(User.class);
		when(user.hasGang()).thenReturn(true);
		when(user.getGangId()).thenReturn(OWNER);
		users = mock(UserLookupContract.class);
		when(users.findByPlayer(player)).thenReturn(user);

		buffs = mock(ActiveBuffManager.class);
		when(buffs.effectiveMultiplier(TURF, EffectType.DISPATCH_DELAY)).thenReturn(1.5);
		when(buffs.effectiveMultiplier(TURF, EffectType.SEARCH_ZONE_SCALE)).thenReturn(0.75);

		PlaceNames places = new PlaceNames();
		places.register(new RegionProvider() {
			@Override
			public String source() {
				return "turf";
			}

			@Override
			public List<PlaceRegion> regionsAt(Location at) {
				return List.of(new PlaceRegion("turf:" + TURF, "Turf", "world",
				                               RegionShape.Cuboid.column(0, 0, 20, 20), OWNER,
				                               Set.of(PlaceRegion.TAG_TURF)));
			}
		});

		dispatcher = mock(Dispatcher.class);
		clock      = mock(EvasionClock.class);
		membership = mock(GangMembership.class);
		registry   = new PowerupRegistry();
		payroll    = new PayrollModuleConfig().payrollBuffs(places, users, membership, buffs, registry, dispatcher,
		                                                    clock);
	}

	@Test
	@DisplayName("it stays a CONFIG-phase @Configuration and the payroll bean method is a @Bean")
	void shape() throws Exception {
		assertTrue(PayrollModuleConfig.class.isAnnotationPresent(Configuration.class));
		assertEquals(Phase.CONFIG, PayrollModuleConfig.class.getAnnotation(Configuration.class).phase());
		assertNotNull(PayrollModuleConfig.class.getMethod("payrollBuffs", PlaceNames.class, UserLookupContract.class,
		                                                  GangMembership.class, ActiveBuffManager.class,
		                                                  PowerupRegistry.class, Dispatcher.class, EvasionClock.class)
		                                       .getAnnotation(Bean.class));
	}

	@Test
	@DisplayName("it returns the PayrollBuffs and hands the dispatcher an ETA scale and the clock a radius scale")
	void installsBothScales() {
		assertNotNull(payroll);
		verify(dispatcher).setEtaScale(any());
		verify(clock).setRadiusScale(any());
	}

	@Test
	@DisplayName("the ETA scale reads the member's turf buff at his position: 1.5 for a member standing in the turf")
	void etaScale_readsTheBuffAtThePlayersPosition() {
		ArgumentCaptor<ToDoubleFunction<Player>> scale = ArgumentCaptor.forClass(ToDoubleFunction.class);
		verify(dispatcher).setEtaScale(scale.capture());

		assertEquals(1.5, scale.getValue().applyAsDouble(player));
	}

	@Test
	@DisplayName("the radius scale reads the member's turf buff at his position: 0.75 for a member standing in the turf")
	void radiusScale_readsTheBuffAtThePlayersPosition() {
		ArgumentCaptor<ToDoubleFunction<Player>> scale = ArgumentCaptor.forClass(ToDoubleFunction.class);
		verify(clock).setRadiusScale(scale.capture());

		assertEquals(0.75, scale.getValue().applyAsDouble(player));
	}

	@Test
	@DisplayName("a player with no User record (offline, not loaded) gets 1.0 from both scales")
	void noUser_getsOne() {
		when(users.findByPlayer(player)).thenReturn(null);
		ArgumentCaptor<ToDoubleFunction<Player>> eta = ArgumentCaptor.forClass(ToDoubleFunction.class);
		ArgumentCaptor<ToDoubleFunction<Player>> radius = ArgumentCaptor.forClass(ToDoubleFunction.class);
		verify(dispatcher).setEtaScale(eta.capture());
		verify(clock).setRadiusScale(radius.capture());

		assertEquals(1.0, eta.getValue().applyAsDouble(player));
		assertEquals(1.0, radius.getValue().applyAsDouble(player));
	}

	@Test
	@DisplayName("a player with a null location gets 1.0 from both scales")
	void nullLocation_getsOne() {
		when(player.getLocation()).thenReturn(null);
		ArgumentCaptor<ToDoubleFunction<Player>> eta = ArgumentCaptor.forClass(ToDoubleFunction.class);
		verify(dispatcher).setEtaScale(eta.capture());

		assertEquals(1.0, eta.getValue().applyAsDouble(player));
	}

	@Test
	@DisplayName("0.22.0 payroll: an ally of the owner gang standing in the turf gets both scales (D-22-45)")
	void allyOfTheOwner_getsBothScales() {
		when(user.getGangId()).thenReturn(9);
		when(membership.gangsAllied(9, OWNER)).thenReturn(true);
		when(membership.gangsAllied(OWNER, 9)).thenReturn(true);
		ArgumentCaptor<ToDoubleFunction<Player>> eta = ArgumentCaptor.forClass(ToDoubleFunction.class);
		ArgumentCaptor<ToDoubleFunction<Player>> radius = ArgumentCaptor.forClass(ToDoubleFunction.class);
		verify(dispatcher).setEtaScale(eta.capture());
		verify(clock).setRadiusScale(radius.capture());

		assertEquals(1.5, eta.getValue().applyAsDouble(player));
		assertEquals(0.75, radius.getValue().applyAsDouble(player));
	}

	@Test
	@DisplayName("0.22.0 payroll: the installed scales clamp by the registry's live payroll limits")
	void scales_clampByTheRegistrysLimits() {
		registry.setPayrollLimits(new PowerupRegistry.PayrollLimits(1.2, 0.9));
		ArgumentCaptor<ToDoubleFunction<Player>> eta = ArgumentCaptor.forClass(ToDoubleFunction.class);
		ArgumentCaptor<ToDoubleFunction<Player>> radius = ArgumentCaptor.forClass(ToDoubleFunction.class);
		verify(dispatcher).setEtaScale(eta.capture());
		verify(clock).setRadiusScale(radius.capture());

		assertEquals(1.2, eta.getValue().applyAsDouble(player));
		assertEquals(0.9, radius.getValue().applyAsDouble(player));
	}
}
