package org.luckyraven.gangland.gadget.sign;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.luckyraven.keystone.color.Color;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarManager;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.keystone.sign.aspect.AspectResult;
import org.luckyraven.gangland.sign.aspect.ItemTransferAspect;
import org.luckyraven.gangland.sign.aspect.MoneyAspect;
import org.luckyraven.keystone.sign.aspect.SignAspect;
import org.luckyraven.keystone.sign.bulk.BulkActionPreview;
import org.luckyraven.keystone.sign.bulk.BulkSignHandler;
import org.luckyraven.keystone.sign.handler.AspectBasedSignHandler;
import org.luckyraven.keystone.sign.handler.SignHandler;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.keystone.sign.model.SignFormat;
import org.luckyraven.keystone.sign.model.SignLineFormat;
import org.luckyraven.keystone.sign.parser.SignParser;
import org.luckyraven.gangland.sign.parser.TradeSignParser;
import org.luckyraven.keystone.sign.registry.SignTypeDefinition;
import org.luckyraven.gangland.sign.type.trade.BaseTradeSign;
import org.luckyraven.keystone.sign.validation.SignValidator;

import java.util.List;
/**
 * The shared body of {@link CarBuySign} and {@link CarSellSign}: they differ only in the money direction and the
 * item-transfer direction, which the subclass passes up.
 */
abstract class AbstractCarTradeSign extends BaseTradeSign implements BulkSignHandler {

	private final UserManager<Player>             userManager;
	private final CarManager                      carManager;
	private final SignType                        signType;
	private final MoneyAspect.TransactionType     transactionType;
	private final ItemTransferAspect.TransferType transferType;

	private SignHandler handler;

	AbstractCarTradeSign(UserManager<Player> userManager, CarManager carManager, SignType signType,
	                     MoneyAspect.TransactionType transactionType, ItemTransferAspect.TransferType transferType) {
		this.userManager     = userManager;
		this.carManager      = carManager;
		this.signType        = signType;
		this.transactionType = transactionType;
		this.transferType    = transferType;
	}

	@Override
	public SignTypeDefinition createDefinition() {
		SignValidator validator = new CarSignValidator(signType, carManager);
		SignParser    parser    = new TradeSignParser(signType);

		SignAspect moneyAspect = new MoneyAspect(userManager, transactionType);

		List<SignAspect> aspects = List.of(moneyAspect, itemAspect());

		this.handler = new AspectBasedSignHandler(aspects);

		var definition = SignTypeDefinition.builder()
		                                   .signType(signType)
		                                   .signValidator(validator)
		                                   .signParser(parser)
		                                   .handler(handler)
		                                   .bulkHandler(this)
		                                   .build();

		definition.addAllAspects(aspects);

		return definition;
	}

	/** The item half of the trade. */
	ItemTransferAspect itemAspect() {
		return new ItemTransferAspect(this::tradedCar, transferType, (player, held, traded) -> sameCar(held, traded));
	}

	/** A new item of the car the sign names; null when there is no such car. */
	final ItemStack tradedCar(ParsedSign sign) {
		Car car = carManager.getCar(sign.getContent());
		return car != null ? car.buildItem() : null;
	}

	static boolean sameCar(ItemStack a, ItemStack b) {
		String id = Car.getCarId(a);
		return id != null && id.equals(Car.getCarId(b));
	}

	// ── BulkSignHandler ───────────────────────────────────────────────────────

	@Override
	public BulkActionPreview previewBulk(ParsedSign sign) {
		return new BulkActionPreview(sign.getAmount(), sign.getPrice(), sign.getContent());
	}

	@Override
	public List<AspectResult> executeBulkAction(Player player, ParsedSign sign) {
		if (handler == null) {
			return List.of(AspectResult.failure("Sign not fully initialized - please contact an admin."));
		}

		// a confirmed sneak click comes here unchecked, and the money moves before the car does
		if (!handler.canHandle(player, sign)) {
			return List.of(AspectResult.failure(handler.failureReason(player, sign)));
		}

		return handler.handle(player, sign);
	}

	// ── SignFormat ────────────────────────────────────────────────────────────

	@Override
	public SignFormat createFormat() {
		String generated = signType.generated();
		var    builder   = SignFormat.builder().formatName(generated.toLowerCase()).signTypePrefix(signType.typed());

		var line1 = SignLineFormat.builder()
		                          .lineNumber(0)
		                          .required(true)
		                          .contentType(SignLineFormat.LineContentType.TITLE)
		                          .formatter(s -> "&8[&3" + generated + "&8]")
		                          .build();

		var line2 = SignLineFormat.builder()
		                          .lineNumber(1)
		                          .required(true)
		                          .defaultColor(Color.GRAY)
		                          .contentType(SignLineFormat.LineContentType.CUSTOM_TEXT)
		                          .formatter(s -> "&7" + s)
		                          .build();

		var line3 = SignLineFormat.builder()
		                          .lineNumber(2)
		                          .required(true)
		                          .defaultColor(Color.LIME)
		                          .contentType(SignLineFormat.LineContentType.PRICE)
		                          .formatter(s -> "&a" + s)
		                          .build();

		var line4 = SignLineFormat.builder()
		                          .lineNumber(3)
		                          .required(true)
		                          .defaultColor(Color.CYAN)
		                          .contentType(SignLineFormat.LineContentType.QUANTITY)
		                          .formatter(s -> "&b" + s)
		                          .build();

		return builder.lineFormats(List.of(line1, line2, line3, line4)).build();
	}

}
