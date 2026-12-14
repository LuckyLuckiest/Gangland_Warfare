package org.luckyraven.gangland.copsncrooks.detainment.paperwork;

import com.cryptomorin.xseries.XMaterial;
import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailResult;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeResult;
import org.luckyraven.gangland.copsncrooks.detainment.bribe.BribeService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.commissary.CommissaryView;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.inventory.chest.ChestMenuBuilder;
import org.luckyraven.keystone.inventory.component.FillComponent;
import org.luckyraven.keystone.inventory.component.ItemComponent;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.util.ChatUtil;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Three-row menu opened when a jailed player right-clicks their Jail Paperwork item. Bail / Bribe / Sentence release
 * paths all funnel through the appropriate service, which in turn routes successful exits through the release
 * pipeline.
 */
@RequiredArgsConstructor
public final class PaperworkView {

	private static final int ROWS          = 3;
	private static final int SLOT_BAIL     = 11;
	private static final int SLOT_BRIBE    = 13;
	private static final int SLOT_SENTENCE = 15;
	private static final int SLOT_INFO     = 22;
	/** 0.22.0 jail: the Commissary button. */
	static final int SLOT_COMMISSARY = 24;

	private final JavaPlugin                plugin;
	private final InventoryService          inventoryService;
	private final DetainmentRegistry        detainmentRegistry;
	private final DetainmentCostsContract   costs;
	private final DetainmentEconomyContract economy;
	private final BailService               bailService;
	private final BribeService              bribeService;
	private final SentenceService           sentenceService;
	private final MoneyIconProvider         moneyIconProvider;
	private final DetainmentMessageContract messages;
	private final WantedMessages            wantedMessages;

	/** 0.20.0: the seized-bag lore line for a player id (installed by BagModuleConfig); null = none. */
	private Function<UUID, String> bagLine;

	/** 0.22.0 jail: the commissary the menu links to (installed by JailModuleConfig); null = no button. */
	private CommissaryView commissary;

	/** @since 0.22.0 */
	public void setCommissary(CommissaryView commissary) {
		this.commissary = commissary;
	}

	/** The menu shows a Commissary button: a commissary is installed and switched on. @since 0.22.0 */
	public boolean hasCommissaryButton() {
		return commissary != null && commissary.enabled();
	}

	/** 0.23.2 way out: the Serve Sentence lines and the quarry lookup; null until the bean wiring sets them. */
	private JailMessages jailMessages;

	private Predicate<UUID> hasQuarry = id -> false;

	/** @since 0.23.2 */
	public void setJailMessages(JailMessages jailMessages) {
		this.jailMessages = jailMessages;
	}

	/** @since 0.23.2 */
	public void setHasQuarry(Predicate<UUID> hasQuarry) {
		this.hasQuarry = hasQuarry;
	}

	/** @since 0.23.2 */
	public List<String> sentenceLore(UUID playerId, long remainingSec) {
		if (jailMessages == null) {
			return messages.paperworkSentenceLore(remainingSec);
		}
		List<String> lines = new ArrayList<>();
		lines.add(jailMessages.format(JailMessages.Key.SERVE_RUNNING,
				Map.of("time", WantedMessages.duration((int) remainingSec))));
		lines.add(jailMessages.format(JailMessages.Key.SERVE_OFFLINE, Map.of()));
		if (hasQuarry.test(playerId)) {
			lines.add(jailMessages.format(JailMessages.Key.SERVE_QUARRY, Map.of()));
		}
		return lines;
	}

	/** Closes the menu and tells the player the time left in chat. @since 0.23.2 */
	void confirmServe(Player player) {
		player.closeInventory();
		if (jailMessages != null) {
			player.sendMessage(jailMessages.format(JailMessages.Key.SERVE_CONFIRM,
					Map.of("time", WantedMessages.duration((int) sentenceService.getRemainingSeconds(player)))));
		}
	}

	/** @since 0.20.0 */
	public void setBagLine(Function<UUID, String> bagLine) {
		this.bagLine = bagLine;
	}

	public static String formatMoney(double amount) {
		return String.format("%,.2f", amount);
	}

	/** The charge-sheet line for the info lore, or null for a row with no fine recorded (pre-0.15 or no sheet). */
	static @Nullable String fineLine(WantedMessages m, DetainedPlayer detained) {
		if (detained.getFinePaid() == null) return null;

		int extra = detained.getFineExtraSeconds() == null ? 0 : detained.getFineExtraSeconds();
		return m.format(WantedMessages.Key.PAPERWORK_FINE,
		                Map.of("money_symbol", Settings.getMoneySymbol(), "paid",
		                       Settings.formatAmount(BigDecimal.valueOf(detained.getFinePaid())), "time",
		                       WantedMessages.duration(extra)));
	}

	public void open(Player player) {
		String title = ChatUtil.color(messages.paperworkGuiTitle());

		double bailCost  = bailService.computeCost(player);
		double bribeCost = bribeService.computeJailBribeCost(player);
		double balance   = economy.getBalance(player);

		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		int wantedAtArrest = detained == null || detained.getWantedAtArrest() == null
		                     ? 0 : detained.getWantedAtArrest();
		long   remainingSec  = sentenceService.getRemainingSeconds(player);
		double chancePercent = costs.getJailBribeSuccessChance() * 100.0;

		ChestMenuBuilder builder = ChestMenu.builder(inventoryService).title(title).rows(ROWS);

		// Bail
		ItemStack   bailIcon   = moneyIconProvider.buildIcon(bailCost);
		ItemBuilder bailButton = new ItemBuilder(bailIcon);
		bailButton.setDisplayName(messages.paperworkBailLabel(formatMoney(bailCost)))
		          .setLore(messages.paperworkBailLore(formatMoney(bailCost), formatMoney(balance)));
		builder.slot(SLOT_BAIL, ItemComponent.of(bailButton).onAnyClick(ctx -> {
			ctx.player().closeInventory();
			BailResult result = bailService.tryPayBail(ctx.player());
			handleBailResult(ctx.player(), result);
		}));

		// Bribe
		ItemStack   bribeIcon   = moneyIconProvider.buildIcon(bribeCost);
		ItemBuilder bribeButton = new ItemBuilder(bribeIcon);
		bribeButton.setDisplayName(messages.paperworkBribeLabel(formatMoney(bribeCost)))
		           .setLore(messages.paperworkBribeLore(formatMoney(bribeCost),
		                                                String.format("%.0f", chancePercent)));
		builder.slot(SLOT_BRIBE, ItemComponent.of(bribeButton).onAnyClick(ctx -> {
			ctx.player().closeInventory();
			BribeResult result = bribeService.tryJailBribe(ctx.player());
			handleBribeResult(ctx.player(), result);
		}));

		// Sentence
		ItemStack sentenceIcon = XMaterial.CLOCK.parseItem();
		ItemBuilder sentenceButton = new ItemBuilder(
				sentenceIcon != null ? sentenceIcon : new ItemStack(Material.CLOCK));
		sentenceButton.setDisplayName(messages.paperworkSentenceLabel())
		              .setLore(sentenceLore(player.getUniqueId(), remainingSec));
		builder.slot(SLOT_SENTENCE, ItemComponent.of(sentenceButton).onAnyClick(ctx -> confirmServe(ctx.player())));

		// Info
		ItemStack   infoIcon = XMaterial.PAPER.parseItem();
		ItemBuilder info     = new ItemBuilder(infoIcon != null ? infoIcon : new ItemStack(Material.PAPER));
		info.setDisplayName(messages.paperworkInfoLabel())
		    .setLore(infoLore(player.getUniqueId(), detained, wantedAtArrest, remainingSec, balance));
		builder.slot(SLOT_INFO, ItemComponent.of(info));

		// Commissary (0.22.0 jail): close first (DetainmentListener.onInventoryClose revokes access); open() authorises again
		if (hasCommissaryButton()) {
			ItemStack   chestIcon        = XMaterial.CHEST.parseItem();
			ItemBuilder commissaryButton = new ItemBuilder(chestIcon != null ? chestIcon : new ItemStack(Material.CHEST));
			commissaryButton.setDisplayName(commissary.buttonName()).setLore(commissary.buttonLore());
			builder.slot(SLOT_COMMISSARY, ItemComponent.of(commissaryButton).onAnyClick(ctx -> {
				ctx.player().closeInventory();
				commissary.open(ctx.player());
			}));
		}

		builder.fill(FillComponent.of(Material.BLACK_STAINED_GLASS_PANE).name(" "));

		DetainmentGuiAccess.authorize(player.getUniqueId());
		builder.build().open(player);
	}

	/** 0.20.0: the info lore of {@code detained} plus the seized-bag line of {@code playerId}. */
	List<String> infoLore(UUID playerId, @Nullable DetainedPlayer detained, int wantedAtArrest, long remainingSec,
	                      double balance) {
		List<String> lore = new ArrayList<>(messages.paperworkInfoLore(wantedAtArrest, remainingSec,
		                                                               formatMoney(balance)));
		String fine = detained == null ? null : fineLine(wantedMessages, detained);
		if (fine != null) lore.add(fine);
		String bag = bagLine == null ? null : bagLine.apply(playerId);
		if (bag != null) lore.add(bag);
		return lore;
	}

	private void handleBailResult(Player player, BailResult result) {
		switch (result) {
			case SUCCESS:
				player.sendMessage(ChatUtil.color(messages.bailSuccess()));
				return;
			case INSUFFICIENT_FUNDS:
			case ECONOMY_ERROR:
				player.sendMessage(ChatUtil.color(messages.bailInsufficient()));
				return;
			default:
				// NOT_JAILED — GUI should not have been open; silently ignored
		}
	}

	private void handleBribeResult(Player player, BribeResult result) {
		switch (result) {
			case SUCCESS:
				player.sendMessage(ChatUtil.color(messages.jailBribeSuccess()));
				return;
			case FAIL:
				player.sendMessage(ChatUtil.color(
						messages.jailBribeFail(costs.getJailBribeFailPenaltySeconds())));
				return;
			case INSUFFICIENT_FUNDS:
			case ECONOMY_ERROR:
				player.sendMessage(ChatUtil.color(messages.jailBribeInsufficient()));
				return;
			default:
				// NOT_JAILED / WRONG_COP — silently ignored
		}
	}
}
