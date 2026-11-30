package org.luckyraven.gangland.sign;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sign-switch lane's api surface (DESIGN-sign 2.2, 7, 8; gangland-api 3.0): the 31 {@code sign-api} types plus
 * {@code sign.type.Sign} are gone from the gangland-api compile surface, the five seam types that stay keep their FQN
 * but speak Keystone's types, and no source file anywhere still names a removed FQN. Every check is by class name or
 * by text, so the test reads the same before and after the import repoint.
 */
@DisplayName("gangland-api 3.0 sign surface - removed types stay removed, kept types speak keystone-sign")
class SignApiSurfaceTest {

	private static final String G = "org.luckyraven.gangland.sign.";
	private static final String K = "org.luckyraven.keystone.sign.";

	/** The 31 sign-api classes plus the 2-method {@code Sign} interface that lived in gangland-api. */
	static final List<String> REMOVED = List.of(G + "SignPermissions", G + "SignService", G + "SignType",
	                                            G + "aspect.AspectResult", G + "aspect.SignAspect",
	                                            G + "bulk.BulkActionManager", G + "bulk.BulkActionPreview",
	                                            G + "bulk.BulkSignHandler", G + "bulk.PendingBulkAction",
	                                            G + "handler.AspectBasedSignHandler", G + "handler.SignHandler",
	                                            G + "listener.PlayerSignInteract", G + "listener.SignCreation",
	                                            G + "listener.SignProtection", G + "model.BaseParsedSign",
	                                            G + "model.ParsedSign", G + "model.SignFormat",
	                                            G + "model.SignLineFormat", G + "model.WeaponParsedSign",
	                                            G + "parser.AbstractSignParser", G + "parser.SignParser",
	                                            G + "registry.SignFormatRegistry", G + "registry.SignTypeDefinition",
	                                            G + "registry.SignTypeRegistry", G + "service.SignFormatterService",
	                                            G + "service.SignInformation", G + "service.SignInteraction",
	                                            G + "service.SignInteractionService",
	                                            G + "validation.AbstractSignValidator",
	                                            G + "validation.SignValidationException",
	                                            G + "validation.SignValidator", G + "type.Sign");

	/** Same FQN after the switch (DESIGN-sign 1.3). */
	private static final List<String> KEPT = List.of(G + "aspect.MoneyAspect", G + "aspect.ItemTransferAspect",
	                                                  G + "parser.TradeSignParser", G + "type.trade.BaseTradeSign",
	                                                  G + "extension.SignTypeContribution",
	                                                  G + "extension.SignViewProvider");

	private static boolean loadable(String name) {
		try {
			Class.forName(name, false, SignApiSurfaceTest.class.getClassLoader());
			return true;
		} catch (ClassNotFoundException | LinkageError exception) {
			return false;
		}
	}

	private static List<String> interfaceNames(String name) throws ClassNotFoundException {
		return Arrays.stream(Class.forName(name).getInterfaces()).map(Class::getName).toList();
	}

	@Test
	@DisplayName("removedTypesAreGoneFromTheApiSurface")
	void removedTypesAreGoneFromTheApiSurface() {
		List<String> stillThere = REMOVED.stream().filter(SignApiSurfaceTest::loadable).toList();

		assertEquals(List.of(), stillThere, "sign-api / gangland-api types that must be gone at 3.0");
	}

	@Test
	@DisplayName("keptSeamTypesStillLoadAtTheSameFqn")
	void keptSeamTypesStillLoadAtTheSameFqn() {
		List<String> missing = KEPT.stream().filter(name -> !loadable(name)).toList();

		assertEquals(List.of(), missing, "the 3.0 api keeps these FQNs");
	}

	@Test
	@DisplayName("moneyAndItemAspectsImplementKeystoneSignAspect")
	void moneyAndItemAspectsImplementKeystoneSignAspect() throws ClassNotFoundException {
		assertTrue(interfaceNames(G + "aspect.MoneyAspect").contains(K + "aspect.SignAspect"));
		assertTrue(interfaceNames(G + "aspect.ItemTransferAspect").contains(K + "aspect.SignAspect"));
	}

	@Test
	@DisplayName("tradeSignParserExtendsKeystoneAbstractSignParser")
	void tradeSignParserExtendsKeystoneAbstractSignParser() throws ClassNotFoundException {
		assertEquals(K + "parser.AbstractSignParser", Class.forName(G + "parser.TradeSignParser").getSuperclass()
		                                                    .getName());
	}

	@Test
	@DisplayName("baseTradeSignImplementsKeystoneSign")
	void baseTradeSignImplementsKeystoneSign() throws ClassNotFoundException {
		assertTrue(interfaceNames(G + "type.trade.BaseTradeSign").contains(K + "type.Sign"));
	}

	@Test
	@DisplayName("signTypeContributionReturnsKeystoneSigns")
	void signTypeContributionReturnsKeystoneSigns() throws ClassNotFoundException, NoSuchMethodException {
		Method signs = Class.forName(G + "extension.SignTypeContribution").getMethod("signs", String.class);

		assertEquals("java.util.List<" + K + "type.Sign>", signs.getGenericReturnType().getTypeName());
	}

	@Test
	@DisplayName("signViewProviderIsUntouched")
	void signViewProviderIsUntouched() throws ClassNotFoundException, NoSuchMethodException {
		Method open = Class.forName(G + "extension.SignViewProvider").getMethod("open", org.bukkit.entity.Player.class,
		                                                                        String.class);

		assertEquals(boolean.class, open.getReturnType());
	}

	@Test
	@DisplayName("noSourceFileAnywhereStillNamesARemovedFqn")
	void noSourceFileAnywhereStillNamesARemovedFqn() throws IOException {
		Path root = Path.of(System.getProperty("user.dir")).resolve("..").normalize();
		assertTrue(Files.exists(root.resolve("gangland-api/pom.xml")), "run from the gangland-api module, not " + root);
		Set<String> skipDirs = Set.of("target", "graphify-out", "brainstorming", "floorplan", ".git", "docs",
		                              "documentation", "node_modules", ".claude");
		Pattern removed = Pattern.compile(
				"org\\.luckyraven\\.gangland\\.sign\\.(" + REMOVED.stream().map(n -> n.substring(G.length()))
				                                                   .map(Pattern::quote).reduce((a, b) -> a + "|" + b)
				                                                   .orElseThrow() + ")(?![A-Za-z0-9_])");
		List<String> offenders = new ArrayList<>();

		Files.walkFileTree(root, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
				Path name = dir.getFileName();
				return name != null && !dir.equals(root) && skipDirs.contains(name.toString())
				       ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
				String name = file.getFileName().toString();
				if (name.endsWith(".java") && !name.equals("SignApiSurfaceTest.java")
				    && removed.matcher(Files.readString(file, StandardCharsets.UTF_8)).find()) {
					offenders.add(root.relativize(file).toString().replace('\\', '/'));
				}
				return FileVisitResult.CONTINUE;
			}
		});

		assertEquals(List.of(), offenders, "files still naming a removed org.luckyraven.gangland.sign.* type");
	}
}
