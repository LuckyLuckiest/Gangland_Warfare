package org.luckyraven.gangland.copsncrooks.detainment;

import com.cryptomorin.xseries.XPotion;
import lombok.CustomLog;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.gangland.vehicle.CarFacts;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

@CustomLog
public class DetainmentService {

	private final JavaPlugin                plugin;
	private final DetainmentRegistry        detainmentRegistry;
	private final JailService               jailService;
	private final JailRegistry              jailRegistry;
	private final DetainmentMessageContract messages;

	@Getter
	private final String commandBypassPermission;

	public DetainmentService(JavaPlugin plugin, DetainmentRegistry detainmentRegistry, JailService jailService,
	                         JailRegistry jailRegistry, DetainmentMessageContract messages, String prefix) {
		this.plugin                  = plugin;
		this.detainmentRegistry      = detainmentRegistry;
		this.jailService             = jailService;
		this.jailRegistry            = jailRegistry;
		this.messages                = messages;
		this.cuffedLine              = player -> messages.handcuffedRestraintTick();
		this.commandBypassPermission = prefix + ".detainment.bypass.command";
	}

	/** 0.22.0 jail: {@code Jail.Visuals.Blind_In_Jail}, read live; installed by JailModuleConfig. Default false. */
	private BooleanSupplier blindInJail = () -> false;

	/** @since 0.22.0 */
	public void setBlindInJail(BooleanSupplier blindInJail) {
		this.blindInJail = blindInJail;
	}

	/** 0.23.2 way out: the action-bar line of a HANDCUFFED player; the wired one counts down, the default is the bare restraint text. */
	private Function<Player, String> cuffedLine;

	/** @since 0.23.2 */
	public void setCuffedLine(Function<Player, String> cuffedLine) {
		this.cuffedLine = cuffedLine;
	}

	/** 0.22.0 jail: whether a jailed player may start digging this block (own-jail quarry); installed by JailModuleConfig. Default false. */
	private BiPredicate<Player, Block> quarryDig = (player, block) -> false;

	/** @since 0.22.0 */
	public void setQuarryDig(BiPredicate<Player, Block> quarryDig) {
		this.quarryDig = quarryDig;
	}

	public boolean canDigQuarry(Player player, Block block) {
		return quarryDig.test(player, block);
	}

	/** 0.22.0 jailbreak: smuggle predicate, installed by JailModuleConfig. Default false. */
	private BiPredicate<Player, ItemStack> smuggle = (player, item) -> false;

	/** 0.22.0 jailbreak: loose-wall predicate, installed by JailModuleConfig. Default false. */
	private BiPredicate<Player, Block> jailbreakWall = (player, block) -> false;

	/**
	 * 0.22.0 jailbreak: whether a jailed player may pick up this item (a smuggled lockpick); installed by
	 * JailModuleConfig.
	 *
	 * @since 0.22.0
	 */
	public void setSmuggle(BiPredicate<Player, ItemStack> smuggle) {
		this.smuggle = smuggle;
	}

	/** @since 0.22.0 */
	public boolean canSmuggle(Player player, ItemStack item) {
		return smuggle.test(player, item);
	}

	/**
	 * 0.22.0 jailbreak: whether a jailed player right-clicking this block works the loose wall; installed by
	 * JailModuleConfig.
	 *
	 * @since 0.22.0
	 */
	public void setJailbreakWall(BiPredicate<Player, Block> jailbreakWall) {
		this.jailbreakWall = jailbreakWall;
	}

	/** @since 0.22.0 */
	public boolean canJailbreakWall(Player player, Block block) {
		return jailbreakWall.test(player, block);
	}

	/** 0.24.0 arrest of a driver: the gadget module's cars, looked up per call; none without that module. */
	private Supplier<Optional<NpcCars>> cars = Optional::empty;

	/** 0.24.0: the chat line of a driver who was taken out of his car; blank = none. */
	private Supplier<String> takenOutLine = () -> "";

	/** Who is being taken out right now ({@link #isLeavingVehicle}). Main thread only. */
	private final Set<UUID> leavingVehicle = new HashSet<>();

	/** @since 0.24.0 */
	public void setCars(Supplier<Optional<NpcCars>> cars, Supplier<String> takenOutLine) {
		this.cars         = cars;
		this.takenOutLine = takenOutLine;
	}

	/** 0.26.0: ends the text question that waits for a player; installed by CopsNCrooksModuleConfig. Default nothing. */
	private Consumer<Player> endQuestion = player -> {};

	/** @since 0.26.0 */
	public void setEndQuestion(Consumer<Player> endQuestion) {
		this.endQuestion = endQuestion;
	}

	/** 0.24.0: whether a cop is putting the cuffs on this player right now; installed by CopsNCrooksModuleConfig. */
	private Predicate<UUID> beingCuffed = playerId -> false;

	/** @since 0.24.0 */
	public void setBeingCuffed(Predicate<UUID> beingCuffed) {
		this.beingCuffed = beingCuffed;
	}

	/** Whether a cop holds the cuff lock on him: from the start of the wind-up until the cop lets go. @since 0.24.0 */
	public boolean isBeingCuffed(Player player) {
		return beingCuffed.test(player.getUniqueId());
	}

	/** The type id of the gadget car {@code entity} is, or empty. @since 0.24.0 */
	public Optional<String> carType(Entity entity) {
		return cars.get().flatMap(found -> found.factsOf(entity)).map(CarFacts::typeId);
	}

	/**
	 * Takes {@code player} out of whatever he sits in: a gadget car is parked and he stands beside it, anything else he
	 * just leaves. Works on a restrained player too, whose own leaving stays refused. Main thread.
	 *
	 * @param step what it is for, as logged: {@code cuffing} (a cop starts to cuff), {@code cuffs} (the cuffs go on),
	 * {@code jail} (before the move to the cell), {@code steer} (a restrained player's car moved)
	 * @return {@code true} when he sat in something and is out of it now
	 * @since 0.24.0
	 */
	public boolean takeOutOfVehicle(Player player, String step) {
		Entity vehicle = player.getVehicle();
		if (vehicle == null) return false;

		Optional<String> car = carType(vehicle);
		leavingVehicle.add(player.getUniqueId());
		try {
			if (car.isEmpty() || !cars.get().map(found -> found.putOut(player)).orElse(false)) player.leaveVehicle();
		} finally {
			leavingVehicle.remove(player.getUniqueId());
		}

		boolean  out = player.getVehicle() == null;
		Location at  = player.getLocation();
		log.debug("TAKEN_OUT {} step={} vehicle={} out={} at={},{},{}", player.getName(), step,
		          car.orElseGet(() -> String.valueOf(vehicle.getType())), out, at.getBlockX(), at.getBlockY(),
		          at.getBlockZ());

		if (out && car.isPresent()) {
			String line = takenOutLine.get();
			if (!line.isBlank()) player.sendMessage(line);
		}
		return out;
	}

	/** Whether {@link #takeOutOfVehicle} is taking him out right now: his exit must not be refused then. @since 0.24.0 */
	public boolean isLeavingVehicle(Player player) {
		return leavingVehicle.contains(player.getUniqueId());
	}

	public DetainmentState getState(Player player) {
		return getState(player.getUniqueId());
	}

	public DetainmentState getState(UUID playerId) {
		return detainmentRegistry.getState(playerId);
	}

	public Map<UUID, DetainmentState> getDetainedPlayers() {
		return detainmentRegistry.getStates();
	}

	public boolean isHandcuffed(Player player) {
		return getState(player) == DetainmentState.HANDCUFFED;
	}

	public boolean isJailed(Player player) {
		return getState(player) == DetainmentState.JAILED;
	}

	public boolean isRestrained(Player player) {
		DetainmentState state = getState(player);
		return state == DetainmentState.HANDCUFFED || state == DetainmentState.JAILED;
	}

	public void handcuff(Player player) {
		handcuff(player, ArrestOrigin.CUFFED);
	}

	/** 0.21.0: {@link #handcuff(Player)} that records how the arrest happened, in one registry save. */
	public void handcuff(Player player, ArrestOrigin origin) {
		// while he is still free: every way to be cuffed comes through here, with or without a cop's wind-up
		takeOutOfVehicle(player, "cuffs");
		detainmentRegistry.setState(player.getUniqueId(), DetainmentState.HANDCUFFED, origin);
		applyVisuals(player, false);
		applyVisuals(player, true);
		ChatUtil.sendTitle(player, messages.handcuffedTitle(), messages.handcuffedSubtitle());
		ActionBarManager.send(plugin, player, messages.handcuffedActionBar(), 40L);
	}

	public void jail(Player player, int jailId) {
		jailService.detainPlayer(jailId, player.getUniqueId());
		setState(player, DetainmentState.JAILED);
		applyVisuals(player, true);
		teleportToJail(player);
		ChatUtil.sendTitle(player, messages.jailedTitle(), messages.jailedSubtitle());
		ActionBarManager.send(plugin, player, messages.jailedActionBar(), 40L);
	}

	public void release(Player player) {
		jailRegistry.releasePlayer(player.getUniqueId());
		setState(player, DetainmentState.NORMAL);
		clearVisuals(player);
		ChatUtil.sendTitle(player, messages.releasedTitle(), messages.releasedSubtitle());
	}

	public void setState(Player player, DetainmentState state) {
		detainmentRegistry.setState(player.getUniqueId(), state);

		if (state == DetainmentState.NORMAL) {
			clearVisuals(player);
			return;
		}

		applyVisuals(player, false);
	}

	public void handleJoin(Player player) {
		DetainmentState state = getState(player);

		if (state == DetainmentState.NORMAL) {
			clearVisuals(player);
			return;
		}

		applyVisuals(player, true);

		if (state == DetainmentState.JAILED) {
			Bukkit.getScheduler().runTask(plugin, () -> teleportToJail(player));
		}
	}

	/**
	 * Logging out while handcuffed must not let the player escape the arrest, but it must not promote them to JAILED
	 * either: that write would bypass {@code JailIntakeService} entirely (no cell occupancy, no inventory seizure, no
	 * wanted clear, no paperwork item and — fatally — no {@code sentenceExpiresAt}), leaving them jailed forever with
	 * nothing to auto-release them. Instead the transit timer is marked due, so the {@code PlayerJoinEvent} handler's
	 * {@code TransitService.resumeOnJoin} commits them through the normal intake pipeline on their next login.
	 */
	public void handleQuit(Player player) {
		if (getState(player) != DetainmentState.HANDCUFFED) return;

		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		if (detained == null) return;

		detained.setTransitExpiresAt(System.currentTimeMillis());
		detainmentRegistry.save(detained);
	}

	public void handleRespawn(Player player) {
		if (!isJailed(player)) return;

		Bukkit.getScheduler().runTask(plugin, () -> {
			applyVisuals(player, false);
			teleportToJail(player);
		});
	}

	public void tickVisuals(Player player) {
		DetainmentState state = getState(player);

		if (state == DetainmentState.NORMAL) return;
		if (!player.isOnline()) return;
		if (player.isDead() || DownedPlayerRegistry.isDowned(player.getUniqueId())) return;
		if (player.getGameMode() == GameMode.SPECTATOR) return;

		applyVisuals(player, false);

		if (state == DetainmentState.HANDCUFFED) {
			String line = cuffedLine.apply(player);
			if (line != null) ActionBarManager.send(plugin, player, line, 25L);
			return;
		}

		ActionBarManager.send(plugin, player, messages.jailedRestraintTick(), 25L);
	}

	private void teleportToJail(Player player) {
		// a seated player does not move: the exit the teleport makes is refused for a restrained one
		takeOutOfVehicle(player, "jail");

		DetainedPlayer detainedPlayer = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		if (detainedPlayer == null || detainedPlayer.getJailId() == null) return;

		Location jailLocation = jailRegistry.getJailLocation(detainedPlayer.getJailId());
		if (jailLocation == null) return;

		player.teleport(jailLocation);
	}

	private void applyVisuals(Player player, boolean forceInventoryClose) {
		if (forceInventoryClose) {
			player.closeInventory();
			// a question in chat has no window: he could still answer it in handcuffs
			endQuestion.accept(player);
		}

		if (getState(player) != DetainmentState.HANDCUFFED && !blindInJail.getAsBoolean()) {
			clearVisuals(player);
			return;
		}

		applyEffect(player, XPotion.SLOWNESS, 4);
		applyEffect(player, XPotion.BLINDNESS, 1);
	}

	private void clearVisuals(Player player) {
		removeEffect(player, XPotion.SLOWNESS);
		removeEffect(player, XPotion.BLINDNESS);
	}

	private void applyEffect(Player player, XPotion potion, int amplifier) {
		// PotionEffect.INFINITE_DURATION (-1) is 1.19.4+; the compile floor is 1.16.5. Integer.MAX_VALUE ticks never
		// runs out on any version, and removeEffect clears it explicitly.
		XPotion.of(potion.name())
		       .map(XPotion::getPotionEffectType)
		       .ifPresent(type -> player.addPotionEffect(
					   new PotionEffect(type, Integer.MAX_VALUE, amplifier)));
	}

	private void removeEffect(Player player, XPotion potion) {
		XPotion.of(potion.name()).map(XPotion::getPotionEffectType).ifPresent(player::removePotionEffect);
	}
}
