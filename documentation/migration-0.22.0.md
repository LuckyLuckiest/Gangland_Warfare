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
- **Warning (KS-SG-08, owner decision open):** while Gangland is installed, another plugin's sign whose first line is `BUY`, `SELL`, `VIEW`, `WANTED` or `BOUNTY` (for example EssentialsX `[Buy]` or `[Sell]`) is taken as a Gangland sign. Without `gangland.sign.create` it is refused by the sign create gate; with it, it is validated as a Gangland sign. Such signs cannot be made while Gangland is installed.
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

## 2. Records, jail, the road and the rest (0.22.0)

Some existing files are replaced at first start. A file whose `Config_Version` differs from the installed plugin version is
moved aside and rewritten from the new copy: `settings.yml`, the message files (`message/message_en.yml`, `message_es.yml`)
and the inventory menus, the phone menus included (`inventory/phone*.yml` and the other menus in `inventory/`). The old copy
is kept beside it as `settings-old.yml` (or `settings-old (1).yml` when that name is taken). Copy your edits back from that
`*-old.yml` file, then check the by-hand edits below against the new file. Other existing files are not rewritten: new YAML
files are copied out of the module jars at first start, and existing files keep your values. Edit the rest by hand, as listed here.

- **New files (copied at first start):** `copsncrooks/record.yml`, `record_messages.yml` + `_es`, `jail.yml`,
  `jail_messages.yml` + `_es`, `transport.yml`, `transport_messages.yml` + `_es`, `gang_heat.yml`,
  `gang_heat_messages.yml` + `_es`, `breakers.yml`, `hunters.yml`, `hunter_messages.yml` + `_es`, `roadblocks.yml`.
  All live in `plugins/Gangland_Warfare/copsncrooks/`.
- **`roadblocks.yml` route search:** the barrier and the Spike block gain `Max_Distance_Ahead` 160 and `Search_Step` 8.
  `Distance_Ahead` is now the nearest distance tried, not the only one.
- **Existing files to add to by hand:**
  - `copsncrooks/detainment.yml`: optional. A missing `Detainment.Bail.Friend` block reads the built-in defaults (on,
    300 s cooldown, 2 friend bails per 24 hours). Copy the block from the shipped file only to tune it.
  - `copsncrooks/wanted_messages.yml` (and `_es`): add `Pursuit_Report.Breakers` at the end of the `Pursuit_Report`
    block. Skipping it shows the built-in text in the pursuit report, not your language file's.
  - `turf/turf_powerups.yml`: add the two entries `precinct_delay` (`DISPATCH_DELAY`, 1.5, cost 2500, 3600 s) and
    `precinct_blind_eye` (`SEARCH_ZONE_SCALE`, 0.75, cost 2500, 3600 s), with their `Limits.Max_Dispatch_Delay` 3.0 and
    `Limits.Min_Search_Zone_Scale` 0.25, from the shipped copy. The Quartermaster does not sell them until you do.
  - `settings.yml`: add `Bounty.Poster.Minimum: 1000` under `Bounty`. A missing key reads as 1000.
    `Bounty.Takedown_Minimum` (100) is an existing key used by the licence contracts.
  - `npc/civilians.yml` (gangland-civilians): the `bounty_hunter` civilian type is in the shipped file. Existing files
    keep working because the code falls back to the built-in type; copy the block in if you want to tune it.
- **Capture window (new):** `Hunters.License.Capture_Window_Seconds` in `hunters.yml`, default 15; a missing key reads 15.
  A licensed hunter's lethal hit on his contract target opens the window when the core would not leave the target capturable,
  so licence captures need no change to the Respawn settings. See `features/cops-n-crooks.md`.
- **Database:** new tables `cop_temp_block`, `criminal_record` and `hunter_license` are created at first start. The
  nullable column `detainment.captor_id` is added by the schema migration. Nothing needs running by hand.
  Temporary blocks left in a loaded chunk are restored at the next start (see `features/cops-n-crooks.md`).
- **Breakers:** a breaker saved before 0.22.0 keeps the block under the admin's feet as its trigger. Re-save it with the
  setup wand, looking at the trigger block, to use the new targeted trigger.
- **Jail visuals:** Blindness and Slowness now lift when a player is jailed. Set `Jail.Visuals.Blind_In_Jail: true` in
  `jail.yml` to restore the 0.21.8 behaviour.
- **Commands and permissions:** `/glw record` and `/glw record pay` are player verbs
  (`gangland.command.record`, `gangland.command.record.pay`, default true); reading another player's sheet needs
  `gangland.command.record.others` (default op). `/glw bail <player>`, `/glw hunter license` and `/glw hunter
  contracts` are default true. `/glw hunter send <player>` and `/glw jail volume <id> <cells|quarry|yard>` are op.
- **Requirements:** cops-n-crooks needs Bartizan (as before). Bounty hunters, staffed roadblocks and transport escorts
  need Citizens. Without Citizens, hunters stay idle and transport falls back to the timer. Gang heat needs turf regions.
  Keystone below 1.17.0 stops Gangland at start.

## 3. Migrating from 0.21.8: checklist

1. Stop the server. Replace `Keystone.jar` (1.17.0), the core jar and every jar in `modules/` in one go.
2. Start once. Read the log for `module.host.incompatible` or `module.dependency.missing`; both mean a jar was missed.
3. Make the by-hand edits in section 2 above, then restart.
4. Check `/glw help` lists `record`, `bail`, `hunter` and `jail volume` for your staff.
5. Test the new systems on a copy of the world before a live restart: a bounty poster, a jail volume, a bail, a roadblock.
