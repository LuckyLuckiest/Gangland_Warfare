package org.luckyraven.gangland.sign.extension;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.sign.type.Sign;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The {@link SignTypeContribution}, {@link SignViewProvider} and {@link SignSaleCheck} beans a sign catalogue can draw
 * on, looked up once from the root container. Modelled on {@code command.extension.CommandContributions} — the core cannot name a
 * module type, so this is a plain snapshot of whatever beans of these interfaces exist when it is resolved.
 */
public final class SignContributions {

	private final List<SignTypeContribution> typeContributions;
	private final List<SignViewProvider>     viewProviders;
	private final List<SignSaleCheck>        saleChecks;

	public SignContributions(List<SignTypeContribution> typeContributions, List<SignViewProvider> viewProviders,
	                         List<SignSaleCheck> saleChecks) {
		this.typeContributions = List.copyOf(typeContributions);
		this.viewProviders     = List.copyOf(viewProviders);
		this.saleChecks        = List.copyOf(saleChecks);
	}

	/** Every contribution registered in {@code container}; empty when no module contributed anything. */
	public static SignContributions from(DependencyContainer container) {
		List<SignTypeContribution> types = container.getAllInstances(SignTypeContribution.class);
		List<SignViewProvider>     views = container.getAllInstances(SignViewProvider.class);
		List<SignSaleCheck>        sales = container.getAllInstances(SignSaleCheck.class);
		return new SignContributions(types == null ? List.of() : types, views == null ? List.of() : views,
		                             sales == null ? List.of() : sales);
	}

	public static SignContributions none() {
		return new SignContributions(List.of(), List.of(), List.of());
	}

	/** Build the sign types every contribution provides, in registration order. */
	public List<Sign> createSigns(String signPrefix) {
		return typeContributions.stream()
		                        .flatMap(contribution -> contribution.signs(signPrefix).stream())
		                        .collect(Collectors.toCollection(ArrayList::new));
	}

	/** Opens {@code content} with the first provider that claims it; {@code false} when none do. */
	public boolean openView(Player player, String content) {
		return viewProviders.stream().anyMatch(provider -> provider.open(player, content));
	}

	/** Why {@code held} may not be sold at a sell sign, from the first check that objects; {@code null} when none do. */
	@Nullable
	public String saleRefusal(ItemStack held) {
		return saleChecks.stream().map(check -> check.refusal(held)).filter(Objects::nonNull).findFirst().orElse(null);
	}
}
