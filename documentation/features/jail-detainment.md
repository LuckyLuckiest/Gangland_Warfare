# Jail & Detainment

[← Bank & Banker](./bank.md) | [Back to Index](../README.md) | [Next: Wearables →](./wearables.md)

---

## Overview

The detainment system handles the full arrest pipeline — from a cop snapping handcuffs on a player to the player sitting
in a jail cell. It also supports manual admin arrests and releases at any time via commands.

A player moves through three possible states:

| State        | Description                                                  |
|--------------|--------------------------------------------------------------|
| `NORMAL`     | Free and unrestrained.                                       |
| `HANDCUFFED` | Restrained but not yet jailed. Movement is severely limited. |
| `JAILED`     | Teleported to a jail location and held there.                |

---

## Handcuffing

When a cop successfully cuffs a player — or an admin uses the cuff command — the following effects are applied
immediately and persist until release:

- **Slowness IV** — movement is almost completely restricted.
- **Blindness I** — partial vision impairment.
- **Weapons disabled** — the player cannot fire or use any Gangland weapon while restrained.
- An **action bar countdown** updates every second: how long until you are taken to jail, or, while an escort walks you to the station, that you are being taken in. It names the three ways out: tap sneak to break free, right-click the officer to bribe, or wait for your crew.

These effects do not expire on their own. They are lifted only when the player is formally released.

> **Logout protection**: If a handcuffed player disconnects before being jailed, they are automatically moved to the
`JAILED` state when they reconnect. They cannot escape by logging out.

---

## Jailing

After a player is handcuffed, the system (or an admin) jails them:

1. The player is teleported to the configured jail location.
2. Restraint effects continue inside the jail.
3. The player's detainment record is saved to the database — server restarts do not free them.
4. On respawn (if the player dies while jailed), they are re-teleported to the jail and effects are reapplied.

Each jail has a **capacity cap** — once full, no additional players can be sent there until someone is released. You can
configure the capacity in `copsncrooks/detainment.yml` (`Detainment.Jail.Max_Capacity`).

---

## Bail

As of 0.7.5-DEV, a jailed player can **pay their way out**. The paperwork view inside the jail exposes a
**Pay Bail** action that charges the player's cash balance and releases them with their seized inventory intact.

- **Cost** — `Bail.Base_Cost + (wanted_at_arrest × Bail.Per_Wanted_Level)`. A one-star arrest pays base; a
  five-star fugitive pays a lot more.
- **Charged from cash** — not from bank balance. If the player's cash is short, bail fails with
  `INSUFFICIENT_FUNDS` and no money is deducted.
- **Inventory restoration** — routes through the same `ReleasePipeline` used by sentence-served and admin-release
  paths, so seized items are returned intact.
- **Post-jail only** — you cannot bail out of handcuffs. See **Bribery** below for the pre-jail path.

---

## Bribery

Two kinds of bribes run off the same `BribeService` machinery but at different stages of the arrest flow.

### Handcuff Bribe (pre-jail)

While a player is handcuffed but not yet jailed, they can attempt to bribe the arresting cop. This path is **always
successful if funded** — no dice roll.

- **Cost** — `Handcuff_Bribe.Base_Cost + (wanted × Handcuff_Bribe.Per_Wanted_Level)`.
- **Effect** — releases the cuffs and clears the wanted level; the cop returns to patrol.

### Jail Bribe (post-jail)

A risky shortcut from inside the cell. Pay the cost and roll against `Success_Chance`:

- **Cost** — `Jail_Bribe.Base_Cost + (wanted × Jail_Bribe.Per_Wanted_Level)`.
- **On success** — same release path as bail: seized inventory restored.
- **On failure** — the money is gone **and** your sentence is extended by `Fail_Penalty_Seconds`.

---

## Break Free

Handcuffed (pre-jail) players can attempt to physically break free by tapping a configured key. Requires
`Break_Free.Taps_Required` inputs within `Break_Free.Reset_Window_Ticks` ticks — 25 taps in 40 ticks by default
(two seconds).

If they drop below the pace, the counter resets. This is an intentionally narrow window: break-free is meant as
a skill path, not a reliable escape.

---

## Sentence

If the player does nothing — no bail, no bribe, no break-free — they serve their time and are released
automatically.

- **Duration** — `Sentence.Base_Seconds + (wanted_at_arrest × Sentence.Per_Wanted_Level_Seconds)`. Default: 3
  minutes base + 1 minute per wanted star. A five-star fugitive serves 8 minutes.
- **Charge sheet (0.15.0)** — the arresting cops read out the crimes of the chase and fine the player from the
  **wallet only** (never the bank, never below zero): `Wanted.Charge_Sheet.Base + Per_Wanted_Level x stars` in
  `copsncrooks/wanted.yml`, at most `Maximum`. Whatever the wallet could not cover is added to the sentence
  (`Seconds_Per_Unpaid` seconds per unit of money, at most `Max_Extra_Seconds`). Example at 2 stars with the defaults:
  fine 700; a player holding 300 pays 300 and serves the 400 he could not pay as 40 extra seconds. A player who is dead
  at intake (the death bill was already paid) is not fined, nor is a player with no stars and no crimes (an admin
  `/glw jail throw` of an innocent player), and `Charge_Sheet.Enable: false` turns the whole thing off.
  The paperwork screen shows the fine paid and the extra time; both are saved on the detainment row
  (`fine_paid`, `fine_extra_seconds`).
- **Wanted level at jail** — jailing clears the stars with the cause `ARREST`; the heat of the chase is forgotten.
- **Serve Sentence** — the Paperwork button explains the running clock: it keeps running while you are offline, and in a quarry you can cut it.
- **Paperwork in hand** — when you are booked, the Jail Paperwork is selected in your hotbar, and chat names the bail and bribe prices.
- **Completion sound** — `Detainment.Sounds.Sentence_Complete` plays on release.
- **Released exit waypoint** — falls back to `Detainment.Fallback_Exit_Waypoint` if the jail has no per-jail
  exit configured.

---

## Release

Releasing a player removes all restraint effects, clears their detainment record, and returns them to the `NORMAL`
state. Release can happen via:

- **Bail** — player pays (see above).
- **Successful bribe** — handcuff bribe (pre-jail) or jail bribe (post-jail, with dice roll).
- **Break-free** — player wins the tap-race while handcuffed.
- **Sentence served** — automatic timeout.
- **Admin release** — `/glw jail release <player>` or `/glw uncuff <player>`.
- **No free cell** — an arrest finds no jail with a free cell (none at all, or every jail full): the fine comes from the wallet only, the record is marked served, and the player is released at once. Nothing is seized and no cell is used.

All paths funnel through a single `ReleasePipeline`, so seized items are restored consistently regardless of how
the player got out. Items gained in jail are kept at release, and the Paperwork is stripped first, so it never returns.

A released prisoner goes to his jail's exit, else the global exit, else the fallback waypoint, else any waypoint, else
the spawn of the world he is in. A jail with no exit logs a console WARN naming the jail id. A dead player is not
teleported. A player who dies while cuffed with no free cell is charged the hospital bill only.

### Seized items across a server update

A player may stay jailed while the server moves to a newer Minecraft version. The seized items are upgraded when they
are given back, so there is no need to release anybody first. This matters for a move from 1.20.4 or older to 1.20.6 or
newer: guns, phones and other items made before Gangland 0.25.0 keep their tags, a shulker box keeps its content, a
head its owner and a spawner its mob. Checked with items saved on 1.16.5, 1.18.2 and 1.20.4 and given back on Spigot
1.20.6, 1.21.1, 1.21.11 and 26.3 and on Paper 1.21.11 and 26.2.

Two things are still lost, as before: what a spawn egg carries for its mob, such as a custom name, on Spigot 1.21.11 and
newer, and the colour of leather armour that was saved on 1.18.2 or older and is given back on Paper 1.21.11 or newer.

A stack that cannot be upgraded stops the whole return: the items stay saved, the player is told so, and the next join
tries again. Going back to an older Minecraft version, or from Paper 1.21.11 or newer to Spigot, is not possible: that
server cannot read the items, and they stay saved too.

---

## Commands

### Admin — Cuffing

| Command                | Description                       |
|------------------------|-----------------------------------|
| `/glw cuff <player>`   | Manually handcuff a player.       |
| `/glw uncuff <player>` | Remove handcuffs without jailing. |

### Admin — Jail Management

| Command                      | Description                                      |
|------------------------------|--------------------------------------------------|
| `/glw jail create`           | Creates a jail at your current location.         |
| `/glw jail remove <id>`      | Removes the jail with the given ID.              |
| `/glw jail throw <player>`   | Sends a player directly to jail (skips cuffing). |
| `/glw jail release <player>` | Releases a jailed or cuffed player.              |

---

## Configuration

The full detainment block lives in `copsncrooks/detainment.yml` under the top-level `Detainment:` key (it was in
`settings.yml` until 0.15.1; a value still tuned there is used, with a console warning, until it is copied over). Every
subsection is tunable independently. The guarding cop's radius moved to `cops.yml` as `Cops.Behaviour.Guard_Radius`.

```yaml
Detainment:
   Transit:
      Delay_Ticks: 400                 # Ticks between handcuff and jail teleport
   Break_Free:
      Taps_Required: 25
      Reset_Window_Ticks: 40
   Handcuff_Bribe:
      Base_Cost: 500.0
      Per_Wanted_Level: 250.0
   Bail:
      Base_Cost: 2500.0
      Per_Wanted_Level: 1000.0
   Jail_Bribe:
      Base_Cost: 1000.0
      Per_Wanted_Level: 500.0
      Success_Chance: 0.35             # 0.0 – 1.0
      Fail_Penalty_Seconds: 60         # Sentence extension on a failed bribe
   Sentence:
      Base_Seconds: 180
      Per_Wanted_Level_Seconds: 60
   Fallback_Exit_Waypoint: "spawn"     # Used when a jail has no specific exit waypoint
   Sounds:
      Bail_Success: "BLOCK_NOTE_BLOCK_PLING"
      Bribe_Success: "ENTITY_VILLAGER_YES"
      Bribe_Fail: "ENTITY_VILLAGER_NO"
      Transit_Commit: "BLOCK_IRON_DOOR_CLOSE"
      Sentence_Complete: "BLOCK_BELL_USE"
```

The fine itself is configured in `copsncrooks/wanted.yml` under `Wanted.Charge_Sheet` (`Enable`, `Base`, `Per_Wanted_Level`,
`Maximum`, `Seconds_Per_Unpaid`, `Max_Extra_Seconds`); its text is in `copsncrooks/wanted_messages.yml`. See the
[Configuration Reference](../developer/configuration.md#wantedyml-npcwantedyml).

Cuffing behavior (cop-side radius, attempts, cooldown) is configured per cop tier in `cops.yml`. See
the [Cops N Crooks guide](./cops-n-crooks.md#configuration).

---

## API

The `DetainmentService` is the single point of contact for all arrest logic.

```java
DetainmentService detainment = gangland.getContext().get(DetainmentService.class);

// Check a player's state
DetainmentState state = detainment.getState(player);
// state is NORMAL, HANDCUFFED, or JAILED

boolean cuffed = detainment.isHandcuffed(player);
boolean inJail = detainment.isJailed(player);

// Apply handcuffs
detainment.

handcuff(player);

// Send to a specific jail
detainment.

jail(player, jailId);

// Release completely
detainment.

release(player);
```

The `JailService` manages jail locations:

```java
JailService jailService = gangland.getContext().get(JailService.class);

// Get all jails
List<Jail> jails = jailService.getAllJails();

// Get a specific jail
Optional<Jail> jail = jailService.getJail(jailId);

// Check if a jail has available capacity
boolean hasSpace = jailService.hasCapacity(jailId);
```

Bail and bribery each have their own typed-result service:

```java
BailService   bail   = gangland.getContext().get(BailService.class);
BribeService  bribe  = gangland.getContext().get(BribeService.class);

double cost = bail.computeCost(player);
BailResult result = bail.tryPayBail(player);
// SUCCESS | INSUFFICIENT_FUNDS | NOT_JAILED | ECONOMY_ERROR
```

Every release path — bail, bribe, break-free, sentence-served, admin — funnels through the single
`ReleasePipeline`.

---

[← Bank & Banker](./bank.md) | [Back to Index](../README.md) | [Next: Wearables →](./wearables.md)

## Playable jail (0.22.0)
Config: `copsncrooks/jail.yml`; messages `jail_messages.yml` + `_es`. Player detail: [changelog](../v0.22.0/CHANGELOG.md).

- **Volumes:** `/glw jail volume <jailId> <cells|quarry|yard>` stores the setup wand selection as that jail's part. Admin
  regions are named `jail-<id>-<part>`. The cell block is also tagged `restricted`, so storming it is `Trespass_Restricted`.
  `/glw jail info <id>` lists them. A jail without volumes behaves as before, apart from the visuals below.
- **Visuals:** Slowness and Blindness apply only while handcuffed (cuffed or in transit). They are removed once jailed and
  never re-applied. `Jail.Visuals.Blind_In_Jail: true` keeps the 0.21.8 behaviour.
- **Quarry** (`Quarry.Enabled`, `Seconds_Per_Block` 5, `Max_Share` 0.5, `Pace_Millis` 1000, `Materials`): breaking a listed
  block in the jail's quarry cuts that many seconds from the sentence and the break is cancelled. The base is the time
  left at the first credit; it resets on sentence growth, reload or restart.
- **Commissary** (`Commissary.Enabled`, `Items.*`): a Commissary button in the paperwork menu buys food from the wallet.
  Known issue: food cannot be eaten while jailed until the fix lands (T-1048).
- **Yard** (`Yard.Enabled`): a crime committed in the jail's yard while jailed is dropped (no heat, no stars, no sentence change).
- **Jailbreak** (`Jailbreak.*`, lane jailbreak): a lockpick thrown over the wall can be picked up. Holding right-click on
  `Wall_Material` inside the cell block for `Hold_Seconds` consumes one lockpick, releases the player where he stands
  (`ReleaseReason.ESCAPED`, last in the enum) and commits `Jailbreak` (weight 450). Moving or letting go cancels.
  The wall is not opened: the escapee leaves the cell block by the way the jail build allows (T-1039, owner list).

### Friend bail (`copsncrooks/detainment.yml`, `Detainment.Bail.Friend`)
- `/glw bail <player>` (tab-completes jailed players): the payer pays the target's exact bail price from the wallet; the
  target is released with `BAIL`. Money goes to the city.
- `Cooldown_Seconds` 300 per payer; `Target_Cap` 2 friend bails per `Target_Cap_Hours` 24 per target (memory).
- The phone's Bail a Friend button (slot 29 of `phone.yml`) asks for a name and runs `/glw bail <name>`.
