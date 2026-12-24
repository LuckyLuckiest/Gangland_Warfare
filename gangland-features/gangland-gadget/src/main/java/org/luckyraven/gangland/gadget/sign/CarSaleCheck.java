package org.luckyraven.gangland.gadget.sign;

import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarKey;
import org.luckyraven.gangland.gadget.car.CarManager;
import org.luckyraven.gangland.gadget.car.CarTyres;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.sign.extension.SignSaleCheck;
import org.luckyraven.keystone.item.ItemBuilder;

/** No sign buys a car with a flat or damaged tyre or missing durability: a garage has to fix it first. */
public class CarSaleCheck implements SignSaleCheck {

	private final CarManager     carManager;
	private final GarageMessages messages;

	public CarSaleCheck(CarManager carManager, GarageMessages messages) {
		this.carManager = carManager;
		this.messages   = messages;
	}

	@Override
	@Nullable
	public String refusal(ItemStack held) {
		String id = Car.getCarId(held);
		return id != null && isWorn(held, carManager.getCar(id)) ? messages.sellWorn() : null;
	}

	/** Without a {@code car}, a type that left the config, there is no maximum to compare the durability with. */
	private static boolean isWorn(ItemStack item, @Nullable Car car) {
		if (!CarTyres.of(item).isWhole()) return true;

		ItemBuilder tags = new ItemBuilder(item);
		return car != null && tags.hasNBTTag(CarKey.CAR_DURABILITY.getKey()) &&
		       tags.getIntegerTagData(CarKey.CAR_DURABILITY.getKey()) < car.getMaxDurability();
	}
}
