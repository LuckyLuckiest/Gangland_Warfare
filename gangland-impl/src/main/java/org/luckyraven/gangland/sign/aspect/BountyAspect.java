package org.luckyraven.gangland.sign.aspect;

import com.cryptomorin.xseries.XMaterial;
import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.menu.InventoryBuilder;
import org.luckyraven.gangland.menu.SimplePagedMenu;
import org.luckyraven.gangland.menu.part.ButtonTags;
import org.luckyraven.gangland.data.wanted.BountyPayoff;
import org.luckyraven.keystone.sign.aspect.AspectResult;
import org.luckyraven.keystone.sign.aspect.SignAspect;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.gangland.sign.type.BountySign;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@CustomLog
@RequiredArgsConstructor
public class BountyAspect implements SignAspect {

	private final JavaPlugin                 plugin;
	private final UserManager<OfflinePlayer> offlinePlayerUserManager;
	private final UserManager<Player>        onlinePlayerUserManager;
	private final InventoryService           inventoryService;

	@Override
	public AspectResult execute(Player player, ParsedSign sign) {
		User<Player> user = onlinePlayerUserManager.getUser(player);

		if (user == null) return AspectResult.failure(Messages.PLAYER_NOT_FOUND.toString());

		BountySign.BountyType type = parseType(sign);

		if (type == null) return AspectResult.failure(Messages.SIGN_INVALID.toString(Messages.Type.NO_CHANGE));

		return switch (type) {
			case VIEW -> {
				openBoard(player, board(type));
				yield AspectResult.success(openedText(type));
			}
			case PAY, CLEAR -> {
				BountyPayoff.Result result = BountyPayoff.pay(user);

				yield result.paid() ? AspectResult.success(result.rawText()) : AspectResult.failure(result.rawText());
			}
			case POSTER -> {
				Board board = board(type);

				log.info("POSTER open " + player.getName() + " shown=" + board.faces().size() + " minimum="
				         + Settings.getBountyPosterMinimum());
				openBoard(player, board);
				yield AspectResult.success(openedText(type));
			}
		};
	}

	/** Chat line after a board opens (T-839), read from the language file. */
	static String openedText(BountySign.BountyType type) {
		return type == BountySign.BountyType.POSTER
		       ? Messages.SIGN_POSTER_OPENED.toString()
		       : Messages.SIGN_BOUNTY_VIEW_OPENED.toString();
	}

	@Override
	public boolean canExecute(Player player, ParsedSign sign) {
		return onlinePlayerUserManager.getUser(player) != null && parseType(sign) != null;
	}

	@Override
	public String failureReason(Player player, ParsedSign sign) {
		return parseType(sign) == null ? Messages.SIGN_INVALID.toString(Messages.Type.NO_CHANGE) : null;
	}

	/** The sign's operation, or {@code null} when its content is not one (a hand-edited or stale sign). */
	private static BountySign.BountyType parseType(ParsedSign sign) {
		String content = sign.getContent();
		if (content == null) return null;

		try {
			return BountySign.BountyType.valueOf(content.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException exception) {
			return null;
		}
	}

	@Override
	public String getName() {
		return "BountyAspect";
	}

	/** One face on a bounty board: {@code payable} is the price a killer would collect. */
	record Face(UUID id, BigDecimal heat, BigDecimal payable, boolean online) { }

	/** VIEW board: every user with a bounty, online first, then offline, in manager order. */
	static List<Face> viewFaces(Collection<User<Player>> online, Collection<User<OfflinePlayer>> offline) {
		List<Face> faces = new ArrayList<>();

		collect(online, true, BigDecimal.ZERO, false, faces);
		collect(offline, false, BigDecimal.ZERO, false, faces);

		return faces;
	}

	/** POSTER board: heat >= Settings.getBountyPosterMinimum(), richest first. */
	static List<Face> posterFaces(Collection<User<Player>> online, Collection<User<OfflinePlayer>> offline) {
		List<Face> faces   = new ArrayList<>();
		BigDecimal minimum = Settings.getBountyPosterMinimum();

		collect(online, true, minimum, true, faces);
		collect(offline, false, minimum, true, faces);
		faces.sort(Comparator.comparing(Face::heat).reversed());

		return faces;
	}

	private static void collect(Collection<? extends User<? extends OfflinePlayer>> users, boolean online,
	                            BigDecimal minimum, boolean poster, List<Face> faces) {
		boolean payAll = !poster || Settings.isBountyPayNotoriety();

		for (User<? extends OfflinePlayer> user : users) {
			if (!user.getBounty().hasBounty()) continue;

			BigDecimal heat = user.getBounty().getAmount();

			if (heat.compareTo(minimum) < 0) continue;

			// the poster shows what a killer collects; VIEW keeps showing the whole amount
			BigDecimal payable = payAll ? heat : user.getBounty().getPostedAmount();

			faces.add(new Face(user.getUser().getUniqueId(), heat, payable, online));
		}
	}

	/** What a sign opens: the (already localised) title and the faces in display order. */
	record Board(String title, List<Face> faces) { }

	/** The board for a VIEW or POSTER sign, built from the two managers' current users. */
	Board board(BountySign.BountyType type) {
		List<User<Player>>        online  = new ArrayList<>(onlinePlayerUserManager.getUsers().values());
		List<User<OfflinePlayer>> offline = new ArrayList<>(offlinePlayerUserManager.getUsers().values());

		return switch (type) {
			case VIEW -> new Board(viewTitle(), viewFaces(online, offline));
			case POSTER -> new Board(posterTitle(), posterFaces(online, offline));
			default -> throw new IllegalArgumentException("No board for " + type);
		};
	}

	static List<String> faceLore(Face face) {
		return List.of(String.format("&7&lBounty: &a%s&e%s", Settings.getMoneySymbol(),
		                             Settings.formatAmount(face.payable())),
		               "&7&lStatus: " + (face.online() ? "&aONLINE" : "&cOFFLINE"));
	}

	static String viewTitle() {
		return Messages.SIGN_BOUNTY_VIEW_TITLE.toString();
	}

	static String posterTitle() {
		return Messages.SIGN_POSTER_TITLE.toString();
	}

	private void openBoard(Player player, Board board) {
		Material        type  = Objects.requireNonNull(XMaterial.PLAYER_HEAD.get());
		List<ItemStack> heads = new ArrayList<>();

		for (Face face : board.faces()) {
			ItemBuilder headBuilder = new ItemBuilder(new ItemStack(type));

			try {
				headBuilder.customHead(face.id());
			} catch (RuntimeException e) {
				log.warn("Could not look up the head profile for bounty poster face " + face.id()
				         + "; showing a plain head instead: " + e.getMessage());
			}
			headBuilder.setDisplayName("&8&l[&c&lWANTED&8&l] &c" + Bukkit.getOfflinePlayer(face.id()).getName());
			headBuilder.setLore(faceLore(face));

			heads.add(headBuilder.build());
		}

		SimplePagedMenu.open(inventoryService, player, heads, board.title(), InventoryBuilder.DEFAULT_FILL_ITEM,
		                     InventoryBuilder.DEFAULT_FILL_NAME, ButtonTags.DEFAULT);
	}

}
