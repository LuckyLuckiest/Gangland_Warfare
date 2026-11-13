# Migrating a server to Gangland 0.22.0: replace Keystone 1.17.0, the core jar and every module jar together

[← Back to Documentation Index](./README.md)

Gangland 0.22.0 moves the sign system into Keystone. The `sign-api` jar is gone from Gangland: the sign types, parsers,
registry, aspects and permission checks now come from `keystone-sign`, which ships inside `Keystone.jar`. The core
jar and every module jar are built against the new `gangland-api` 3.0 line, so the three jars must be replaced together.
A module still built for api 2.x is refused at load with `module.host.incompatible`.

Placed signs need nothing. Every sign already on the map keeps its text and works the same. Creating and breaking signs
needs the same permissions and shows the same messages.

## 1. Signs (0.22.0)

- **Replace the jars together:** `Keystone.jar` 1.17.0, the Gangland core jar and every jar in `modules/`. Do not mix
  an old module with the new core or the new Keystone.
- **Permissions:** `gangland.sign.create` and `gangland.sign.break` are unchanged. Gangland registers them at runtime
  through Keystone's `PermissionManager`, so no `plugin.yml` edit is needed.
- **KS-SG-03 (create gate):** a hand-typed `[BUY]`, `BUY` or `[glw-buy]` header on a sign used to skip the
  `gangland.sign.create` check on 0.21.8. From 0.22.0 every registered header is gated: a player without
  `gangland.sign.create` can no longer place a working trade sign by hand. Grant the node to anyone who should keep
  placing them.
- **Debug.Modules:** the `sign-api` name disappears from the module list. The sign code now reports under `keystone-sign`.
- **No YAML or message key changes.** Nothing in `settings.yml`, `Messages` or the module YAML files moves.

### Module authors (gadget and any third-party module that uses signs)

- Add `keystone-sign` with `provided` scope to the module pom. `gangland-api` does not re-export Keystone modules.
- Set `Host_Api: 3.0` in `module.yml`. A module with a different major is refused; a minor at or below the host's is accepted.
- Repoint imports with this table:

| 2.7 import | 3.0 import |
|---|---|
| `org.luckyraven.gangland.sign.SignType` | `org.luckyraven.keystone.sign.SignType` |
| `org.luckyraven.gangland.sign.{aspect.SignAspect,aspect.AspectResult}` | `org.luckyraven.keystone.sign.aspect.*` |
| `org.luckyraven.gangland.sign.bulk.*` | `org.luckyraven.keystone.sign.bulk.*` |
| `org.luckyraven.gangland.sign.handler.*` | `org.luckyraven.keystone.sign.handler.*` |
| `org.luckyraven.gangland.sign.model.{ParsedSign,BaseParsedSign,SignFormat,SignLineFormat}` | `org.luckyraven.keystone.sign.model.*` |
| `org.luckyraven.gangland.sign.model.WeaponParsedSign` | `org.luckyraven.keystone.sign.model.SimpleParsedSign` (`getContent()` replaces `getWeaponName()`) |
| `org.luckyraven.gangland.sign.{parser.SignParser,parser.AbstractSignParser}` | `org.luckyraven.keystone.sign.parser.*` |
| `org.luckyraven.gangland.sign.registry.*` | `org.luckyraven.keystone.sign.registry.*` (`new SignTypeRegistry(owner)`) |
| `org.luckyraven.gangland.sign.service.*` | `org.luckyraven.keystone.sign.service.*` (permission nodes are constructor arguments) |
| `org.luckyraven.gangland.sign.validation.*` | `org.luckyraven.keystone.sign.validation.*` |
| `org.luckyraven.gangland.sign.type.Sign` | `org.luckyraven.keystone.sign.type.Sign` |
| `org.luckyraven.gangland.sign.SignPermissions` | removed; the nodes are constructor arguments |
| `gangland.sign.{aspect.MoneyAspect,aspect.ItemTransferAspect,parser.TradeSignParser,type.trade.BaseTradeSign,extension.*}` | unchanged |

- The `sign-api` Maven module and its root `<module>` line are removed from the build. Dependency management now pins
  `keystone-sign` (`provided`) instead of `sign-api`.
