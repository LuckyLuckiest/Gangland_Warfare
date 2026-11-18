# 0.22.0 Changelog - Record, jail and the road
[← Back to Documentation Index](../README.md)

Read [migration-0.22.0.md](../migration-0.22.0.md) before you start the server. **Replace Keystone (1.17.0), the core jar
and every module jar together.** Then make the by-hand config edits listed there: the new turf powerups and the bail block
are not copied into the other files that already exist. `settings.yml`, the message files and the inventory menus (the phone menus included) are replaced at first start: your old copy is kept beside each as `*-old.yml`, so copy your edits back from it.

## Requires
- **Keystone 1.17.0.** Older Keystone stops Gangland at start (KeystoneFloor).
- **gangland-api 3.0** and `Host_Api: 3.0` in every module. A 2.x module is refused with `module.host.incompatible`.
- **Bartizan** (soft, as before). cops-n-crooks needs it; without it the cops, jail and bounty modules stay off.
- **Citizens** (soft). Bounty hunters, staffed roadblocks and transport escorts need it. Without it the hunters stay
  idle, transport uses the old timer and roadblocks have no staff.
- **gangland-gadget** for roadblock spikes and flat tyres.

## Changed

### Signs run on Keystone
- Every sign works as before: same text, same messages, same `gangland.sign.create` and `gangland.sign.break` nodes.
  Placed signs keep their text and need nothing.
- A hand-typed `[BUY]`, `BUY` or `[glw-buy]` header now needs `gangland.sign.create` too. Before, a player without the node
  could place a working trade sign by typing the header. Grant the node to anyone who should keep placing them.
- **Warning (KS-SG-08, owner decision open):** while Gangland is installed, another plugin's sign whose first line is `BUY`, `SELL`, `VIEW`, `WANTED` or `BOUNTY` (for example EssentialsX `[Buy]` or `[Sell]`) is taken as a Gangland sign. Without `gangland.sign.create` it is refused by the sign create gate; with it, it is validated as a Gangland sign. Such signs cannot be made while Gangland is installed.
- The "Might be missing something!" sign text now lives in Keystone (T-839).

### Criminal record
- **Every crime the city learns about goes on your record:** crime, heat, district and time. The record survives restarts.
- **District bounty:** each open crime is worth its heat times `Bounty_Per_Heat` (10). A crime cools by a quarter a day.
- **`/glw record`** prints your rap sheet: one row per district with crimes, heat and bounty, then Recognized and Dead or
  Alive lines where you are over the thresholds, and the nearest station to pay at. `/glw record <player>` is for staff.
- **`/glw record pay [district]`** pays a district's bounty from your wallet when you stand within 8 blocks of a station.
  No district means the one you stand in, else the largest. The money goes to the city. Insufficient funds changes nothing.
- **Jail intake clears the record:** arrest marks your open crimes served. Escape and death keep them open.
- **Recognized:** at 0 stars in a district where your record reaches 1000, a cop within 24 blocks who can see you makes you
  wanted at one star, once per 120 seconds.
- **Dead or Alive:** while you are wanted in a district where your record reaches 10000, the cops chasing you go straight to
  combat. You get one warning per chase. Surrender and busted rules are unchanged.

### Wanted posters
- A `[glw-bounty]` sign with `poster` on its second line opens a wanted board. It lists players whose bounty heat
  (notoriety plus posted money) is at least `Bounty.Poster.Minimum` (1000), highest first. Each head shows the price to pay.
- `view`, `pay` and `clear` signs work exactly as in 0.21.8. The board title comes from the messages file (T-839).

### Bounty hunters
- A posse of NPC bounty hunters rides out after a player whose bounty heat is 1000 or more, while that player has no stars,
  is not in an escape search and has no posse already out. Tier 1 sends 2 hunters, tier 2 (4000) 3, tier 3 (12000) 4.
- Hunters spawn 60 to 90 blocks away, out of everyone's sight, and track the last spot the city saw you.
- **Capture, not kill:** a lethal hit on the mark with a posse member within 4 blocks is cancelled. You are handcuffed as
  Dead or Alive and taken to the station. The posted money is burned, not paid out. Like a cop bust, it needs `User.Death.Respawn.Enable` true (T-1017).
- **They give up** after 180 seconds with no sighting. **They stand down** if you pick up stars. Every ending starts a
  600-second cooldown. Hunters ignore bystanders and never call the police.
- `/glw hunter send <player>` (op) sends a tier-1 posse at once, for testing.

### Playable jail
- **Jail volumes:** `/glw jail volume <id> <cells|quarry|yard>` sets the cell block, quarry or yard with the setup wand.
  The cell block is restricted: a free player who storms it is charged with trespass. `/glw jail info <id>` lists them.
- **Visuals:** Slowness and Blindness apply only while you are handcuffed. Once jailed they lift.
  `Jail.Visuals.Blind_In_Jail: true` restores the old behaviour.
- **Quarry:** breaking a stone-type block in your jail's quarry takes 5 seconds off your sentence, one credit per second,
  up to half the original sentence. Other blocks stay unbreakable.
- **Jailbreak:** a jailed player with a lockpick (jailed players can pick up lockpicks thrown in) holds right-click on a loose wall in his cell block for 8 seconds (`Jail.Jailbreak.Hold_Seconds`) without moving more than a block. The escapee is released in place, and the escape is a Jailbreak crime.
- **Commissary:** the paperwork menu has a Commissary button. Bread costs 50, an apple 30, cooked beef 120 from your wallet.
- **Yard:** a crime committed in your jail's yard while jailed is dropped: no heat, no stars, no sentence change.
- Jailed players can eat commissary food.

### Friend bail
- **`/glw bail <player>`** pays a jailed player's bail from your wallet, at exactly the price on his paperwork. He is
  released with the bail reason and his items come back. You must be online and not restrained, and cannot bail yourself.
- A bailer waits 300 seconds between bails. A player can receive at most 2 friend bails per 24 hours.
- The phone's Bail a Friend button (slot 29) opens an anvil for the name.

### Prisoner transport
- After a cuff, a driver and two escort cops walk the prisoner on foot to the nearest station with a jail, instead of the
  20-second countdown. The prisoner is pulled back when he gets more than 4 blocks away. When a leg starts, the prisoner is
  brought to the escort (by default from up to 48 blocks away) and is then walked to the station.
- Within 3 blocks of the station the leg ends and intake runs as before.
- **Gang alerts:** online gang mates and allies are told where he is at the start and every 10 seconds.
- **Rescue:** if the driver and every escort die, he is freed. Holding right-click on the driver also frees him.
- **Falls back to the timer** when transport is off, Citizens is missing, no station is within 300 blocks, the arrest is a
  bounty capture, or the leg runs past 180 seconds. Legs are memory only.

### Gang heat and raids
- A crime by a gang member inside a turf his own gang owns adds heat to that turf. Heat cools 10 a minute.
- At 75% of 1500 the gang's online members are warned. At 1500 a **raid** starts: every member inside gets 2 stars,
  and members who walk in during the raid get them too. The raid lasts 180 seconds. With nobody inside it waits up to 10
  minutes before it lapses.
- **Jailed during a raid:** if a member is jailed during the raid, that turf pays no income for 60 minutes. Otherwise the
  gang survives the raid. Heat resets to 0.
- Heat and raids are memory only: a restart clears them. The turf's standing guards fight the cops as before.

### Precinct payroll (turf powerups)
- **Precinct Delay** (`precinct_delay`, 2500, one hour): the dispatch time for a chased member or ally of the owner gang
  standing on the turf is multiplied by 1.5, at most 3.0 times.
- **Precinct Blind Eye** (`precinct_blind_eye`, 2500, one hour): the evasion search radius of a chased member or ally of the
  owner gang standing on the turf is multiplied by 0.75, at least 0.25 times. Other players, and places off the turf, see no change.

### Phone bounty board
- **Phone > Bounties > Active Bounties** lists online players with posted money, highest first, in pages.
- **Wanted List** lists online players at one star or more, most stars first.
- Clicking a row opens the Place Bounty anvil with that name filled in.
- You never appear in your own lists, and `/glw bounty set` on yourself is refused (T-547).

### Roadblocks and spike strips
- **Barrier:** a suspect at 3 stars or more driving over 6 blocks per second gets a 5-block SPRUCE_FENCE barrier across the
  road. The barrier is searched for ahead along the route, from the nearest distance (`Distance_Ahead`, 40 blocks) out to
  `Max_Distance_Ahead` (160), in `Search_Step` (8) block steps. It waits beyond the driver's view. With no spot, nothing is
  placed and no cooldown starts. One per suspect per 45 seconds.
- **New keys** (`roadblocks.yml`): `Max_Distance_Ahead` and `Search_Step`, for the barrier and the Spike strip.
- **Staff:** two cops stand at the barrier. They are real cops and count for kill crimes. They leave when the barrier goes or
  the chase ends.
- **Restore:** the barrier vanishes 60 seconds after the driver could have reached it (travel time added), also across a restart.
- **Spikes:** at 4 stars a 5-block TRIPWIRE strip is laid 30 blocks ahead instead. A car that drives over it is slowed to half
  speed and loses 50 durability, once per strip. The driver is told the tyres are shredded. The strip is taken up 60 seconds after the driver could have reached it.
- **Flat tyres** stay with the car through park, dismount, remount and restart, until you pick the car up and place it again.
- The no-pop-in rule holds: nothing is placed where a player can see the spot.

### Pursuit breakers
- **Setup wand:** the BREAKER save takes the block you look at (up to 6 blocks away) as its trigger, not the block under your
  feet (T-1042).
- **Trigger:** an arrow that hits the trigger, or a Bartizan bullet that hits it, drops the structure. Up to 400 blocks turn
  to air and fall as cosmetic blocks, which place nothing and drop nothing. At most 100 falling blocks are shown.
- **Stun:** cops within 6 blocks get Slowness (`Slowness_Level` 2) for 5 seconds and 4 damage.
- **Rebuild:** the structure comes back exactly after 90 seconds, also after a restart or chunk unload.
- A wanted player who fires a breaker sees a `Breakers` line in the pursuit report.
- Only an arrow or bullet fires one; a mob or cop shot that hits the trigger fires it too, as built.

### Bounty hunter licence
- **`/glw hunter license`** buys a licence for 5000 from your wallet, valid 7 real days. Run it again to see when yours expires.
- **`/glw hunter contracts`** (licensed) lists online targets with posted money above the takedown minimum, excluding your own
  money. Never you, your gang mates or allies. Clicking one takes the contract. Only one at a time. A target can be taken again
  30 minutes after his last contract was taken.
- **Tracking:** the contract compass carries its own target: the last spot the city saw him, refreshed every 5 seconds, never his live position. Your other compasses are not changed (while you are searched for, they show your way out). If you die or are downed, the contract compass is not dropped, and you get it back when you respawn or stand up.
- **Capture:** hold right-click on your downed contract target for 3 seconds. He is handcuffed as Dead or Alive with you as captor.
- **Capture window:** if your lethal hit on your contract target would not leave him capturable, the hit does not kill. He is held
  downed, frozen and untouchable for 15 seconds (`Hunters.License.Capture_Window_Seconds`). A capture inside the window stands
  him up and runs the normal capture. Any other exit (time out, either of you quits, you die or are restrained, the contract
  ends, reload) is his postponed death, credited to you, exactly once. A server stop inside the window kills him uncredited (known limit, T-1018).
- **Payout** at intake: his posted money, excluding yours, plus a quarter of his fine (up to 2500). A kill pays only the posted
  money through the existing claim. Gang mates and allies are never paid.
- A contract ends on capture, kill, release, quit, or after 30 minutes.

### Temporary blocks
- Blocks the cops and the breakers change come back exactly as they were: type and state. They are restored when their time is
  up, at a server stop, when their chunk loads, or at startup. They drop nothing and explosions skip them.

## Fixed
- **T-547** `/glw bounty set` accepted your own name. Refused now, and the phone board never lists you.
- **UI-21** Phone slots 21 and 23 had no handlers. They open the bounty lists now.
- **T-549** Witnesses called the police on bounty hunters. They do not now.
- **T-839** Bounty view title was hard-coded English. It comes from the messages file.
- **T-1029** A failed head lookup no longer breaks the bounty view, poster windows or phone lists. A plain head is shown instead.
- **T-1042** Breaker trigger at the admin's feet (see Pursuit breakers).

## Docket
- Fixed: T-547, UI-21, T-549, T-839 (partly; the Keystone message gets its own row), T-1042, T-1030 (roadblock route
  search), T-1048 (commissary food while jailed), T-1029.
- Open and kept on the docket: T-840 (bounty view opens about six seconds after the click), T-1039 (jailbreak escapee stays
  in the cell block), T-1002 (a non-lethal hit on a COMBAT hunter stays assault, as decided), T-1017 (posse capture behind BustedListener Respawn gate).
- WB-37 is partly stale (the phone bounty page opens from one place in phone.yml); recorded, not changed.

## Open items
- **Owner decisions:** the defaults are listed in the programme's DECISIONS-DEFAULTED file. The main ones: jailbreak escapees are released where they stand; the quarry credit base resets
  on sentence growth, reload or restart; licence shielding (a friend can retake a contract the moment it expires).

## For developers
- **gangland-api 3.0** (additive): `CarSpikedEvent`, `Crimes.JAILBREAK`, `WantedCause.RECOGNIZED` and `RAID`, the poster
  messages and `Settings.getBountyPosterMinimum()`. See [gangland-api.md](../gangland-api.md).
- **New tables:** `cop_temp_block`, `criminal_record`, `hunter_license`; nullable `detainment.captor_id`.
- **Seams:** `TempBlocks` in `copsncrooks` (`place`, `restore`, `isTemporary`); `LastReported` for the hunters and the
  licence compass; `RecognitionListener`, `RescueService`, `ReleasePipeline.release(..., ESCAPED)`.
- **Log lines:** `RECORD`, `HUNTERS`, `JAIL`, `QUARRY`, `COMMISSARY`, `YARD`, `JAILBREAK`, `TRANSPORT`, `GANGHEAT`, `RAID`,
  `PAYROLL`, `ROADBLOCK`, `SPIKE`, `BREAKER`, `BAIL`, `LICENSE`, `CONTRACT`, `TEMPBLOCK`.
