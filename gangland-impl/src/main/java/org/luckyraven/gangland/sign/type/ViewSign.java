package org.luckyraven.gangland.sign.type;

import lombok.RequiredArgsConstructor;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.keystone.color.Color;
import org.luckyraven.keystone.inventory.InventoryService;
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
import org.luckyraven.gangland.sign.aspect.ViewInventoryAspect;
import org.luckyraven.gangland.sign.extension.SignContributions;
import org.luckyraven.gangland.sign.parser.ViewSignParser;
import org.luckyraven.gangland.sign.validation.ViewSignValidator;

import java.util.List;
import java.util.Locale;

@RequiredArgsConstructor
public class ViewSign implements Sign {

	private final Gangland          gangland;
	private final SignContributions contributions;
	private final SignType          signType;
	private final InventoryService  inventoryService;

	@Override
	public SignTypeDefinition createDefinition() {
		// Create validator & parser
		SignValidator validator = new ViewSignValidator(signType);
		SignParser    parser    = new ViewSignParser(signType);

		// aspect
		SignAspect viewAspect = new ViewInventoryAspect(gangland, contributions, inventoryService);

		// handler
		List<SignAspect> aspects = List.of(viewAspect);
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
		                          .formatter(s -> "&8[&3" + generated + "&8]")
		                          .build();

		var line2 = SignLineFormat.builder()
		                          .lineNumber(1)
		                          .required(true)
		                          .defaultColor(Color.GRAY)
		                          .contentType(SignLineFormat.LineContentType.CUSTOM_TEXT)
		                          .formatter(s -> "&7" + s)
		                          .build();

		return builder.lineFormats(List.of(line1, line2))
		              .lineFormat(SignLineFormat.empty(2))
		              .lineFormat(SignLineFormat.empty(3))
		              .build();
	}

}
