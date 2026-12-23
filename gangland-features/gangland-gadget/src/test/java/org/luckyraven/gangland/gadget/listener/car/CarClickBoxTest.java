package org.luckyraven.gangland.gadget.listener.car;

import com.cryptomorin.xseries.XAttribute;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponShootEvent;
import org.luckyraven.bartizan.api.weapon.GunWeapon;
import org.luckyraven.bartizan.api.weapon.MeleeWeapon;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.access.CarAccessPolicy;
import org.luckyraven.gangland.gadget.car.message.CarMessageContract;
import org.luckyraven.gangland.gadget.car.theft.HotwireService;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.item.fuel.Fuel;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.MockedStatic;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.24.0 tuning, finding 2: a click on the drawn body of a parked car is a click on the car. The body's click boxes stand
 * for the cart in every listener, and a held weapon neither keeps the owner out of his car nor counts twice.
 */
@DisplayName("Click boxes - a click on the body is a click on the car")
class CarClickBoxTest {

	private static final String NO_PERMISSION = "no-permission";

	private final UUID           cartId = UUID.randomUUID();
	private final UUID           placer = UUID.randomUUID();
	private final Minecart       cart   = mock(Minecart.class);
	private final Entity         box    = mock(Entity.class);
	private final CarDamageState state  = new CarDamageState();

	private BukkitStatics                      bukkit;
	private MockedStatic<Fuel>                 fuel;
	private MockedStatic<CarMeleeWeaponLookup> held;

	private CarService                cars;
	private VehicleRegistry           registry;
	private HotwireService            hotwire;
	private CarEntityInteractListener interact;
	private CarDamageListener         damage;
	private CarWeaponDamageListener   weapons;
	private Player                    player;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		fuel   = mockStatic(Fuel.class);
		held   = mockStatic(CarMeleeWeaponLookup.class);
		held.when(() -> CarMeleeWeaponLookup.resolveMeleeDamage(any(), anyInt())).thenAnswer(a -> a.getArgument(1));
		when(bukkit.pluginManager().isPluginEnabled("Bartizan")).thenReturn(true);

		when(cart.getUniqueId()).thenReturn(cartId);
		when(box.getUniqueId()).thenReturn(UUID.randomUUID());

		Car car = mock(Car.class);
		when(car.getCarId()).thenReturn("sports_car");
		VehicleEntity vehicle = mock(VehicleEntity.class);
		when(vehicle.getBukkitEntity()).thenReturn(cart);
		ParkedVehicle parked = mock(ParkedVehicle.class);
		when(parked.getEntity()).thenReturn(vehicle);
		when(parked.getPlacerUUID()).thenReturn(placer);
		when(parked.getDurability()).thenReturn(500);
		when(parked.getCar()).thenReturn(car);

		cars     = mock(CarService.class);
		registry = mock(VehicleRegistry.class);
		when(cars.getPlugin()).thenReturn(mock(JavaPlugin.class));
		when(cars.getVehicleRegistry()).thenReturn(registry);
		when(cars.isParkedVehicle(cartId)).thenReturn(true);
		when(cars.getParkedVehicle(cartId)).thenReturn(parked);
		when(cars.carOf(cart)).thenReturn(cart);
		when(cars.carOf(box)).thenReturn(cart);
		when(cars.mountCar(any(), any())).thenAnswer(call -> {
			Player rider = call.getArgument(0);
			when(rider.getVehicle()).thenReturn(cart);
			return true;
		});

		CarMessageContract messages = mock(CarMessageContract.class);
		when(messages.noPermission()).thenReturn(NO_PERMISSION);
		hotwire = mock(HotwireService.class);
		when(hotwire.isEnabled()).thenReturn(true);
		CarAccessPolicy policy = new CarAccessPolicy((one, other) -> false);

		interact = new CarEntityInteractListener(cars, messages, policy, hotwire, state);
		damage   = new CarDamageListener(cars, policy, messages, state);
		weapons  = new CarWeaponDamageListener(cars, state);
		player   = player(placer);
	}

	@AfterEach
	void tearDown() {
		held.close();
		fuel.close();
		bukkit.close();
	}

	private static Player player(UUID id) {
		Player          player    = mock(Player.class);
		PlayerInventory inventory = mock(PlayerInventory.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getItemInMainHand()).thenReturn(mock(ItemStack.class));
		return player;
	}

	private void holdsWeapon(Player player) {
		held.when(() -> CarMeleeWeaponLookup.isHoldingWeapon(player)).thenReturn(true);
	}

	// ---- right click ----

	private static PlayerInteractEntityEvent rightClick(Player player, Entity clicked, EquipmentSlot hand) {
		return new PlayerInteractEntityEvent(player, clicked, hand);
	}

	private PlayerInteractEntityEvent rightClick(Player player, Entity clicked) {
		PlayerInteractEntityEvent event = rightClick(player, clicked, EquipmentSlot.HAND);
		damage.onCarRightClick(event);
		interact.onInteractEntity(event);
		return event;
	}

	@Test
	@DisplayName("emptyHand_entersThroughTheBox: the owner's right click on the body gets him in, by the cart, and is used up")
	void emptyHand_entersThroughTheBox() {
		assertTrue(rightClick(player, box).isCancelled());

		verify(cars).mountCar(player, cartId);
		assertFalse(state.isEntering(placer), "nothing in his hand could fire");
	}

	@Test
	@DisplayName("gun_seatRefused_fires: another listener refuses the seat, so the click stays his weapon's")
	void gun_seatRefused_fires() {
		holdsWeapon(player);
		// mountCar answers true all the same: the refusal shows only in where he sits
		doReturn(true).when(cars).mountCar(any(), any());

		assertFalse(rightClick(player, box).isCancelled());

		assertFalse(state.isEntering(placer));
	}

	@Test
	@DisplayName("gun_ownCar_enters: with a gun in hand he gets in, by box and by cart, and that click is no shot")
	void gun_ownCar_enters() {
		holdsWeapon(player);

		assertTrue(rightClick(player, box).isCancelled(), "Bartizan leaves a used click on a box alone");
		verify(cars).mountCar(player, cartId);

		// on the cart Bartizan fires all the same: that shot is refused
		assertTrue(rightClick(player, cart).isCancelled());
		verify(cars, times(2)).mountCar(player, cartId);
		WeaponShootEvent shot = new WeaponShootEvent(mock(GunWeapon.class), player);
		weapons.onWeaponShoot(shot);
		assertTrue(shot.isCancelled());
	}

	@Test
	@DisplayName("gun_strangersCar_leftToTheGun: no message, no cancel, so the gun fires and hits the car as before")
	void gun_strangersCar_leftToTheGun() {
		Player stranger = player(UUID.randomUUID());
		holdsWeapon(stranger);
		when(hotwire.isLockpick(any())).thenReturn(false);

		assertFalse(rightClick(stranger, box).isCancelled());
		assertFalse(rightClick(stranger, cart).isCancelled());

		verify(cars, never()).mountCar(any(), any());
		verify(stranger, never()).sendMessage(anyString());
		GunWeapon        gun  = mock(GunWeapon.class);
		WeaponShootEvent shot = new WeaponShootEvent(gun, stranger);
		weapons.onWeaponShoot(shot);
		assertFalse(shot.isCancelled());
		weapons.applyShot(cartId, stranger, gun, 7);
		verify(cars).damageParkedCar(cartId, 7);
	}

	@Test
	@DisplayName("gun_sneakingOrDriving_leftToTheGun: nobody gets in with that click, so it is the gun's")
	void gun_sneakingOrDriving_leftToTheGun() {
		holdsWeapon(player);
		when(player.isSneaking()).thenReturn(true);
		assertFalse(rightClick(player, box).isCancelled());

		when(player.isSneaking()).thenReturn(false);
		when(registry.isPlayerDriving(placer)).thenReturn(true);
		assertFalse(rightClick(player, box).isCancelled());

		verify(cars, never()).mountCar(any(), any());
		verify(player, never()).sendMessage(any(String.class));
	}

	/** The player's eye is in the clicked box, as after he got out where no door was free: every ray of his meets it first. */
	private void standsInTheBody() {
		when(box.getBoundingBox()).thenReturn(new BoundingBox(-1.3, 64, -1.3, 1.3, 65.8, 1.3));
		when(player.getEyeLocation()).thenReturn(new Location(null, 0.4, 65.62, 0));
	}

	@Test
	@DisplayName("gun_standingInTheBody_leftToTheGun: just out of his car, his click is no click on the car; empty-handed it still is")
	void gun_standingInTheBody_leftToTheGun() {
		standsInTheBody();
		holdsWeapon(player);

		assertFalse(rightClick(player, box).isCancelled());
		verify(cars, never()).mountCar(any(), any());
		deliver(answeredByBartizan(() -> { }));
		verify(cars, never()).damageParkedCar(any(), anyInt());

		when(player.getEyeLocation()).thenReturn(new Location(null, 1.9, 65.62, 0));
		assertTrue(rightClick(player, box).isCancelled(), "from the door he gets in");
		verify(cars).mountCar(player, cartId);

		held.when(() -> CarMeleeWeaponLookup.isHoldingWeapon(player)).thenReturn(false);
		standsInTheBody();
		assertTrue(rightClick(player, box).isCancelled());
		verify(cars, times(2)).mountCar(player, cartId);
	}

	@Test
	@DisplayName("heldTrigger_leftToTheGun: a button held since before the crosshair met the car does not get him in")
	void heldTrigger_leftToTheGun() {
		holdsWeapon(player);
		weapons.onWeaponShoot(new WeaponShootEvent(mock(GunWeapon.class), player));

		assertFalse(rightClick(player, box).isCancelled());
		assertFalse(rightClick(player, cart).isCancelled());
		verify(cars, never()).mountCar(any(), any());
	}

	@Test
	@DisplayName("heldTrigger_repeats: a spray stops at the box, but every repeat of the held button counts as holding on")
	void heldTrigger_repeats() {
		holdsWeapon(player);
		state.markFiring(placer, System.currentTimeMillis() - 150);
		assertFalse(rightClick(player, box).isCancelled());
		assertTrue(state.isFiring(placer, System.currentTimeMillis() + 200), "the click renewed it");

		state.markFiring(placer, System.currentTimeMillis() - 1000);
		assertTrue(rightClick(player, box).isCancelled(), "released a second ago: a new click");
		verify(cars).mountCar(player, cartId);
	}

	@Test
	@DisplayName("swungBat_isNoHeldTrigger: a melee swing is a left click, the right click after it gets him in")
	void swungBat_isNoHeldTrigger() {
		holdsWeapon(player);
		weapons.onWeaponShoot(new WeaponShootEvent(mock(MeleeWeapon.class), player));

		assertTrue(rightClick(player, box).isCancelled());
	}

	@Test
	@DisplayName("emptyHand_strangersCar: the refusal, and a lockpick starts the hotwire on the cart, not on the box")
	void emptyHand_strangersCar() {
		Player stranger = player(UUID.randomUUID());
		assertTrue(rightClick(stranger, box).isCancelled());
		verify(stranger).sendMessage(NO_PERMISSION);

		when(hotwire.isLockpick(any())).thenReturn(true);
		assertTrue(rightClick(stranger, box).isCancelled());
		verify(hotwire).start(stranger, cart, placer, "sports_car");
		verify(cars, never()).mountCar(any(), any());
	}

	@Test
	@DisplayName("oneClickActsOnce: the second hand's event does nothing")
	void oneClickActsOnce() {
		PlayerInteractEntityEvent second = rightClick(player, box, EquipmentSlot.OFF_HAND);
		damage.onCarRightClick(second);
		interact.onInteractEntity(second);

		assertFalse(second.isCancelled());
		verify(cars, never()).mountCar(any(), any());
	}

	@Test
	@DisplayName("answersBeforeBartizan: the listener runs at LOW, Bartizan's at NORMAL")
	void answersBeforeBartizan() throws NoSuchMethodException {
		EventHandler handler = CarEntityInteractListener.class
				.getMethod("onInteractEntity", PlayerInteractEntityEvent.class).getAnnotation(EventHandler.class);

		assertEquals(EventPriority.LOW, handler.priority());
	}

	// ---- left click ----

	/** What the client's left click on an Interaction entity arrives as. */
	private EntityDamageByEntityEvent leftClick(Player player) {
		return hit(box, player, DamageCause.ENTITY_ATTACK, 1);
	}

	private static EntityDamageByEntityEvent hit(Entity target, Entity by, DamageCause cause, double amount) {
		EntityDamageByEntityEvent event     = mock(EntityDamageByEntityEvent.class);
		boolean[]                 cancelled = {false};
		when(event.getEntity()).thenReturn(target);
		when(event.getDamager()).thenReturn(by);
		when(event.getCause()).thenReturn(cause);
		when(event.getDamage()).thenReturn(amount);
		when(event.isCancelled()).thenAnswer(a -> cancelled[0]);
		doAnswer(a -> cancelled[0] = a.getArgument(0)).when(event).setCancelled(any(Boolean.class));
		return event;
	}

	/** Both handlers of the module that hear this event, as the server would call them. */
	private void deliver(EntityDamageEvent event) {
		if (!event.isCancelled()) damage.onEntityDamage(event);
		damage.onClickBoxDamage(event);
	}

	@Test
	@DisplayName("punch: one point of damage to the car, none to the box")
	void punch() {
		EntityDamageByEntityEvent event = leftClick(player);

		deliver(event);

		assertTrue(event.isCancelled());
		verify(cars, times(1)).damageParkedCar(cartId, 1);
	}

	@Test
	@DisplayName("sword: the box's event always says 1, the car takes what the cart would, less for a hurried hit")
	void sword() {
		AttributeInstance attack = mock(AttributeInstance.class);
		when(attack.getValue()).thenReturn(7.0);
		when(player.getAttribute(XAttribute.ATTACK_DAMAGE.get())).thenReturn(attack);

		when(player.getAttackCooldown()).thenReturn(1f);
		deliver(leftClick(player));
		verify(cars).damageParkedCar(cartId, 7);

		when(player.getAttackCooldown()).thenReturn(0.5f);
		deliver(leftClick(player));
		verify(cars).damageParkedCar(cartId, 3); // 7 * (0.2 + 0.25 * 0.8) = 2.8
	}

	@Test
	@DisplayName("sneakPunch_picksUp: the owner gets his car, a stranger the refusal, and a right click just before is no pick-up")
	void sneakPunch_picksUp() {
		Player stranger = player(UUID.randomUUID());
		when(stranger.isSneaking()).thenReturn(true);
		deliver(leftClick(stranger));
		verify(stranger).sendMessage(NO_PERMISSION);
		verify(cars, never()).pickupCar(any(), any());

		when(player.isSneaking()).thenReturn(true);
		rightClick(player, box);
		deliver(leftClick(player));
		verify(cars, never()).pickupCar(any(), any());

		deliver(leftClick(player));
		verify(cars).pickupCar(player, cartId);
		verify(cars, never()).damageParkedCar(any(), anyInt());
	}

	/** Bartizan hears the click first (LOWEST): it cancels it and swings or fires. */
	private EntityDamageByEntityEvent answeredByBartizan(Runnable weapon) {
		holdsWeapon(player);
		EntityDamageByEntityEvent event = leftClick(player);
		event.setCancelled(true);
		weapon.run();
		return event;
	}

	@Test
	@DisplayName("melee_once: the swing's rays struck the car already, so the click adds nothing")
	void melee_once() {
		MeleeWeapon bat = mock(MeleeWeapon.class);
		held.when(() -> CarMeleeWeaponLookup.resolveMeleeDamage(eq(player), anyInt())).thenReturn(6);

		deliver(answeredByBartizan(() -> {
			weapons.onWeaponShoot(new WeaponShootEvent(bat, player));
			for (int ray = 0; ray < 5; ray++) weapons.applyShot(cartId, player, bat, 6);
		}));

		verify(cars, times(1)).damageParkedCar(cartId, 6);
		verify(cars, times(1)).damageParkedCar(any(), anyInt());
	}

	@Test
	@DisplayName("melee_missed_stillOnce: a swing that was too early or too short counts as it does on the cart")
	void melee_missed_stillOnce() {
		MeleeWeapon bat = mock(MeleeWeapon.class);
		held.when(() -> CarMeleeWeaponLookup.resolveMeleeDamage(eq(player), anyInt())).thenReturn(6);

		deliver(answeredByBartizan(() -> weapons.onWeaponShoot(new WeaponShootEvent(bat, player))));

		verify(cars, times(1)).damageParkedCar(cartId, 6);
	}

	@Test
	@DisplayName("melee_onTheCart_once: the cart's own event and the swing after it are one click")
	void melee_onTheCart_once() {
		holdsWeapon(player);
		MeleeWeapon bat = mock(MeleeWeapon.class);
		held.when(() -> CarMeleeWeaponLookup.resolveMeleeDamage(eq(player), anyInt())).thenReturn(6);

		damage.onVehicleDamage(new VehicleDamageEvent(cart, player, 1));
		weapons.applyShot(cartId, player, bat, 6);

		verify(cars, times(1)).damageParkedCar(any(), anyInt());
	}

	@Test
	@DisplayName("leftClickGun: a shot that was fired is the click's damage, wherever it lands; one that was not leaves the punch")
	void leftClickGun() {
		GunWeapon gun = mock(GunWeapon.class);
		deliver(answeredByBartizan(() -> {
			weapons.onWeaponShoot(new WeaponShootEvent(gun, player));
			weapons.applyShot(cartId, player, gun, 9);
		}));
		verify(cars, times(1)).damageParkedCar(cartId, 9);
		verify(cars, times(1)).damageParkedCar(any(), anyInt());

		state.removeShot(placer);
		deliver(answeredByBartizan(() -> { }));
		verify(cars, times(1)).damageParkedCar(cartId, 1);
	}

	@Test
	@DisplayName("cancelledBySomebodyElse: without a weapon in hand another plugin's refusal holds")
	void cancelledBySomebodyElse() {
		EntityDamageByEntityEvent event = leftClick(player);
		event.setCancelled(true);

		deliver(event);

		verify(cars, never()).damageParkedCar(any(), anyInt());
	}

	@Test
	@DisplayName("blast_notTwice: a blast at a box is dropped and leaves the cart's own event alone")
	void blast_notTwice() {
		state.markRecentWeaponExplosionDamage(cartId);
		EntityDamageByEntityEvent atBox = hit(box, player, DamageCause.ENTITY_EXPLOSION, 20);

		deliver(atBox);

		assertTrue(atBox.isCancelled(), "the box takes no damage");
		assertTrue(state.consumeRecentWeaponExplosionDamage(cartId), "still there for the cart's event");
		verify(cars, never()).damageParkedCar(any(), anyInt());
	}

	@Test
	@DisplayName("otherEntity_untouched: an entity that belongs to no car is none of our business")
	void otherEntity_untouched() {
		Entity other = mock(Entity.class);
		when(other.getUniqueId()).thenReturn(UUID.randomUUID());
		EntityDamageByEntityEvent event = hit(other, player, DamageCause.ENTITY_ATTACK, 1);

		deliver(event);

		assertFalse(event.isCancelled());
		assertFalse(rightClick(player, other).isCancelled());
	}
}
