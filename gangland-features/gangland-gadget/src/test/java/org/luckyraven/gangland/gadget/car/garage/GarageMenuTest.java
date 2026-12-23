package org.luckyraven.gangland.gadget.car.garage;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarModels;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.PaletteColor;
import org.luckyraven.gangland.gadget.car.access.CarAccessPolicy;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.cooldown.CooldownService;
import org.luckyraven.keystone.economy.EconomyHandler;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.message.MessageProvider;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.RecordingNbtAccessor;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Garages G4: which cars the menu offers, what is greyed, and the money: checked at the click, taken once, given back.
 * The menus, the access policy and the balance are real; the car service is a mock with a car's state behind it.
 */
@DisplayName("GarageMenu")
class GarageMenuTest {

	private static final int REPAINT = 11;
	private static final int REPAIR  = 13;
	private static final int TYRES   = 15;

	private final UUID                     me       = UUID.randomUUID();
	private final Player                   player   = mock(Player.class);
	private final World                    world    = mock(World.class);
	private final CarService               cars     = mock(CarService.class);
	private final CarModels                models   = mock(CarModels.class);
	private final GadgetPhysicsConfig      settings = mock(GadgetPhysicsConfig.class);
	private final InventoryService         service  = new InventoryService(mock(CooldownService.class));
	private final EconomyHandler           economy  = new EconomyHandler(new BigDecimal("1000"), null, false);
	private final Map<UUID, ParkedVehicle> parked   = new LinkedHashMap<>();
	private final Map<UUID, Integer>       flat     = new LinkedHashMap<>();
	private final Garage                   garage   = new Garage(7, "Downtown", "world",
	                                                             RegionShape.Cuboid.of(0, 63, 0, 9, 69, 9), null);

	private BukkitStatics  bukkit;
	private GarageMessages messages;
	private GarageMenu     menu;

	private IRepository<Garage> rows;
	private GarageRegistry      garages;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() throws Exception {
		BukkitRegistryFixture.install();
		NbtBridge.install(new RecordingNbtAccessor());
		bukkit = BukkitStatics.install();
		bukkit.statics().when(Bukkit::getItemFactory).thenReturn(mock(ItemFactory.class));
		bukkit.statics().when(() -> Bukkit.createInventory(any(InventoryHolder.class), anyInt(), anyString()))
		      .thenAnswer(call -> inventory(call.getArgument(0), call.getArgument(1)));

		// see GiveCommandNumberMessageTest: the core messages substitute the money symbol
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		field.set(null, "$");
		MessageProvider provider = mock(MessageProvider.class);
		when(provider.getString(anyString())).thenAnswer(call -> call.getArgument(0));
		Messages.init(provider);
		FileHandler file = mock(FileHandler.class);
		when(file.getFileConfiguration()).thenReturn(new YamlConfiguration());
		messages = spy(new GarageMessages(file));

		when(world.getName()).thenReturn("world");
		when(player.getUniqueId()).thenReturn(me);
		when(player.getName()).thenReturn("Racer");
		when(player.getOpenInventory()).thenReturn(mock(InventoryView.class));

		when(settings.getGarageRepaintPrice("sports_car")).thenReturn(500.0);
		when(settings.getGarageRepairPrice("sports_car")).thenReturn(2.0);
		when(settings.getGarageTyrePrice("sports_car")).thenReturn(150.0);
		when(settings.isGarageRepaintEnabled()).thenReturn(true);
		when(settings.isGarageRepairEnabled()).thenReturn(true);
		when(settings.isGarageTyresEnabled()).thenReturn(true);
		Map<String, PaletteColor> palette = new LinkedHashMap<>();
		palette.put("blue", new PaletteColor("blue", "blue", Material.BLUE_CONCRETE, null));
		palette.put("gold", new PaletteColor("gold", "golden", Material.GOLD_BLOCK, 900.0));
		palette.put("red", new PaletteColor("red", "red", Material.RED_CONCRETE, null));
		when(settings.getGaragePalette()).thenReturn(palette);

		when(cars.getParkedVehicles()).thenReturn(parked);
		when(cars.getParkedVehicle(any())).thenAnswer(call -> parked.get(call.<UUID>getArgument(0)));
		when(cars.missingDurability(any())).thenAnswer(call -> {
			ParkedVehicle car = parked.get(call.<UUID>getArgument(0));
			return car == null ? 0 : car.getCar().getMaxDurability() - car.getDurability();
		});
		when(cars.repair(any())).thenAnswer(call -> {
			parked.get(call.<UUID>getArgument(0)).setDurability(500);
			return true;
		});
		when(cars.missingTyres(any())).thenAnswer(call -> flat.getOrDefault(call.<UUID>getArgument(0), 0));
		when(cars.fitTyres(any())).thenAnswer(call -> flat.remove(call.<UUID>getArgument(0)) != null);
		slots("Body");
		when(models.repaint(any(), anyString(), any(), anyString())).thenAnswer(call -> {
			ParkedVehicle car = parked.get(call.<UUID>getArgument(0));
			car.setPaint(car.getPaint().with(call.getArgument(1), call.getArgument(2), call.getArgument(3)));
			return true;
		});

		rows = mock(IRepository.class);
		when(rows.loadAll()).thenReturn(List.of(garage));
		garages = new GarageRegistry(rows);
		garages.onInitialize(true);

		User<Player> user = mock(User.class);
		when(user.getEconomy()).thenReturn(economy);
		UserManager<Player> users = mock(UserManager.class);
		when(users.getUser(player)).thenReturn(user);
		menu = new GarageMenu(messages, service, cars, models, new CarAccessPolicy((a, b) -> false), garages, settings,
		                      users);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
		NbtBridge.reset();
	}

	private static Inventory inventory(InventoryHolder holder, int size) {
		ItemStack[] contents = new ItemStack[size];
		Inventory   made     = mock(Inventory.class);
		when(made.getHolder()).thenReturn(holder);
		when(made.getSize()).thenReturn(size);
		when(made.getItem(anyInt())).thenAnswer(call -> contents[call.<Integer>getArgument(0)]);
		doAnswer(call -> contents[call.<Integer>getArgument(0)] = call.getArgument(1)).when(made).setItem(anyInt(), any());
		return made;
	}

	private void slots(String... names) {
		when(models.paintSlots(any())).thenReturn(new LinkedHashSet<>(List.of(names)));
	}

	/** Parks a red car with a maximum durability of 500 at x = z = {@code at}. */
	private UUID park(UUID placer, int durability, double at) {
		return park(placer, durability, at, Map.of("Body", Material.RED_CONCRETE));
	}

	private UUID park(UUID placer, int durability, double at, Map<String, Material> paint) {
		UUID cart = UUID.randomUUID();
		Car  car  = Car.builder().carId("sports_car").displayName("Sports Car").itemMaterial(Material.MINECART)
		               .lore(List.of()).maxDurability(500).model("sports_car")
		               .paint(paint).colorName("red").build();
		parked.put(cart, new ParkedVehicle(mock(VehicleEntity.class), car, placer, 0, 0, durability, null));
		moveTo(cart, at);
		return cart;
	}

	private void moveTo(UUID cart, double at) {
		Entity entity = mock(Minecart.class);
		when(entity.isValid()).thenReturn(true);
		when(entity.getLocation()).thenReturn(new Location(world, at, 64, at));
		when(models.cartOf(cart)).thenReturn(entity);
	}

	private ChestMenu open() {
		return (ChestMenu) service.tracker().currentMenuOf(player);
	}

	private Material icon(int slot) {
		return open().bukkitInventory().getItem(slot).getType();
	}

	private void click(int slot) {
		click(open(), slot);
	}

	/** A click on a menu the client may have seen before the last one was handled. */
	private void click(ChestMenu on, int slot) {
		InventoryClickEvent event = mock(InventoryClickEvent.class);
		when(event.getRawSlot()).thenReturn(slot);
		when(event.getClick()).thenReturn(ClickType.LEFT);
		on.dispatchClick(event, player);
	}

	private void assertBalance(String expected) {
		assertEquals(0, new BigDecimal(expected).compareTo(economy.getAmount()), "balance is " + economy.getAmount());
	}

	private long carsOffered() {
		return IntStream.range(0, 9).filter(slot -> icon(slot) == Material.MINECART).count();
	}

	@Test
	@DisplayName("no car of the player inside: he is told to park, and no menu opens")
	void noCar() {
		park(UUID.randomUUID(), 500, 5);
		park(me, 500, 40);
		UUID police = park(me, 500, 5);
		when(cars.isTransient(police)).thenReturn(true);

		menu.open(player, garage);

		assertNull(open());
		verify(player).sendMessage(messages.parkInside());
	}

	@Test
	@DisplayName("one car: straight to its services; nothing to repair and whole tyres are greyed")
	void oneCar() {
		park(me, 500, 5);

		menu.open(player, garage);

		assertEquals(27, open().size());
		assertTrue(icon(REPAINT) != Material.GRAY_DYE);
		assertEquals(Material.GRAY_DYE, icon(REPAIR));
		assertEquals(Material.GRAY_DYE, icon(TYRES));
		verify(messages, times(2)).menuNothingToDo();
		click(REPAIR);
		click(TYRES);
		assertBalance("1000");
	}

	@Test
	@DisplayName("several cars: a list of the usable ones, and the click opens the services of that car, which alone is paid for")
	void severalCars() {
		UUID first  = park(me, 450, 5);
		UUID second = park(null, 350, 6);
		park(UUID.randomUUID(), 500, 5);

		menu.open(player, garage);

		assertEquals(9, open().size());
		assertEquals(2, carsOffered());
		click(1);
		assertEquals(27, open().size());
		click(REPAIR);
		verify(cars).repair(second);
		verify(cars, never()).repair(first);
		assertBalance("700");
	}

	@Test
	@DisplayName("the services show their prices")
	void prices() {
		UUID cart = park(me, 350, 5);
		flat.put(cart, 4);

		menu.open(player, garage);

		verify(messages).menuPriceFrom("$500");
		verify(messages).menuPrice("$300");
		verify(messages).menuPrice("$600");
	}

	@Test
	@DisplayName("a repair takes the points times the price, once, also with two fast clicks")
	void repairOnce() {
		UUID cart = park(me, 350, 5);
		menu.open(player, garage);
		ChestMenu seen = open();

		click(seen, REPAIR);
		click(seen, REPAIR);

		verify(cars).repair(cart);
		assertBalance("700");
		assertEquals(Material.GRAY_DYE, icon(REPAIR));
	}

	@Test
	@DisplayName("a click never costs more than the price it showed: a car hit after the menu opened shows its new price first")
	void priceRose() {
		UUID cart = park(me, 400, 5);
		menu.open(player, garage);
		parked.get(cart).setDurability(300);

		click(REPAIR);

		verify(cars, never()).repair(cart);
		assertBalance("1000");

		click(REPAIR);

		verify(cars).repair(cart);
		assertBalance("600");
	}

	@Test
	@DisplayName("a price that fell since the menu opened is taken as it is now")
	void priceFell() {
		UUID cart = park(me, 300, 5);
		menu.open(player, garage);
		parked.get(cart).setDurability(400);

		click(REPAIR);

		assertBalance("800");
	}

	@Test
	@DisplayName("new tyres cost their price each, once")
	void tyresOnce() {
		UUID cart = park(me, 500, 5);
		flat.put(cart, 2);
		menu.open(player, garage);
		ChestMenu seen = open();

		click(seen, TYRES);
		click(seen, TYRES);

		verify(cars).fitTyres(cart);
		assertBalance("700");
	}

	@Test
	@DisplayName("a repaint of a one-slot model goes straight to the palette, and the color it has is greyed")
	void repaint() {
		UUID cart = park(me, 500, 5);
		menu.open(player, garage);

		click(REPAINT);
		assertEquals(Material.GRAY_DYE, icon(2), "the car's factory color is red");
		ChestMenu palette = open();
		click(palette, 0);
		click(palette, 0);

		verify(models).repaint(cart, "Body", Material.BLUE_CONCRETE, "blue");
		assertBalance("500");
		assertEquals(27, open().size(), "back to the services");
	}

	@Test
	@DisplayName("a body in the model's own material has the color its type names, so that one is greyed")
	void factoryColor() {
		UUID cart = park(me, 500, 5, Map.of());
		menu.open(player, garage);

		click(REPAINT);
		assertEquals(Material.GRAY_DYE, icon(2));
		click(0);
		click(REPAINT);
		assertEquals(Material.GRAY_DYE, icon(0));
		assertEquals(Material.RED_CONCRETE, icon(2), "red again for a car painted blue");
		verify(models).repaint(cart, "Body", Material.BLUE_CONCRETE, "blue");
	}

	@Test
	@DisplayName("a color with its own price costs that; two slots ask for the part first")
	void repaintASlot() {
		slots("Body", "Doors");
		UUID cart = park(me, 500, 5);
		menu.open(player, garage);

		click(REPAINT);
		click(1);
		click(1);

		verify(models).repaint(cart, "Doors", Material.GOLD_BLOCK, "golden");
		assertBalance("100");
	}

	@Test
	@DisplayName("a car with no paint slot cannot be repainted")
	void notPaintable() {
		slots();
		park(me, 500, 5);

		menu.open(player, garage);

		assertEquals(Material.GRAY_DYE, icon(REPAINT));
		verify(messages).notPaintable("Sports Car");
	}

	@Test
	@DisplayName("a short balance changes nothing on the car and takes nothing")
	void shortBalance() {
		economy.setAmount(new BigDecimal("299.99"));
		park(me, 350, 5);
		menu.open(player, garage);

		click(REPAIR);

		verify(cars, never()).repair(any());
		assertBalance("299.99");
		verify(player).sendMessage(contains("Insufficient_Funds"));
	}

	@Test
	@DisplayName("a car mounted, picked up or destroyed, moved out, or no longer the player's: closed, told, not charged")
	void carGone() {
		UUID cart = park(me, 350, 5);
		menu.open(player, garage);
		ParkedVehicle car = parked.remove(cart);
		click(REPAIR);

		parked.put(cart, car);
		menu.open(player, garage);
		moveTo(cart, 40);
		click(REPAINT);

		moveTo(cart, 5);
		menu.open(player, garage);
		parked.put(cart, new ParkedVehicle(car.getEntity(), car.getCar(), UUID.randomUUID(), 0, 0, 350, null));
		click(REPAIR);

		verify(player, times(3)).closeInventory();
		verify(messages, times(3)).carGone();
		verify(cars, never()).repair(any());
		assertBalance("1000");
	}

	@Test
	@DisplayName("a garage removed while its menu is open, also when a new one elsewhere has its id: closed, told, not charged")
	void garageGone() {
		park(me, 350, 5);
		menu.open(player, garage);
		garages.remove(garage);
		click(REPAIR);

		garages.onInitialize(false);
		menu.open(player, garage);
		when(rows.loadAll()).thenReturn(
				List.of(new Garage(7, "Uptown", "world", RegionShape.Cuboid.of(50, 63, 50, 59, 69, 59), null)));
		garages.onInitialize(false);
		click(REPAIR);

		verify(player, times(2)).closeInventory();
		verify(messages, times(2)).carGone();
		verify(cars, never()).repair(any());
		assertBalance("1000");
	}

	@Test
	@DisplayName("work that fails after the charge gives the money back")
	void refund() {
		park(me, 350, 5);
		doReturn(false).when(cars).repair(any());
		menu.open(player, garage);
		click(REPAIR);
		assertBalance("1000");

		doThrow(new IllegalStateException("no")).when(cars).repair(any());
		click(REPAIR);
		assertBalance("1000");
		verify(messages, times(2)).workFailed();
	}

	@Test
	@DisplayName("a price of 0 is free, also with nothing on the account")
	void free() {
		economy.setAmount(BigDecimal.ZERO);
		when(settings.getGarageRepairPrice("sports_car")).thenReturn(0.0);
		UUID cart = park(me, 350, 5);
		menu.open(player, garage);

		click(REPAIR);

		verify(cars).repair(cart);
		assertBalance("0");
		verify(player, never()).sendMessage(anyString());
		verify(messages, atLeastOnce()).menuPrice("$0");
	}

	@Test
	@DisplayName("a car type's price that rose while the menu was open is shown first, then charged")
	void carPriceRose() {
		UUID cart = park(me, 500, 5);
		flat.put(cart, 1);
		menu.open(player, garage);
		when(settings.getGarageTyrePrice("sports_car")).thenReturn(400.0);

		click(TYRES);
		verify(cars, never()).fitTyres(cart);
		assertBalance("1000");

		click(TYRES);
		assertBalance("600");
	}

	@Test
	@DisplayName("a service that is off has no entry")
	void servicesOff() {
		when(settings.isGarageRepaintEnabled()).thenReturn(false);
		when(settings.isGarageRepairEnabled()).thenReturn(false);
		when(settings.isGarageTyresEnabled()).thenReturn(false);
		park(me, 350, 5);

		menu.open(player, garage);

		for (int slot : new int[]{REPAINT, REPAIR, TYRES}) assertEquals(Material.BLACK_STAINED_GLASS_PANE, icon(slot));
	}

	@Test
	@DisplayName("a service turned off while its menu was open sells nothing")
	void turnedOffWhileOpen() {
		slots("Body", "Doors");
		UUID cart = park(me, 350, 5);
		flat.put(cart, 1);
		menu.open(player, garage);
		ChestMenu services = open();
		click(REPAINT);
		ChestMenu parts = open();
		click(0);
		ChestMenu palette = open();
		when(settings.isGarageRepaintEnabled()).thenReturn(false);
		when(settings.isGarageRepairEnabled()).thenReturn(false);
		when(settings.isGarageTyresEnabled()).thenReturn(false);

		click(palette, 0);
		click(parts, 0);
		assertEquals(27, open().size(), "back to the services, not to an empty palette");
		click(services, REPAIR);
		click(services, TYRES);
		click(services, REPAINT);

		verify(models, never()).repaint(any(), anyString(), any(), anyString());
		verify(cars, never()).repair(any());
		verify(cars, never()).fitTyres(any());
		assertEquals(27, open().size());
		assertBalance("1000");
	}

	@Test
	@DisplayName("a palette larger than a chest shows the first 54 colors")
	void largePalette() {
		Map<String, PaletteColor> many = new LinkedHashMap<>();
		for (int i = 0; i < 60; i++) many.put("c" + i, new PaletteColor("c" + i, "c" + i, Material.BLUE_CONCRETE, null));
		when(settings.getGaragePalette()).thenReturn(many);
		park(me, 500, 5);
		menu.open(player, garage);

		click(REPAINT);

		assertEquals(54, open().size());
		assertEquals(Set.of(Material.BLUE_CONCRETE), Set.of(icon(0)));
	}

}
