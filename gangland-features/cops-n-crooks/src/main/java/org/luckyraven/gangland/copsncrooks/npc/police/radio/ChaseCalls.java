package org.luckyraven.gangland.copsncrooks.npc.police.radio;

import lombok.RequiredArgsConstructor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * The radio lines of a chase with a car and of an arrest (0.24.0): who says each, and when it is said so that the
 * suspect hears it. A line whose moment is also another line's is said a little later, past the squad and player gaps;
 * the one-shot ones are priority kinds and are said at once.
 *
 * @since 0.24.0
 */
@RequiredArgsConstructor
public class ChaseCalls {

	private final CopRadio                    radio;
	private final Function<UUID, CopGroup>    groupOf;
	/** {@code %vehicle%}: his car as the cops describe it. */
	private final Function<Player, String>    vehicle;
	private final BiPredicate<CopNpc, Player> sees;

	/** {@code driver}'s police car joins the chase at {@code from}, behind {@code suspect}. */
	public void pursuit(Player suspect, CopGroup group, CopNpc driver, Location from, BooleanSupplier driving) {
		radio.sayAsLater(group, driver, "Vehicle_Pursuit", heading(suspect, vehicle.apply(suspect), from), 0,
		                 driving);
	}

	/** {@code suspect} left his car by himself: said by a cop of his chase who sees him, by nobody when none does. */
	public void bailed(Player suspect) {
		CopGroup group = groupOf.apply(suspect.getUniqueId());
		if (group == null) return;

		List<CopNpc> cops;
		synchronized (group.getCops()) {
			cops = List.copyOf(group.getCops());
		}
		cops.stream().filter(cop -> cop.isValid() && sees.test(cop, suspect)).findFirst().ifPresent(
				cop -> radio.sayAsLater(group, cop, "Suspect_Bailed", Map.of(), 0, () -> onFoot(suspect)));
	}

	/** Thrown out by his death or knocked down at the wheel, or back in a car, he did not bail. */
	private static boolean onFoot(Player suspect) {
		return suspect.isOnline() && !suspect.isDead() && !DownedPlayerRegistry.isDowned(suspect.getUniqueId()) &&
		       suspect.getVehicle() == null;
	}

	/** A barrier was placed at {@code spot} against {@code suspect}. */
	public void roadblock(Player suspect, Location spot) {
		CopGroup group = groupOf.apply(suspect.getUniqueId());
		if (group != null) radio.dispatchLater(group, spot, suspect, "Roadblock_Set", Map.of(), 1, () -> true);
	}

	/** {@code driver}'s car hit a spike strip: said by the leader of his chase, or by dispatch with no cop left to say it. */
	public void spikes(Player driver) {
		CopGroup group = groupOf.apply(driver.getUniqueId());
		if (group == null || group.isStoodDown()) return;

		if (!radio.sayFromLeader(group, "Spikes_Hit", Map.of(), driver))
			radio.dispatch(group, driver, "Spikes_Hit", group.getLevel(), group.getTierName());
	}

	/**
	 * {@code driver} is told to stop, here and in the car he sits in now.
	 *
	 * @return says that he did not. His crime made him wanted in that very tick, so the wanted line comes first; with no
	 * chase (the crime gave no star) dispatch says it all the same
	 */
	public Runnable toldToStop(Player driver) {
		Location from = driver.getLocation();
		String   car  = vehicle.apply(driver);
		return () -> {
			CopGroup chase = groupOf.apply(driver.getUniqueId());
			CopGroup group = chase != null ? chase : new CopGroup(driver.getUniqueId());
			radio.dispatchLater(group, null, driver, "Pull_Over_Fled", heading(driver, car, from), 1, () -> true);
		};
	}

	private Map<String, String> heading(Player driver, String car, @Nullable Location from) {
		return Map.of("vehicle", car, "direction", radio.compassWord(from, driver.getLocation()));
	}

	/** The cuffs are on {@code target}. */
	public void custody(CopNpc cop, Player target) {
		radio.sayAs(CopRadio.groupFor(cop, target), cop, "In_Custody", Map.of());
	}
}
