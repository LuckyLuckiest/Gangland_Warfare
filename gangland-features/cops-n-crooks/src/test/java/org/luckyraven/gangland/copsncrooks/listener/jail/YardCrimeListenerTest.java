package org.luckyraven.gangland.copsncrooks.listener.jail;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.events.crime.CrimeCommittedEvent;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * P-JAIL-5: a crime by a jailed player inside the yard of his own jail is cancelled (no heat, no stars, no sentence
 * change). Everyone and everywhere else is untouched. Real {@link CrimeCommittedEvent}s carry the real cancel state.
 */
@DisplayName("YardCrimeListener - inmates fighting in the yard commit no crime")
class YardCrimeListenerTest {

	private static final int JAIL_ID = 1;

	private JailTestSupport        support;
	private JailRegistry           jails;
	private DetainmentService      detainment;
	private JailSettings           settings;
	private Supplier<JailSettings> settingsSupplier;
	private YardCrimeListener      listener;
	private Player                inmate;
	private UUID                   inmateId;

	@BeforeEach
	void setUp() {
		support = new JailTestSupport();
		support.regions.create("jail-1-yard", support.at(0, 60, 0), support.at(10, 70, 10), "jail_yard");
		jails = new JailRegistry();
		jails.setJailLocation(JAIL_ID, support.at(50, 64, 50), 4);

		settings         = JailTestSupport.shipped();
		settingsSupplier = () -> settings;
		detainment       = mock(DetainmentService.class);
		listener         = new YardCrimeListener(detainment, jails, support.volumes, settingsSupplier);

		inmateId = UUID.randomUUID();
		inmate   = mock(Player.class);
		when(inmate.getUniqueId()).thenReturn(inmateId);
		when(inmate.getLocation()).thenReturn(support.at(500, 64, 500)); // far from the yard: the crime place counts
		jails.detainPlayer(JAIL_ID, inmateId);
		when(detainment.isJailed(inmate)).thenReturn(true);
	}

	private CrimeCommittedEvent crime(Player offender, Location at) {
		return new CrimeCommittedEvent(offender, "Assault_Civilian", at, false, 0);
	}

	@Test
	@DisplayName("a JAILED offender inside his jail's yard: the event is cancelled")
	void inmateCrimeInYardCancelled() {
		CrimeCommittedEvent event = crime(inmate, support.at(5, 65, 5));

		listener.onCrime(event);

		assertTrue(event.isCancelled());
	}

	@Test
	@DisplayName("a free player committing the same crime in the yard is untouched")
	void freePlayerInYardUntouched() {
		Player free = mock(Player.class);
		when(free.getUniqueId()).thenReturn(UUID.randomUUID());
		when(detainment.isJailed(free)).thenReturn(false);
		CrimeCommittedEvent event = crime(free, support.at(5, 65, 5));

		listener.onCrime(event);

		assertFalse(event.isCancelled());
	}

	@Test
	@DisplayName("a jailed offender outside the yard is untouched")
	void jailedOutsideYardUntouched() {
		CrimeCommittedEvent event = crime(inmate, support.at(55, 65, 55));

		listener.onCrime(event);

		assertFalse(event.isCancelled());
	}

	@Test
	@DisplayName("the yard of another jail does not count")
	void otherJailsYardDoesNotCount() {
		jails.setJailLocation(2, support.at(80, 64, 80), 4);
		support.regions.create("jail-2-yard", support.at(200, 60, 200), support.at(210, 70, 210), "jail_yard");
		CrimeCommittedEvent event = crime(inmate, support.at(205, 65, 205));

		listener.onCrime(event);

		assertFalse(event.isCancelled());
	}

	@Test
	@DisplayName("a handcuffed (not yet jailed) offender in the yard area is untouched")
	void handcuffedInYardUntouched() {
		when(detainment.isJailed(inmate)).thenReturn(false);
		CrimeCommittedEvent event = crime(inmate, support.at(5, 65, 5));

		listener.onCrime(event);

		assertFalse(event.isCancelled());
	}

	@Test
	@DisplayName("a jail without a yard volume behaves as 0.21.8: the crime counts (P-JAIL-6)")
	void jailWithoutYardUnchanged() {
		jails.setJailLocation(3, support.at(90, 64, 90), 4);
		UUID other = UUID.randomUUID();
		Player third = mock(Player.class);
		when(third.getUniqueId()).thenReturn(other);
		jails.detainPlayer(3, other);
		when(detainment.isJailed(third)).thenReturn(true);
		CrimeCommittedEvent event = crime(third, support.at(5, 65, 5)); // jail 1's yard, but he is in jail 3

		listener.onCrime(event);

		assertFalse(event.isCancelled());
	}

	@Test
	@DisplayName("Yard.Enabled false, or the master switch off: the crime counts")
	void disabledYardChangesNothing() {
		settings = new JailSettings(true, false, settings.quarry(), settings.commissary(),
		                            new JailSettings.Yard(false));
		CrimeCommittedEvent first = crime(inmate, support.at(5, 65, 5));
		listener.onCrime(first);
		assertFalse(first.isCancelled());

		settings = new JailSettings(false, false, settings.quarry(), settings.commissary(),
		                            new JailSettings.Yard(true));
		CrimeCommittedEvent second = crime(inmate, support.at(5, 65, 5));
		listener.onCrime(second);
		assertFalse(second.isCancelled());
	}

	@Test
	@DisplayName("a jailed offender the jail registry has no cell for is untouched")
	void noCellUntouched() {
		jails.releasePlayer(inmateId);
		CrimeCommittedEvent event = crime(inmate, support.at(5, 65, 5));

		listener.onCrime(event);

		assertFalse(event.isCancelled());
	}

	@Test
	@DisplayName("the place of the crime decides, not where the offender stands now")
	void crimePlaceDecides() {
		when(inmate.getLocation()).thenReturn(support.at(5, 65, 5)); // standing in the yard
		CrimeCommittedEvent event = crime(inmate, support.at(55, 65, 55)); // crime committed outside it

		listener.onCrime(event);

		assertFalse(event.isCancelled());
	}

	@Test
	@DisplayName("every crime id is dropped, not only assault")
	void everyCrimeIdIsDropped() {
		for (String id : List.of("Assault_Civilian", "Assault_Cop", "Kill_Civilian", "Car_Theft")) {
			CrimeCommittedEvent event = new CrimeCommittedEvent(inmate, id, support.at(5, 65, 5), false, 0);
			listener.onCrime(event);
			assertTrue(event.isCancelled(), id);
		}
	}
}
