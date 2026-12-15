# 0.23.2 Changelog - Nothing lost, every arrest counts
[← Back to Documentation Index](../README.md)

Read [migration-0.23.2.md](../migration-0.23.2.md) before you start the server. It lists the permission defaults that changed, the YAML text that changed for fresh installs, the new message keys and the behaviour you must read first. Upgrade from 0.23.1. Replace the core jar and every module jar together.

## Requires
- **Keystone 1.17.0**, unchanged from 0.23.1.
- **gangland-api 3.1**, unchanged. Every module keeps the `Host_Api` it had in 0.23.1.
- **Bartizan 0.6.0** and **Citizens 2.0.41** or newer, as before.

## New
### Quickstart jail setup
- **`/glw cop setup quickstart <name>`** builds a jail where you stand, a station with that name at the same spot, and links them, in one step. It needs `gangland.command.cop.setup`. It refuses with one line, and builds nothing, when a jail is already within 5 blocks, a station already has that name, or no name is given.
- **`/glw jail setexit <id>`** now places two cop spawners beside the exit for a linked station that has no spawner yet. The quickstart message tells you to run it from just outside the jail door.

### The way out while cuffed
- **A countdown every second while you are cuffed:** the action bar shows how long until you are taken to jail, or, when an officer is walking you to the station, that you are being taken in. Both lines name the three ways out: tap sneak to break free, right-click the officer to bribe, or wait for your crew.
- **Paperwork in hand:** when you are booked, the Jail Paperwork is selected in your hotbar, and chat says what you can do with it, with the bail and bribe prices.
- **A served sentence** shows the Sentence served title after you are released.
- **Serve Sentence** stays. Its lore explains the running clock: it keeps running while you are offline, and in a quarry you can cut it.

### Admin cuff and uncuff
- **`/glw cuff <player>`** handcuffs the player and starts the arrest transit, as an officer's cuff does. A linked station with a free transport takes him by escort; otherwise a 20 second timer runs and the intake follows.
- **An admin-cuffed player can be rescued and bribed.** When no officer holds his cuff, the lead escort of his transport counts as the officer who cuffed him.
- **`/glw uncuff <player>`** releases through the same release pipeline as every other release, so the seized items come back.

## Changed
- **No free cell is a fine and a release.** When no jail has a free cell (none at all, or every jail full), an arrest charges the fine from the wallet only, clears the stars, and releases the player. The record is marked served. Nothing is seized and no cell is used. The part of the fine the wallet cannot cover is forgiven. Online staff holding `gangland.command.cop.setup` get one chat line, and the console logs a WARN.
- **Items are never lost or duplicated.** A cuffed player who dies is booked without his items being copied into the drops. The Paperwork is given after the death and is not lost to the server's clear. A failed inventory save keeps the player's gear and is retried at his next join; a later arrest does not overwrite it. Items gained in jail are kept at release. The Paperwork is stripped first, so it never returns to the player.
- **Release without an exit.** A released prisoner goes to the exit of his jail, else the global exit, else the fallback waypoint, else any waypoint, else the spawn of the world he is in. A dead player is not teleported. The console WARN names the jail id and `/glw jail setexit <id>`.
- **`/glw jail remove <id>`** also removes that jail's cell, quarry and yard volumes, its exit and its station links. It reports what it removed.
- **Permission defaults** are declared in `plugin.yml`. The phone menu is open to everyone. Posting a bounty is open to everyone (`/glw bounty set`); removing one stays with staff. Staff trespass bypass and cuffed-command bypass are off by default, so an op is no longer exempt unless granted. Legendary chest tiers that unlock by permission are open at their level. Every other node the code checks is declared at its existing default, so nothing else changes. See the migration note.
- **Fair captures.**
  - Only survival and adventure players count in a capture, on both sides. A spectator or creative player is skipped like a dead one.
  - A gang at its turf cap is told before a capture starts, and a contest stops at once when the attackers reach their cap.
  - The stall line reads "A capture ends after N in total": the capture ends N minutes after it started.
  - An attack in which every attacker leaves the turf is announced as abandoned, to the owners and the attackers.
- **Police cars.**
  - A bend within a degree of the corner angle (a pickup truck turning exactly 45 degrees) no longer keeps the police car at corner speed: the slow-down is released within 20 blocks after the bend.
  - A suspect who stops 10 to 14 blocks past a corner of 105 degrees or more: the police car behind now measures the rest of that corner, so it cannot take it unslowed.
  - A following police car of the same chase parks behind a waiting police car at the end of the trail, at least a follow gap apart, and its cop gets out as at any trail end. It is no longer stall-released. This applies only when you have stopped and only behind a waiting car.

## Config
- **No new knobs.** Every new line is a message string in the module's own YAML, with its code fallback.
- **New message keys** (the `_es` files carry the new keys of `jail_messages`, `wanted_messages` and `commands`):
  - `copsncrooks/wanted_messages.yml`: `No_Cell.Title`, `No_Cell.Subtitle`, `No_Cell.Chat`, `No_Cell.Chat_No_Fine`, `No_Cell.Staff`, `Seized.Restore_Failed`.
  - `copsncrooks/jail_messages.yml`: `Cuffed_Countdown`, `Cuffed_Escorted`, `Paperwork_Hint`, `Paperwork_Hint_No_Commissary`, `Serve_Running`, `Serve_Offline`, `Serve_Quarry`, `Serve_Confirm`.
  - `copsncrooks/setup.yml`: `Quickstart_Done`, `Quickstart_Jail_Nearby`, `Quickstart_Name_Missing`.
  - `copsncrooks/commands.yml`: `Exit_Spawners`, `Removed_Cleanup`.
  - `turf/turf_messages.yml`: `Alerts.Over_Cap`, `Alerts.Abandoned_Owner`, `Alerts.Abandoned_Attacker`, `Digest.Abandoned`, `Digest.Over_Cap`.
- **Changed text:** `Bar_Max_Contest` in `turf_messages.yml` now says the capture ends after the time in total. The comments above `Serve Sentence` in `detainment.yml` and above `Max_Contest_Minutes` in `turf_rules.yml` now describe the code. Fresh installs get the new text. Existing servers keep their current file (see the migration note).

## Commands
- **`/glw cop setup quickstart <name>`** is new. `/glw cuff`, `/glw uncuff`, `/glw jail remove` and `/glw jail setexit <id>` behave as described above.

## Debug lines
- **`NOCELL <player> fine=<paid> stars=<n> origin=<origin> death=<bool> exit=<label>`** when an arrest finds no free cell.
- **`RELEASE <player> reason=<reason> exit=<label>`** on every release. The label is `jail`, `fallback`, `spawn` or `none`.

## Fixed
- **T-1177** an arrest with no free cell is a fine and a release, not a release with the stars kept and no fine.
- **T-1180** items dropped by a cuffed player who died were also returned at release, so he ended with two copies.
- **T-1236** the Jail Paperwork given during a death was cleared by the server, so a player booked after a death had none.
- **T-1194** a failed inventory save no longer takes the player's gear: the arrest goes on with the gear left alone, and the Paperwork goes to a free slot or the ground.
- **T-1237** a failed restore is retried at the next join and is no longer overwritten by the next intake's snapshot.
- **T-1195** items gained in jail are kept at release.
- **T-1212**, **T-1210**, **T-1178** and **T-1211**: permission defaults for the phone menu, bounty posting, the staff trespass and cuffed-command bypasses, and the legendary chest tiers. See the migration note.
- **T-1216** partly fixed: a contest stops when the attacking gang reaches its turf cap. The case of a challenger that disbands is still open (see Known issues).
- **T-1217** the stall line matches the code.
- **T-1218** partly fixed: spectators and creative players do not count in a capture. Players away from their keyboard still count (see Known issues).
- **CJ-17** `/glw cuff` starts the arrest transit, and `/glw uncuff` releases through the release pipeline.
- **CJ-22** the cuffed countdown and the way-out options show on the action bar every second.
- **CJ-30** Serve Sentence explains the running clock.
- **T-1047** and **T-1238** `/glw jail remove` removes the jail's volumes, exit and station links.
- **T-1171** a bend within a degree of the corner angle no longer keeps a police car at corner speed.
- **T-1172** a suspect who stops just past a sharp corner no longer leaves a police car unslowed for it.
- **T-1142** a following police car parks behind a waiting police car at the end of the trail, instead of being stall-released.

## Known issues
- **A capture whose challenger disbands:** when the challenging gang disbands during the contest, the over-cap change does not cover it, and the case is open.
- **Away-from-keyboard players** still count towards a capture. An AFK filter is out of scope for this release.
- **A phone item on the downed path** can be duplicated. Out of scope for this release.
- **A dangling jail id after a removal:** a player held in a jail that was removed keeps that jail's id. Release still works, through the fallback chain above, and the console WARN names the id.
- **A police car restart at a bend:** a police car that restarts from rest in a bend was not reproduced by a live replay, so it is still an open question for the owner. Carried from 0.23.1.
- **A stolen police car comes back** after its chunk reloads, until the server restarts (carried from 0.23.1).
- **A hotwire stays valid:** a player who hotwired a police car keeps that access until the car is gone (carried from 0.23.1).
- **Nothing persists:** a restart mid-chase leaves no police car (carried from 0.23.1).
- **A wide, gently rounded turn:** a police car measures a bend from the way it came in, so on a wide turn that bends a little at a time it can enter at full speed and slow down only for the second half (carried from 0.23.1).
- **A police car that stopped behind you close to a corner** can take the rest of the bend faster than the corner speed when it pulls away. It stays on the road (carried from 0.23.1).

## Docket
- Each fixed id above is in the bug docket with its commit and its covering test. The open ids are listed under Known issues.

## API
- **`gangland-api` 3.1**, unchanged. No module descriptor (`module.yml`) changed. No database change.
