package org.luckyraven.gangland.gadget.car.vehicle;

import lombok.Getter;
import lombok.Setter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarKey;
import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.CarTyres;
import org.luckyraven.gangland.gadget.car.ExhaustSide;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.item.fuel.FuelService;
import org.luckyraven.gangland.item.fuel.FuelKey;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.luckyraven.gangland.gadget.car.ExhaustSide.random;

/**
 * Represents an active driving session — a player currently operating a car in the world.
 * <p>
 * Vehicle health is displayed via a {@link BossBar}; fuel via the action bar. Both are updated every tick by
 * {@link VehicleMovementTask}.
 */
@Getter
public class VehicleSession {

	private final VehicleEntity       entity;
	/**
	 * The driving player, or {@code null} when an NPC drives ({@link #isNpcDriven()}).
	 */
	private final Player              driver;
	/**
	 * The seated entity: the driving player itself, or the NPC body. Never {@code null}.
	 */
	private final LivingEntity        body;
	private final UUID                driverUUID;
	/**
	 * UUID of the player who originally placed the car (from {@code ParkedVehicle.getPlacerUUID()}), carried over
	 * unchanged for the life of the session regardless of who is currently driving. {@code CarAccessPolicy} gates
	 * mount/refuel/pickup on this identity, so it must never be replaced by {@link #driverUUID} when persisting —
	 * that silently reassigns ownership to whoever last drove the car (gi=51).
	 */
	private final UUID                placerUUID;
	private final BossBar             healthBar;
	private final int                 maxFuel;
	private final ExhaustSide         exhaustSide;
	@Setter
	private       Car                 car;
	@Setter
	private       VehicleMovementTask task;
	private       int                 currentDurability;
	private       int                 currentFuel;
	/**
	 * Last known location of the car entity, refreshed every tick by {@link VehicleMovementTask} while the entity is
	 * alive. Used by {@code CarService#forcePark} to persist a driven car's location when the underlying entity is
	 * force-despawned mid-drive — more reliable than {@code entity.getLocation()} (which may be stale on an invalid
	 * entity) or {@code driver.getLocation()} (which is post-ejection, possibly several blocks off).
	 */
	@Setter
	private       Location            lastKnownLocation;
	/**
	 * Scales the speed {@link VehicleMovementTask} applies to the entity (clamped 0..2, default 1.0).
	 */
	private       double              speedMultiplier = 1.0;
	/**
	 * True once a spike strip shredded the tyres; the multiplier then persists across park/remount (CarService).
	 */
	@Setter
	private       boolean             flat;
	/**
	 * The names of the model groups hidden on this car while it is flat (a shot tyre) and the entries of its damaged tyres
	 * ({@link CarTyres}); the live set, insertion order.
	 */
	private final Set<String>         hiddenParts = new LinkedHashSet<>();
	/**
	 * The car's own paint over its type's, handed on when the car is parked.
	 */
	@Setter
	private       CarPaint            paint = CarPaint.NONE;
	/**
	 * NPC steering path, replaced whole by {@link #setSteerPath(List)}. Empty for a player session.
	 */
	private volatile List<Location>   steerPath = List.of();

	// WASD input state — written by VehicleInputInterceptor (Netty IO thread), read by VehicleMovementTask (main thread)
	private volatile boolean inputForward;
	private volatile boolean inputBackward;
	private volatile boolean inputLeft;
	private volatile boolean inputRight;

	/**
	 * @param placerUUID UUID of the player who originally placed the car, carried over from the {@code ParkedVehicle}
	 * 		being mounted — not necessarily {@code driver}
	 * @param initialDurability durability carried over from the parked vehicle
	 * @param initialFuel fuel carried over from the parked vehicle (entity PDC / DB record)
	 * @param maxFuel maximum fuel capacity from the car's fuel definition
	 */
	public VehicleSession(VehicleEntity entity, Car car, Player driver, UUID placerUUID, int initialDurability,
	                      int initialFuel, int maxFuel, @Nullable ExhaustSide exhaustSide) {
		this(entity, car, driver, driver, driver.getUniqueId(), placerUUID, initialDurability, initialFuel, maxFuel,
				exhaustSide);
	}

	private VehicleSession(VehicleEntity entity, Car car, @Nullable Player driver, LivingEntity body, UUID driverUUID,
	                       UUID placerUUID, int initialDurability, int initialFuel, int maxFuel,
	                       @Nullable ExhaustSide exhaustSide) {
		this.entity            = entity;
		this.car               = car;
		this.driver            = driver;
		this.body              = body;
		this.driverUUID        = driverUUID;
		this.placerUUID        = placerUUID;
		this.currentDurability = initialDurability;
		this.currentFuel       = initialFuel;
		this.maxFuel           = maxFuel;
		this.exhaustSide       = exhaustSide != null ? exhaustSide : random();

		this.healthBar = Bukkit.createBossBar(buildHealthTitle(), BarColor.RED, BarStyle.SOLID);
		this.healthBar.setProgress(durabilityProgress());
		if (driver != null) {
			this.healthBar.addPlayer(driver);
		}
	}

	/**
	 * A session whose driver is {@code null} and whose body is a seated NPC. Its registry key ({@code driverUUID})
	 * is the body's UUID, and it has no boss bar viewer.
	 */
	public static VehicleSession npcDriven(VehicleEntity entity, Car car, LivingEntity body, UUID placerUUID,
	                                       int initialDurability, int initialFuel, int maxFuel,
	                                       @Nullable ExhaustSide exhaustSide) {
		return new VehicleSession(entity, car, null, body, body.getUniqueId(), placerUUID, initialDurability,
				initialFuel, maxFuel, exhaustSide);
	}

	/**
	 * True when an NPC, not a player, drives.
	 */
	public boolean isNpcDriven() {
		return driver == null;
	}

	/**
	 * True while the seated entity can still drive: a player that is online, or an NPC body that is valid and alive.
	 */
	public boolean isDriverPresent() {
		if (driver != null) {
			return driver.isOnline();
		}
		return body.isValid() && !body.isDead();
	}

	/**
	 * Replaces the whole NPC steering path. The list is copied, so later changes by the caller have no effect.
	 */
	public void setSteerPath(List<Location> path) {
		steerPath = List.copyOf(path);
	}

	/**
	 * The first point of the steering path, or {@code null} when there is none.
	 */
	@Nullable
	public Location steerGoal() {
		List<Location> path = steerPath;
		return path.isEmpty() ? null : path.get(0);
	}

	public void damage(int amount) {
		currentDurability = Math.max(0, currentDurability - amount);
	}

	/**
	 * Sets the speed multiplier. NaN resets to 1.0; any other value is clamped to 0..2.
	 */
	/** Replaces the hidden parts with a copy of {@code parts}. */
	public void setHiddenParts(Collection<String> parts) {
		hiddenParts.clear();
		hiddenParts.addAll(parts);
	}

	public void setSpeedMultiplier(double multiplier) {
		if (Double.isNaN(multiplier)) {
			speedMultiplier = 1.0;
			return;
		}
		speedMultiplier = Math.max(0.0, Math.min(2.0, multiplier));
	}

	public boolean hasFuel() {
		return currentFuel > 0;
	}

	public void consumeFuel(int amount) {
		currentFuel = Math.max(0, currentFuel - amount);
	}

	public void addFuel(int amount) {
		currentFuel = Math.min(maxFuel, currentFuel + amount);
	}

	public boolean isDestroyed() {
		return currentDurability <= 0;
	}

	public void setInput(boolean forward, boolean backward, boolean left, boolean right) {
		this.inputForward  = forward;
		this.inputBackward = backward;
		this.inputLeft     = left;
		this.inputRight    = right;
	}

	/**
	 * Refreshes the boss bar health display for the driver. Called every tick by {@link VehicleMovementTask}. Fuel
	 * display is handled separately by the movement task via {@link FuelService}.
	 *
	 * @param fuelDisplay optional action bar message for fuel; {@code null} if fuel is disabled
	 */
	public void updateDisplays(@Nullable String fuelDisplay) {
		healthBar.setProgress(durabilityProgress());
		healthBar.setTitle(buildHealthTitle());

		if (driver != null && fuelDisplay != null) {
			ActionBarManager.sendBackground(driver, fuelDisplay, 10);
		}
	}

	/**
	 * Removes the boss bar from all viewers. Must be called when the session ends.
	 */
	public void removeDisplays() {
		healthBar.removeAll();
	}

	/**
	 * Builds the car item with updated durability, fuel and tyre NBT values to return to the player.
	 */
	public ItemStack buildReturnItem() {
		ItemStack   item    = car.buildItem(Bukkit.getPlayer(driverUUID), paint,
		                                        CarTyres.of(flat ? speedMultiplier : 1.0, hiddenParts));
		ItemBuilder builder = new ItemBuilder(item);

		builder.addTag(CarKey.CAR_DURABILITY.getKey(), currentDurability);
		builder.addTag(FuelKey.FUEL_CURRENT.getKey(), currentFuel);
		builder.addTag(FuelKey.FUEL_MAX.getKey(), maxFuel);
		builder.addTag(CarKey.CAR_OWNER.getKey(), driverUUID.toString());
		builder.addTag(CarKey.CAR_EXHAUST_SIDE.getKey(), exhaustSide.name());

		return builder.build();
	}

	// ------------------------------------------------------------------

	private double durabilityProgress() {
		if (car.getMaxDurability() <= 0) return 1.0;
		return Math.max(0.0, Math.min((double) currentDurability / car.getMaxDurability(), 1.0));
	}

	private String buildHealthTitle() {
		return ChatUtil.color(
				"&c❤ " + car.getDisplayName() + " &8— &7" + currentDurability + "&8/&7" + car.getMaxDurability());
	}
}
