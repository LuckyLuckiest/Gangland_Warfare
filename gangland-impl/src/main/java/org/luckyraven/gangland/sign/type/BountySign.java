package org.luckyraven.gangland.sign.type;

import lombok.RequiredArgsConstructor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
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
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.sign.aspect.BountyAspect;
import org.luckyraven.gangland.sign.parser.BountyParser;
import org.luckyraven.gangland.sign.validation.BountySignValidator;

import java.util.List;
import java.util.Locale;

@RequiredArgsConstructor
public class BountySign implements Sign {

	private final JavaPlugin                 plugin;
	private final UserManager<OfflinePlayer> offlineUserManager;
	private final UserManager<Player>        userManager;
	private final SignType                   signType;
	private final InventoryService           inventoryService;

	@Override
	public SignTypeDefinition createDefinition() {
		// validator & parser
		SignValidator validator = new BountySignValidator(signType);
		SignParser    parser    = new BountyParser(signType);

		// aspect
		SignAspect bountyAspect = new BountyAspect(plugin, offlineUserManager, userManager, inventoryService);

		// handler
		List<SignAspect> aspects = List.of(bountyAspect);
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

		return builder.lineFormats(List.of(line1, line2)).build();
	}

	/** CLEAR is the pre-0.21.4 name of PAY, kept so placed signs keep working; both pay the bounty off. */
	public enum BountyType {
		VIEW,
		PAY,
		CLEAR,
		POSTER;
	}

}
