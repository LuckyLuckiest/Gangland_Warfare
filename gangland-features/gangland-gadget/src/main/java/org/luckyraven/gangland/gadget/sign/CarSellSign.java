package org.luckyraven.gangland.gadget.sign;

import org.bukkit.entity.Player;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.gadget.car.CarManager;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.gangland.sign.aspect.ItemTransferAspect;
import org.luckyraven.gangland.sign.aspect.MoneyAspect;
import org.luckyraven.keystone.bean.Qualifier;

/**
 * Buys cars back, whole ones only: a car a garage would charge for, because of its tyres or its durability, is refused.
 * Its price would otherwise be a cheaper way round the garage.
 */
public class CarSellSign extends AbstractCarTradeSign {

	private final CarSaleCheck saleCheck;

	public CarSellSign(@Qualifier("online") UserManager<Player> userManager, CarManager carManager, SignType signType,
	                   GarageMessages messages) {
		super(userManager, carManager, signType, MoneyAspect.TransactionType.DEPOSIT, ItemTransferAspect.TransferType.TAKE);
		this.saleCheck = new CarSaleCheck(carManager, messages);
	}

	@Override
	ItemTransferAspect itemAspect() {
		return takeItem(this::tradedCar, (player, held, traded) -> sameCar(held, traded), saleCheck::refusal);
	}
}
