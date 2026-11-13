package org.luckyraven.gangland.sign.type;

import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.luckyraven.keystone.color.Color;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.keystone.sign.aspect.SignAspect;
import org.luckyraven.keystone.sign.handler.AspectBasedSignHandler;
import org.luckyraven.keystone.sign.handler.SignHandler;
import org.luckyraven.keystone.sign.model.SignFormat;
import org.luckyraven.keystone.sign.model.SignLineFormat;
import org.luckyraven.keystone.sign.parser.SignParser;
import org.luckyraven.keystone.sign.registry.SignTypeDefinition;
import org.luckyraven.keystone.sign.type.Sign;
import org.luckyraven.keystone.sign.validation.SignValidator;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.gangland.data.wanted.ContactDesk;
import org.luckyraven.gangland.sign.aspect.MoneyAspect;
import org.luckyraven.gangland.sign.aspect.WantedAspect;
import org.luckyraven.gangland.sign.parser.WantedParser;
import org.luckyraven.gangland.sign.validation.WantedSignValidator;

import java.util.List;
import java.util.Locale;

@RequiredArgsConstructor
public class WantedSign implements Sign {

	private final UserManager<Player> userManager;
	private final SignType            signType;
	private final WantedStars         wantedStars;
	private final ContactDesk         contactDesk;

	@Override
	public SignTypeDefinition createDefinition() {
		// validator & parser
		SignValidator validator = new WantedSignValidator(signType);
		SignParser    parser    = new WantedParser(signType);

		// aspect
		SignAspect wantedAspect = new WantedAspect(userManager, wantedStars, contactDesk);
		SignAspect moneyAspect  = new MoneyAspect(userManager, MoneyAspect.TransactionType.WITHDRAW);

		// handler
		List<SignAspect> aspects = List.of(moneyAspect, wantedAspect);
		SignHandler      handler = new AspectBasedSignHandler(aspects);

		var definition = SignTypeDefinition.builder()
		                                   .signType(signType)
		                                   .signValidator(validator)
		                                   .signParser(parser)
		                                   .handler(handler)
		                                   .build();

		definition.addAllAspects(aspects);

		return definition;
	}

	@Override
	public SignFormat createFormat() {
		String generated = signType.generated();
		var    builder   = SignFormat.builder().formatName(generated.toLowerCase(Locale.ROOT)).signTypePrefix(signType.typed());

		var line1 = SignLineFormat.builder()
		                          .lineNumber(0)
		                          .required(true)
		                          .contentType(SignLineFormat.LineContentType.TITLE)
		                          .formatter(s -> "&8[&c" + generated + "&8]")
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
		                          .required(false)
		                          .defaultColor(Color.YELLOW)
		                          .contentType(SignLineFormat.LineContentType.CUSTOM_TEXT)
		                          .formatter(s -> "&b" + s)
		                          .build();

		var line4 = SignLineFormat.builder()
		                          .lineNumber(3)
		                          .required(false)
		                          .defaultColor(Color.LIME)
		                          .contentType(SignLineFormat.LineContentType.PRICE)
		                          .formatter(s -> "&a" + s)
		                          .build();

		var starsLine = SignLineFormat.builder()
		                              .required(true)
		                              .defaultColor(Color.ORANGE)
		                              .contentType(SignLineFormat.LineContentType.CUSTOM_TEXT)
		                              .formatter(s -> "&e" + s)
		                              .build();

		// add line
		String increase = WantedType.INCREASE.name().toLowerCase(Locale.ROOT);
		var conditionalAdd = SignFormat.ConditionalLineFormat.builder()
		                                                     .triggerLineNumber(2)
		                                                     .triggerValue(increase)
		                                                     .targetLineNumber(3)
		                                                     .makesNextLineRequired(true)
		                                                     .format(starsLine)
		                                                     .build();

		// remove line
		String remove = WantedType.REMOVE.name().toLowerCase(Locale.ROOT);
		var conditionalRemove = SignFormat.ConditionalLineFormat.builder()
		                                                        .triggerLineNumber(2)
		                                                        .triggerValue(remove)
		                                                        .targetLineNumber(3)
		                                                        .makesNextLineRequired(true)
		                                                        .format(starsLine)
		                                                        .build();

		return builder.lineFormats(List.of(line1, line2, line3, line4))
		              .conditionalLine("2:" + increase, conditionalAdd)
		              .conditionalLine("2:" + remove, conditionalRemove)
		              .build();
	}

	public enum WantedType {
		INCREASE,
		REMOVE,
		CLEAR;
	}

}
