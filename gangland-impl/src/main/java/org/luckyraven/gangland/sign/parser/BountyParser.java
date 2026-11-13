package org.luckyraven.gangland.sign.parser;

import org.bukkit.Location;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.gangland.sign.model.BountyParsedSign;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.keystone.sign.parser.AbstractSignParser;
import org.luckyraven.keystone.sign.validation.SignValidationException;

public class BountyParser extends AbstractSignParser {

	public BountyParser(SignType signType) {
		super(signType);
	}

	@Override
	public ParsedSign parse(String[] lines, Location location) throws SignValidationException {
		String content = parseContent(lines[1]);

		return new BountyParsedSign(signType, content, 0D, 0, location, lines);
	}

}
