# Migration to 0.23.2 "Nothing lost, every arrest counts"
[← Back to Documentation Index](./README.md) · [0.23.2 changelog](./v0.23.2/CHANGELOG.md)

Upgrade from 0.23.1. Read section 2 before you start the server: several behaviours change on purpose, and two of them
are money or permission decisions you may want to undo.

## 1. Dependencies
- **Keystone 1.17.0**, unchanged from 0.23.1.
- **gangland-api 3.1**, unchanged. Every module keeps the `Host_Api` it had in 0.23.1.
- **Bartizan 0.6.0** and **Citizens 2.0.41** or newer, unchanged.
- Replace the core jar and every module jar together. Do not mix 0.23.1 and 0.23.2 jars.
- No database change. No table or column is added or changed; saved jails, stations and detainment rows load as before.

## 2. Behaviour changes to read first
- **An arrest with no free cell is a fine and a release.** Before, the player was released where he stood with his stars kept and no fine. Now the fine comes
  from the wallet only, the stars are cleared, the record is marked served, and the player is released at once. Nothing is
  seized. Any part of the fine the wallet cannot cover is forgiven.
- **Posting a bounty is open to every player** (`/glw bounty set`). Removing one (`/glw bounty remove`) stays with staff.
- **Ops lose the trespass and cuffed-command bypasses** unless you grant them. See section 3.
- **Legendary chests open to players at their tier level.** The tier's permission node defaults to true. See section 3.
- **Creative and spectator players do not count in a capture**, on either side. A dead player is skipped the same way.
- **A contest ends as soon as the attackers' turf cap fills.** Its reason is "over cap".
- **`/glw cuff <player>` starts the arrest transit**, as an officer's cuff does, and `/glw uncuff <player>` releases
  through the release pipeline, so seized items come back.
- **A station without a spawner gets two cop spawners** at the next `/glw jail setexit <id>` (section 6 explains the
  jails removed before this release).
- **The Paperwork is in the player's hand at intake**, selected in his hotbar, with a hint that names the bail and bribe
  prices. A player who is dead at arrest gets the hint one tick after his respawn.
- **A released prisoner whose jail has no exit**, with no global exit, fallback waypoint or other waypoint, now goes to
  the world spawn with a console WARN; before he stayed in the cell.
- Fresh installs get the changed YAML text in section 4. Existing servers keep their current files.

## 3. Permissions
0.23.2 declares the permission nodes it checks in `plugin.yml`. Before, an undeclared node defaulted to op. The table
shows the old effective default, the new default, and how to restore the old behaviour in your permission plugin.

| Node | Old effective default | New default | How to restore the old behaviour |
|------|-----------------------|-------------|----------------------------------|
| `gangland.inventory.phone` | op | true | Negate it for the group that should not open the phone. |
| `gangland.command.bounty.set` | op | true | Negate it for the group that should not post bounties. |
| `gangland.cop.trespass.bypass` | op | false | Grant it to staff who need to walk a restricted cop zone. |
| `gangland.detainment.bypass.command` | op | false | Grant it to staff who may use commands while cuffed or jailed. |
| `gangland.lootchest.tier.<id>` (each tier that unlocks by permission) | op | true | Negate the tier's node for players who should not open it. |
| Every other node added to `plugin.yml` in 0.23.2 (for example `gangland.cars.bypass`, `gangland.command.cop.setup`, `gangland.shop.admin`) | op | op | No change. These only make a missing declaration explicit. |

## 4. Changed YAML text
Shipped files change for fresh installs only. An existing server keeps the text it has; to take the new text, copy it
from this table into the file.

| File | Key or comment | Old | New |
|------|----------------|-----|-----|
| `turf/turf_messages.yml` | `Bar_Max_Contest` | `&7A capture that goes nowhere for &f%max_contest%&7 ends.` | `&7A capture ends after &f%max_contest%&7 in total.` |
| `copsncrooks/detainment.yml` | comment above `Sentence:` | `# "Serve Sentence" closes the GUI and counts down. Sentence length is based` / `# on the player's wanted level at arrest time. Expires -> automatic release.` | `# "Serve Sentence" closes the GUI. The sentence runs on its own from the arrest,` / `# offline too. Length is based on the wanted level at arrest time. Expires -> automatic release.` |
| `turf/turf_rules.yml` | comment above `Max_Contest_Minutes` | `# A capture still running after this many minutes ends as stalled; the defenders keep the turf. 0 turns it off.` | `# A capture ends this many minutes after it started, in total, whatever happens; the defenders keep the turf. 0 turns it off.` |

No value changes in any file.

## 5. New message keys
Copied from the merged files. Each key also has a code fallback, so a server without the key shows the default text.

**`copsncrooks/wanted_messages.yml`** (and `_es`):
- `No_Cell.Title` = `&eFined and released`
- `No_Cell.Subtitle` = `&7No jail had a free cell`
- `No_Cell.Chat` = `&7No jail had a free cell, so you were fined &f%money_symbol%%amount%&7 and let go. Your record is marked served.`
- `No_Cell.Chat_No_Fine` = `&7No jail had a free cell, so you were let go. Your record is marked served.`
- `No_Cell.Staff` = `&c[Cops] &7No jail had a free cell for &f%player%&7: fined and released. Build one with &f/glw cop setup quickstart <name>&7.`
- `Seized.Restore_Failed` = `&cYour seized items could not be returned right now. They are kept and come back when you next join.`

**`copsncrooks/jail_messages.yml`** (and `_es`):
- `Cuffed_Countdown` = `&cCuffed &8| &7jail in &f%seconds%s &8| &7tap sneak to break free, right-click the officer to bribe, or wait for your crew`
- `Cuffed_Escorted` = `&cCuffed &8| &7being taken in &8| &7tap sneak to break free, right-click the officer to bribe, or wait for your crew`
- `Paperwork_Hint` = `&7Right-click your &fPaperwork&7: bail &f%money_symbol%%bail%&7, bribe &f%money_symbol%%bribe%&7, or the commissary.`
- `Paperwork_Hint_No_Commissary` = `&7Right-click your &fPaperwork&7: bail &f%money_symbol%%bail%&7 or bribe &f%money_symbol%%bribe%&7.`
- `Serve_Running` = `&7Your sentence is already running: &f%time%&7 left.`
- `Serve_Offline` = `&7The clock keeps running while you are offline.`
- `Serve_Quarry` = `&7Mine in the quarry to cut it.`
- `Serve_Confirm` = `&7Your sentence runs: &f%time%&7 left. It keeps running while you are offline.`

**`copsncrooks/setup.yml`** (no `_es` file ships for setup):
- `Quickstart_Done` = `&aQuickstart: jail &f%jail%&a and station &f%name%&a (#%station%) are linked. Now stand just outside the jail door and run &f/glw jail setexit %jail%&a: two cop spawners will be placed there.`
- `Quickstart_Jail_Nearby` = `&cThere is already a jail within %blocks% blocks.`
- `Quickstart_Name_Missing` = `&cGive the station a name: /glw cop setup quickstart <name>`

**`copsncrooks/commands.yml`** (and `_es`):
- `Exit_Spawners` = `&aPlaced %count% cop spawners beside the exit for station &f%station%&a.`
- `Removed_Cleanup` = `&7Also removed: %volumes% volume(s), the exit, %links% station link(s).`

**`turf/turf_messages.yml`**:
- `Alerts.Over_Cap` = `&c%turf%: capture stopped, your gang reached its turf cap (%cap%).`
- `Alerts.Abandoned_Owner` = `&a%gang% abandoned the attack on %turf%`
- `Alerts.Abandoned_Attacker` = `&7You abandoned the attack on %turf%: nobody stayed inside`
- `Digest.Abandoned` = `&7Attack on %turf% abandoned by %gang%`
- `Digest.Over_Cap` = `&7Capture of %turf% stopped: turf cap reached`

## 6. Jails removed before 0.23.2
`/glw jail remove <id>` in 0.23.2 removes the jail's cells, quarry and yard volumes, its exit and its station links. A jail
removed on 0.23.1 or earlier left those behind. Their regions are named `jail-<id>-cells`, `jail-<id>-quarry`,
`jail-<id>-yard` and `jail-<id>-cells-restricted`. The release does not clear them for you, because a reused jail id could
adopt them.

To find and remove them:
1. Run `/glw cop setup list region`. A region whose `<id>` names a jail that is no longer in `/glw jail list` is an orphan.
2. Run `/glw cop setup remove region <id>` for each orphan.

## 7. Owner decisions taken by default
These were not settled by the owner, so the release took the option shown. Each has the alternative you can ask for.

- **D-02, the hot-cash bag on a fine-only arrest:** the bag is not taken; only the charge-sheet fine is. Alternative: take the bag as at a jailed intake.
- **D-03, who is told a cell is missing:** every player holding `gangland.command.cop.setup` gets one chat line per no-cell arrest, and the console logs a WARN. There is no cooldown. Alternative: once per server run, a cooldown, or a new staff node.
- **D-04, the stall rule:** a capture ends a set number of minutes after it started, in total. Alternative: reset the clock while the bar keeps moving.
- **D-05, the part of a no-cell fine the wallet cannot cover:** it is forgiven. Alternative: carry it as a debt on the record.
- **D-08, quickstart spawners:** quickstart places none, because the exit does not exist yet. The next `/glw jail setexit <id>` places two beside the exit for a linked station that has none, never inside a cell volume. Alternative: place them at quickstart time by looking for the wall.
- **D-09, which jail a station books into:** the link names the jail the station's transport serves, and booking still takes the nearest jail with a free cell. Alternative: booking prefers the jail linked to the station that delivered the prisoner.
- **D-12, a failed inventory save at intake:** the player is jailed, his inventory is left alone, and his Paperwork goes to a free slot or the ground. Alternative: abort the intake and leave him cuffed.
- **D-13, the legendary chest:** it opens to players by the tier's permission node, which defaults to true, at its level. Alternative: switch the shipped tier to its key item.
- **D-21, a following police car at a trail end:** a following car behind a waiting car parks, and its cop gets out, instead of being stall-released. Alternative: keep the stall release.
