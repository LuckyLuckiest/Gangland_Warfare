package org.luckyraven.gangland.gadget.sign;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarKey;
import org.luckyraven.gangland.gadget.car.CarManager;
import org.luckyraven.gangland.gadget.car.CarTyres;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.gangland.sign.aspect.ItemTransferAspect;
import org.luckyraven.gangland.sign.aspect.MoneyAspect;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.sign.model.ParsedSign;

import java.util.Arrays;

/**
 * Buys cars back, whole ones only: a car a garage would charge for, because of its tyres or its durability, is refused.
 * Its price would otherwise be a cheaper way round the garage.
 */
public class CarSellSign extends AbstractCarTradeSign {

	private final CarManager     carManager;
	private final GarageMessages messages;

	public CarSellSign(@Qualifier("online") UserManager<Player> userManager, CarManager carManager, SignType signType,
	                   GarageMessages messages) {
		super(userManager, carManager, signType, MoneyAspect.TransactionType.DEPOSIT, ItemTransferAspect.TransferType.TAKE);
		this.carManager = carManager;
		this.messages   = messages;
	}

	@Override
	ItemTransferAspect itemAspect() {
		return new ItemTransferAspect(this::tradedCar, ItemTransferAspect.TransferType.TAKE,
		                              (player, held, traded) -> sameCar(held, traded) && !isWorn(held)) {
			@Override
			public String failureReason(Player player, ParsedSign sign) {
				ItemStack traded = tradedCar(sign);
				boolean   worn   = Arrays.stream(player.getInventory().getStorageContents())
				                         .anyMatch(held -> sameCar(held, traded) && isWorn(held));
				return worn ? messages.sellWorn() : super.failureReason(player, sign);
			}
		};
	}

	/** Whether a garage has work on this car, by the same maximum the garage charges by. */
	private boolean isWorn(ItemStack item) {
		if (!CarTyres.of(item).isWhole()) return true;

		ItemBuilder tags = new ItemBuilder(item);
		return tags.hasNBTTag(CarKey.CAR_DURABILITY.getKey()) &&
		       tags.getIntegerTagData(CarKey.CAR_DURABILITY.getKey()) < carManager.getCar(Car.getCarId(item)).getMaxDurability();
	}

}
