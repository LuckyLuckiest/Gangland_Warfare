package org.luckyraven.gangland.gadget.car.garage;

import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarModels;
import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.PaletteColor;
import org.luckyraven.gangland.gadget.car.access.CarAccessPolicy;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.economy.Currency;
import org.luckyraven.keystone.economy.EconomyHandler;
import org.luckyraven.keystone.economy.exception.EconomyException;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.inventory.chest.ChestMenuBuilder;
import org.luckyraven.keystone.inventory.click.ClickHandler;
import org.luckyraven.keystone.inventory.component.FillComponent;
import org.luckyraven.keystone.inventory.component.ItemComponent;
import org.luckyraven.keystone.item.ItemBuilder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * What a mechanic offers: a repaint, a repair and new tyres for a car parked in his garage. Nothing a menu shows is
 * trusted: each click looks again at the car, at what there is to do and at the price, then takes the money, then does the
 * work.
 *
 * @since 0.24.0
 */
@CustomLog
@RequiredArgsConstructor
public final class GarageMenu {

	private static final int SLOT_CAR     = 4;
	private static final int SLOT_REPAINT = 11;
	private static final int SLOT_REPAIR  = 13;
	private static final int SLOT_TYRES   = 15;

	/** The second click of a double click does not land on the menu the first one opened. */
	private static final int CLICK_DELAY_MILLIS = 250;

	// ponytail: a list is one page; Keystone's PagedRegion when a palette or a garage outgrows it
	private static final int MAX_ENTRIES = 54;

	private final GarageMessages      messages;
	private final InventoryService    inventories;
	private final CarService          cars;
	private final CarModels           models;
	private final CarAccessPolicy     access;
	private final GarageRegistry      garages;
	private final GadgetPhysicsConfig settings;
	private final UserManager<Player> users;

	/** Opens the menu of {@code garage} for {@code player}: his one car in it, or a list to pick one from. */
	public void open(Player player, Garage garage) {
		List<UUID> inside = cars.getParkedVehicles().keySet().stream()
		                        .filter(cart -> usable(player, garage, cart) != null).toList();
		log.debug("CAR_EVENT garage open {} garage={} cars={}", player.getName(), garage.name(), inside.size());

		if (inside.isEmpty()) player.sendMessage(messages.parkInside());
		else if (inside.size() == 1) services(player, garage, inside.get(0));
		else pickCar(player, garage, inside);
	}

	/**
	 * The car while it is parked in the garage and the player may use it, else null; never a police car. The garage is the
	 * one of that id as it is now: an open menu outlives a removed one.
	 */
	private @Nullable ParkedVehicle usable(Player player, Garage garage, UUID cart) {
		Garage now = garages.get(garage.id());
		if (now == null) return null;
		ParkedVehicle parked = cars.getParkedVehicle(cart);
		if (parked == null || cars.isTransient(cart) || !access.canUse(player, parked.getPlacerUUID())) return null;
		Entity entity = models.cartOf(cart);
		return entity != null && entity.isValid() && now.contains(entity.getLocation()) ? parked : null;
	}

	// ------------------------------------------------------------------
	// The menus
	// ------------------------------------------------------------------

	private void pickCar(Player player, Garage garage, List<UUID> inside) {
		List<ItemComponent> entries = new ArrayList<>();
		for (UUID cart : inside) {
			entries.add(ItemComponent.of(carItem(player, cart))
			                         .onLeftClick(onCar(garage, cart, clicker -> services(clicker, garage, cart))));
		}
		openList(player, messages.menuPickCar(), entries);
	}

	private void services(Player player, Garage garage, UUID cart) {
		Car        car       = cars.getParkedVehicle(cart).getCar();
		BigDecimal cheapest  = settings.getGaragePalette().values().stream().map(color -> priceOf(color, car))
		                               .min(Comparator.naturalOrder()).orElse(null);
		boolean    paintable = cheapest != null && !models.paintSlots(car).isEmpty();

		ItemComponent repaint = entry(Material.ORANGE_DYE, messages.menuRepaint(), paintable,
		                              paintable ? messages.menuPriceFrom(money(cheapest))
		                                        : messages.notPaintable(car.getDisplayName()),
		                              onCar(garage, cart, clicker -> pickPart(clicker, garage, cart)));

		ChestMenuBuilder menu = menu(messages.menuServices(car.getDisplayName()), 3)
				.slot(SLOT_CAR, ItemComponent.of(carItem(player, cart)));
		// a service that is off has no entry; its price is null too, for a menu that was open before the reload
		if (settings.isGarageRepaintEnabled()) menu.slot(SLOT_REPAINT, repaint);
		if (settings.isGarageRepairEnabled()) {
			menu.slot(SLOT_REPAIR, paid(garage, cart, Material.ANVIL, messages.menuRepair(), "repair",
			                            () -> repairPrice(cart), () -> cars.repair(cart)));
		}
		if (settings.isGarageTyresEnabled()) {
			menu.slot(SLOT_TYRES, paid(garage, cart, Material.BLACK_CONCRETE, messages.menuTyres(), "tyres",
			                           () -> tyrePrice(cart), () -> cars.fitTyres(cart)));
		}
		menu.build().open(player);
	}

	/** A model with one paint slot goes straight to its palette. */
	private void pickPart(Player player, Garage garage, UUID cart) {
		if (!settings.isGarageRepaintEnabled()) {
			services(player, garage, cart);
			return;
		}
		List<String> slots = List.copyOf(models.paintSlots(cars.getParkedVehicle(cart).getCar()));
		if (slots.size() == 1) {
			pickColor(player, garage, cart, slots.get(0));
			return;
		}

		List<ItemComponent> entries = new ArrayList<>();
		for (String slot : slots) {
			Material now = paintOf(cart, slot);
			entries.add(ItemComponent.of(now == null ? Material.PAPER : now).name("&f" + slot.replace('_', ' '))
			                         .onLeftClick(onCar(garage, cart, clicker -> pickColor(clicker, garage, cart, slot))));
		}
		openList(player, messages.menuPickPart(), entries);
	}

	private void pickColor(Player player, Garage garage, UUID cart, String slot) {
		if (!settings.isGarageRepaintEnabled()) {
			services(player, garage, cart);
			return;
		}
		List<ItemComponent> entries = new ArrayList<>();
		settings.getGaragePalette().forEach((id, color) -> entries.add(
				paid(garage, cart, color.material(), "&f" + color.name(), "repaint", () -> repaintPrice(cart, slot, id),
				     () -> repaint(cart, slot, id))));
		openList(player, messages.menuPickColor(), entries);
	}

	/** In the color the palette has at the click, as its price is. */
	private boolean repaint(UUID cart, String slot, String id) {
		PaletteColor color = settings.getGaragePalette().get(id);
		return models.repaint(cart, slot, color.material(), color.name());
	}

	private void openList(Player player, String title, List<ItemComponent> entries) {
		int              shown = Math.min(entries.size(), MAX_ENTRIES);
		ChestMenuBuilder menu  = menu(title, Math.max(1, (shown + 8) / 9));
		for (int slot = 0; slot < shown; slot++) menu.slot(slot, entries.get(slot));
		menu.build().open(player);
	}

	private ChestMenuBuilder menu(String title, int rows) {
		return ChestMenu.builder(inventories).title(title).rows(rows).clickDelay(CLICK_DELAY_MILLIS)
		                .fill(FillComponent.of(Material.BLACK_STAINED_GLASS_PANE).name(" "));
	}

	/** The car's own item with its color, its durability and the tyres to replace as the lore. */
	private ItemStack carItem(Player player, UUID cart) {
		ParkedVehicle parked = cars.getParkedVehicle(cart);
		Car           car    = parked.getCar();
		List<String>  lore   = new ArrayList<>();
		String        color  = car.colorNameOf(parked.getPaint());
		String        line   = messages.colorLine();
		if (color != null && !line.isBlank()) lore.add(line.replace("%color%", color));
		lore.add(messages.menuDurability(parked.getDurability(), car.getMaxDurability()));
		int tyres = cars.missingTyres(cart);
		if (tyres > 0) lore.add(messages.menuMissingTyres(tyres));
		return new ItemBuilder(car.buildItem(player, parked.getPaint())).setLore(lore).build();
	}

	private static ItemComponent entry(Material icon, String name, boolean open, String lore, ClickHandler onClick) {
		ItemComponent entry = ItemComponent.of(open ? icon : Material.GRAY_DYE).name(name).lore(lore);
		return open ? entry.onLeftClick(onClick) : entry;
	}

	/** An entry that costs money; {@code price} answers null when there is nothing to do. */
	private ItemComponent paid(Garage garage, UUID cart, Material icon, String name, String service,
	                           Supplier<BigDecimal> price, BooleanSupplier work) {
		BigDecimal now = price.get();
		return entry(icon, name, now != null, now == null ? messages.menuNothingToDo() : messages.menuPrice(money(now)),
		             onCar(garage, cart, clicker -> pay(clicker, garage, cart, service, now, price, work)));
	}

	// ------------------------------------------------------------------
	// The clicks
	// ------------------------------------------------------------------

	/** Runs {@code action} while the car is still there for the player, else closes the menu and says so. */
	private ClickHandler onCar(Garage garage, UUID cart, Consumer<Player> action) {
		return click -> {
			Player player = click.player();
			if (usable(player, garage, cart) != null) {
				action.accept(player);
				return;
			}
			log.debug("CAR_EVENT garage gone {} garage={} cart={}", player.getName(), garage.name(), cart);
			player.closeInventory();
			player.sendMessage(messages.carGone());
		};
	}

	private void pay(Player player, Garage garage, UUID cart, String service, BigDecimal shown,
	                 Supplier<BigDecimal> priceNow, BooleanSupplier work) {
		BigDecimal price = priceNow.get();
		if (price == null || price.compareTo(shown) > 0) {
			// done since the menu was drawn (the second of two fast clicks), or dearer than the player was shown
			services(player, garage, cart);
			return;
		}
		User<Player> user = users.getUser(player);
		if (user == null) {
			player.sendMessage(Messages.PLAYER_NOT_FOUND.toString());
			return;
		}

		EconomyHandler economy = user.getEconomy();
		String         type    = cars.getParkedVehicle(cart).getCar().getCarId();
		if (economy.getAmount().compareTo(price) < 0) {
			log.debug("CAR_EVENT garage short {} garage={} car={} service={} price={} balance={}", player.getName(),
			          garage.name(), type, service, price.toPlainString(), economy.getAmount().toPlainString());
			player.sendMessage(Messages.SHOP_PURCHASE_INSUFFICIENT_FUNDS.toString()
			                                                            .replace("%money_symbol%", Settings.getMoneySymbol())
			                                                            .replace("%price%", Settings.formatAmount(price)));
			return;
		}
		if (price.signum() > 0) {
			try {
				economy.withdrawAmount(price);
			} catch (EconomyException exception) {
				player.sendMessage(exception.getMessage());
				return;
			}
		}
		log.debug("CAR_EVENT garage pay {} garage={} car={} service={} price={} balance={}", player.getName(),
		          garage.name(), type, service, price.toPlainString(), economy.getAmount().toPlainString());

		boolean done = false;
		try {
			done = work.getAsBoolean();
		} finally {
			// also when the work threw; the menu's own guard reports that
			if (!done) refund(player, garage, type, service, price, economy);
		}
		if (done && price.signum() > 0) {
			player.sendMessage(Messages.WITHDRAW_MONEY_PLAYER.toString().replace("%amount%", Settings.formatAmount(price)));
		}
		services(player, garage, cart);
	}

	private void refund(Player player, Garage garage, String type, String service, BigDecimal price,
	                    EconomyHandler economy) {
		try {
			economy.depositAmount(price);
		} catch (EconomyException exception) {
			log.error("The {} of {} in garage {} failed and {} could not be paid back: {}", service, player.getName(),
			          garage.name(), price.toPlainString(), exception.getMessage());
			return;
		}
		log.debug("CAR_EVENT garage refund {} garage={} car={} service={} price={} balance={}", player.getName(),
		          garage.name(), type, service, price.toPlainString(), economy.getAmount().toPlainString());
		player.sendMessage(messages.workFailed());
	}

	// ------------------------------------------------------------------
	// The prices
	// ------------------------------------------------------------------

	/**
	 * What painting the slot in that color costs; null = repaints are off, or the color is gone from the palette or already
	 * on the slot.
	 */
	private @Nullable BigDecimal repaintPrice(UUID cart, String slot, String id) {
		PaletteColor color = settings.getGaragePalette().get(id);
		if (color == null || !settings.isGarageRepaintEnabled()) return null;
		Material now = paintOf(cart, slot);
		// a body in the model's own material: only its type's word for the color is known
		boolean same = now != null ? now == color.material()
		                           : slot.equals(CarPaint.BODY) &&
		                             color.name().equalsIgnoreCase(cars.getParkedVehicle(cart).getCar().getColorName());
		return same ? null : priceOf(color, cars.getParkedVehicle(cart).getCar());
	}

	/** The color's own price, else the car type's, else the shared one. */
	private BigDecimal priceOf(PaletteColor color, Car car) {
		return Currency.of(Objects.requireNonNullElseGet(color.price(),
		                                                 () -> settings.getGarageRepaintPrice(car.getCarId())));
	}

	/** Null = nothing to do, or repairs are off. */
	private @Nullable BigDecimal repairPrice(UUID cart) {
		if (!settings.isGarageRepairEnabled()) return null;
		String type = cars.getParkedVehicle(cart).getCar().getCarId();
		return priceOf(settings.getGarageRepairPrice(type), cars.missingDurability(cart));
	}

	/** Null = nothing to do, or new tyres are off. */
	private @Nullable BigDecimal tyrePrice(UUID cart) {
		if (!settings.isGarageTyresEnabled()) return null;
		String type = cars.getParkedVehicle(cart).getCar().getCarId();
		return priceOf(settings.getGarageTyrePrice(type), cars.missingTyres(cart));
	}

	/** Null = nothing to do. */
	private static @Nullable BigDecimal priceOf(double each, int amount) {
		return amount == 0 ? null : Currency.of(BigDecimal.valueOf(each).multiply(BigDecimal.valueOf(amount)));
	}

	/** The slot's material as far as it is known: the car's own paint, else its type's; null = the model's own. */
	private @Nullable Material paintOf(UUID cart, String slot) {
		ParkedVehicle parked = cars.getParkedVehicle(cart);
		Material      own    = parked.getPaint().materials().get(slot);
		return own != null ? own : parked.getCar().getPaint().get(slot);
	}

	private static String money(BigDecimal price) {
		return Settings.getMoneySymbol() + Settings.formatAmount(price);
	}

}
