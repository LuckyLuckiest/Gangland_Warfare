package org.luckyraven.gangland.gadget.command;

import lombok.CustomLog;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.SubArgument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.util.TriConsumer;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarModels;
import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.PaletteColor;
import org.luckyraven.gangland.gadget.car.config.CarAddon;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.util.GanglandChatUtil;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.luckyraven.keystone.bean.Qualifier;

@CustomLog
class CarGiveCommand extends SubArgument {

	private final JavaPlugin            plugin;
	private final Tree<Argument>      tree;
	private final UserManager<Player> userManager;
	private final CarAddon            carAddon;
	private final GadgetPhysicsConfig settings;
	private final CarModels           carModels;
	private final GarageMessages      messages;

	CarGiveCommand(JavaPlugin plugin, Tree<Argument> tree, Argument parent,
	               @Qualifier("online") UserManager<Player> userManager, CarAddon carAddon,
	               GadgetPhysicsConfig settings, CarModels carModels, GarageMessages messages) {
		super(plugin, "give", tree, parent);

		this.plugin    = plugin;
		this.tree        = tree;
		this.userManager = userManager;
		this.carAddon    = carAddon;
		this.settings    = settings;
		this.carModels   = carModels;
		this.messages    = messages;

		carGive();
	}

	@Override
	protected TriConsumer<Argument, CommandSender, String[]> action() {
		return (argument, sender, args) -> sender.sendMessage(
				GanglandChatUtil.setArguments(Messages.ARGUMENTS_MISSING.toString(), "<name>"));
	}

	private void carGive() {
		Argument name = new OptionalArgument(plugin, tree, (argument, sender, args) -> {
			Player       player = (Player) sender;
			User<Player> user   = userManager.getUser(player);

			if (user == null) return;

			String carName = args[2];
			int    gave    = giveCarItem(player, carName, 1, CarPaint.NONE);

			if (gave >= 0) {
				user.sendMessage(Messages.CAR_GAVE.toString()
				                                  .replace("%name%", carName)
				                                  .replace("%amount%", String.valueOf(gave)));
			} else {
				user.sendMessage(Messages.CAR_INVALID.toString().replace("%car%", carName));
			}
		}, sender -> carAddon.getCars().keySet()
				.stream().toList());

		Argument amount = new OptionalArgument(plugin, tree, (argument, sender, args) -> {
			Player       player = (Player) sender;
			User<Player> user   = userManager.getUser(player);

			if (user == null) return;

			giveAmount(player, user, args, CarPaint.NONE);
		}, sender -> List.of("<amount>"));

		Argument color = new OptionalArgument(plugin, tree, (argument, sender, args) -> {
			Player       player = (Player) sender;
			User<Player> user   = userManager.getUser(player);

			if (user == null) return;

			PaletteColor picked = settings.getGaragePalette().get(args[4]);
			if (picked == null) {
				user.sendMessage(messages.unknownColor(args[4]));
				return;
			}

			Car      car   = carAddon.getCar(args[2]);
			CarPaint paint = CarPaint.NONE;
			if (car != null) {
				Set<String> slots = carModels.paintSlots(car);
				if (slots.isEmpty()) {
					user.sendMessage(messages.notPaintable(args[2]));
					return;
				}
				String slot = slots.contains(CarPaint.BODY) ? CarPaint.BODY : slots.iterator().next();
				paint = paint.with(slot, picked.material(), picked.name());
			}

			giveAmount(player, user, args, paint);
		}, sender -> List.copyOf(settings.getGaragePalette().keySet()));

		amount.addSubArgument(color);
		name.addSubArgument(amount);
		this.addSubArgument(name);
	}

	private void giveAmount(Player player, User<Player> user, String[] args, CarPaint paint) {
		String carName = args[2];
		int    carAmount;

		try {
			carAmount = Integer.parseInt(args[3]);
		} catch (NumberFormatException exception) {
			user.sendMessage(Messages.MUST_BE_NUMBERS.toString().replace("%command%", args[3]));
			return;
		}

		if (carAmount <= 0) {
			user.sendMessage(Messages.MUST_BE_NUMBERS.toString().replace("%command%", args[3]));
			return;
		}

		int gave = giveCarItem(player, carName, carAmount, paint);

		if (gave >= 0) {
			user.sendMessage(Messages.CAR_GAVE.toString()
			                                  .replace("%name%", carName)
			                                  .replace("%amount%", String.valueOf(gave)));
			if (!paint.isNone()) {
				log.debug("CAR_EVENT give {} car={} amount={} paint={} color={}", player.getName(), carName, gave,
				          paint.slots(), paint.colorName());
			}
		} else {
			user.sendMessage(Messages.CAR_INVALID.toString().replace("%car%", carName));
		}
	}

	/**
	 * @return the actual number of items given (after the 36-stack cap), or {@code -1} if {@code name} names no car
	 */
	private int giveCarItem(Player player, String name, int amount, CarPaint paint) {
		Car car = carAddon.getCar(name);

		if (car == null) return -1;

		ItemStack       sampleItem   = car.buildItem(player, paint);
		int             maxStackSize = sampleItem.getMaxStackSize();
		// Defensive floor/cap (review I2): the command layer already rejects amount <= 0 before calling this
		// method, but clamping here too means a non-positive amount can never produce a negative array size
		// (NegativeArraySizeException) regardless of caller.
		int             cappedAmount = Math.max(0, Math.min(amount, 36 * maxStackSize));
		int             slots        = (int) Math.ceil(cappedAmount / (double) maxStackSize);
		int             amountLeft   = cappedAmount;
		PlayerInventory inventory    = player.getInventory();
		ItemStack[]     items        = new ItemStack[slots];

		for (int i = 0; i < items.length; ++i) {
			int amountGive = Math.min(amountLeft, maxStackSize);

			if (amountGive <= 0) break;

			ItemStack item = car.buildItem(player, paint);
			item.setAmount(amountGive);
			items[i] = item;
			           amountLeft -= amountGive;
		}

		Map<Integer, ItemStack> left = inventory.addItem(items);

		for (ItemStack item : left.values()) {
			player.getWorld().dropItemNaturally(player.getLocation(), item);
		}

		return cappedAmount;
	}

}
