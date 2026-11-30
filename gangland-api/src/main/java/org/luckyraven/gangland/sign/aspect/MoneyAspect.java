package org.luckyraven.gangland.sign.aspect;

import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.luckyraven.keystone.economy.Currency;
import org.luckyraven.keystone.economy.EconomyHandler;
import org.luckyraven.keystone.economy.exception.EconomyException;
import org.luckyraven.keystone.sign.aspect.AspectResult;
import org.luckyraven.keystone.sign.aspect.SignAspect;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;

import java.math.BigDecimal;

@RequiredArgsConstructor
public class MoneyAspect implements SignAspect {

	private final UserManager<Player> userManager;
	private final TransactionType     transactionType;

	@Override
	public AspectResult execute(Player player, ParsedSign sign) {
		User<Player> user = userManager.getUser(player);

		if (user == null) return AspectResult.failure(Messages.PLAYER_NOT_FOUND.toString());

		EconomyHandler economy = user.getEconomy();
		BigDecimal     amount  = Currency.of(sign.getPrice());

		if (transactionType == TransactionType.WITHDRAW) {
			if (amount.signum() == 0) {
				String string = Messages.FREE_TRANSACTION.toString(Messages.Type.NO_CHANGE);
				return AspectResult.successContinue(string);
			}

			try {
				economy.withdrawAmount(amount);
			} catch (EconomyException exception) {
				return AspectResult.failure(exception.getMessage());
			}

			String withdrawn = Messages.WITHDRAW_MONEY_PLAYER.toString(Messages.Type.NO_CHANGE);
			return AspectResult.success(withdrawn.replace("%amount%", Settings.formatAmount(amount)));
		} else {
			economy.depositAmount(amount);

			String deposit = Messages.DEPOSIT_MONEY_PLAYER.toString(Messages.Type.NO_CHANGE);
			return AspectResult.successContinue(deposit.replace("%amount%", Settings.formatAmount(amount)));
		}
	}

	@Override
	public boolean canExecute(Player player, ParsedSign sign) {
		User<Player> user = userManager.getUser(player);

		if (user == null) return false;

		EconomyHandler economy = user.getEconomy();

		if (transactionType == TransactionType.WITHDRAW) {
			return economy.getAmount().compareTo(Currency.of(sign.getPrice())) >= 0;
		}

		return true;
	}

	@Override
	public String failureReason(Player player, ParsedSign sign) {
		if (userManager.getUser(player) == null) return Messages.PLAYER_NOT_FOUND.toString();

		return Messages.SHOP_PURCHASE_INSUFFICIENT_FUNDS.toString()
		                                                .replace("%money_symbol%", Settings.getMoneySymbol())
		                                                .replace("%price%",
		                                                         Settings.formatAmount(Currency.of(sign.getPrice())));
	}

	@Override
	public String getName() {
		return "MoneyAspect-" + transactionType;
	}

	@Override
	public int getPriority() {
		return transactionType == TransactionType.WITHDRAW ? 100 : -100;
	}

	public enum TransactionType {
		WITHDRAW,
		DEPOSIT;
	}
}
