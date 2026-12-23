# Cops N Crooks

[← Changelog](../v0.7.5-DEV/CHANGELOG.md) | [Back to Index](../README.md) | [Next: Traders →](./traders.md)

---

## Overview

Cops N Crooks brings fully AI-driven police NPCs to your server. When a player accumulates a wanted level, police
officers spawn in the world, track the player down, and attempt to arrest them. The system is powered by the Citizens
plugin and requires it to function.

The number and strength of cops that respond scales with the player's wanted level — a low-level offender draws a couple
of rookie officers, while a five-star fugitive faces a military response.

> **Module status (0.7.5-DEV): feature-complete.** Cops N Crooks shipped across three releases:
> 0.7.3-DEV laid down the cop AI and wanted system, 0.7.4-DEV added civilians and the shared NPC base,
> and 0.7.5-DEV closes the loop with traders, a banker, and bail. See the **Related Systems** footer.

---

## How It Works

1. A player earns **wanted stars** through kills, crimes, or admin commands.
2. The system periodically checks for wanted players and spawns cops near them.
3. Cops pick up the player's trail, pursue them, and attempt a cuff-and-arrest.
4. If the arrest is successful, the player is jailed. If the player escapes or kills the cops, their wanted level decays
   over time.
5. **Dying clears your wanted level** — but so does evading the cops long enough.

---

## Cop Tiers

Cop strength is determined by the player's wanted level. Higher tiers have more health, deal more damage, move faster,
and carry better equipment.

| Tier | Name       | Health | Damage | Speed | Can Use Firearms | Skips Cuffing |
|------|------------|--------|--------|-------|------------------|---------------|
| 1    | Officer    | 20     | 2.0    | 1.0×  | No               | No            |
| 2    | Sergeant   | 25     | 3.0    | 1.1×  | No               | No            |
| 3    | Lieutenant | 30     | 4.0    | 1.2×  | Yes              | No            |
| 4    | SWAT       | 40     | 5.0    | 1.3×  | Yes              | Yes           |
| 5    | Military   | 60     | 7.0    | 1.4×  | Yes              | Yes           |

> **Skip Cuffing**: Tier 4 and 5 cops do not attempt to cuff the player first — they go straight to lethal engagement.

---

## Cop AI Behavior

Cops follow a state machine with three primary states. All cops hunting the same wanted player form one **squad** that
shares what its members see.

### Squad awareness

A cop knows where the player is only through a sighting — its own or any squad member's. A cop *sees* the player when
they are within `Alert_Range` (default 40 blocks) and in its line of sight. The crime scene counts as the first
sighting, and a player who hits a cop gives their position away to the whole squad.

- **Seen in the last 1.5 seconds:** the squad chases them. Melee cops surround them instead of queueing behind
  each other; armed cops spread across their tier's formation arc 7–12 blocks away and keep moving while they fire
  (see [Squad Tactics](#squad-tactics)).
- **Out of sight:** the squad goes to where they were last seen, then fans out and searches in widening circles until
  someone spots them again.

### Pursuit

The cop is closing in to cuff the player. When the direct path fails — stairs on the far side of a building, a closed
door, a long approach — the squad plans a route starting from the player's side (a rooftop is searched from the top
down), shares it between its members, opens doors and climbs ladders on the way. If no route exists at all, the cops
wait at the foot of the structure, facing the player, for as long as they are wanted.

A cop leaves a pursuit in only two cases, and the spawner then replaces it: it stayed stuck for `Pursuit.Max_Ticks`
AI ticks while no squad member could see the player, or the player got farther away than `Pursuit.Max_Distance`.

### Combat

Armed cops fire at the player whenever they can see them within `Alert_Range`, with proper reload cycles. Inside
their firing band they work a post on the squad's formation and side-step to a new spot every few seconds while
they keep shooting; out of view they climb after the player like any other cop. A shooter holds its shot while a
squad-mate stands in its line of fire.

Melee cops start a swing within `Combat_Range` (4 blocks), but a swing only lands within `Melee.Reach` (3 blocks). It
can miss (the tier's `Difficulty` sets the hit chance), does less damage the further out it lands, and varies by
`Melee.Damage_Spread`. When one cop is attacked, every cop in its group joins the fight.

A badly hurt cop (30% health or less by default) breaks off, radios it, and takes cover out of the player's sight for
up to 10 seconds before it comes back out and fights on. A cop with no cover nearby keeps fighting.

### Cuffing

Officers and sergeants cuff first, then fight. While one cop cuffs the player, the rest of the group holds posts
around them. Only one cop can cuff a player at a time. Every cuff the player breaks out of counts against the whole
group: after `Max_Cuff_Attempts` escapes (3 by default), or as soon as the player hits a cop, the whole group stops
cuffing, switches to combat and radios "Suspect is resisting!" The group stays hostile until the wanted level clears.

**A suspect in a vehicle (0.24.0).** A cop who starts to cuff a player seated in a vehicle that stands takes them out
first and goes on cuffing them on foot. A gadget car stays parked there with its fuel, durability, tyres and tracker tag,
the player stands beside it (over it when both sides are walled off or hold lava, fire or deep water), and chat says "You are pulled out of your car." (`Arrest.Taken_Out_Of_Car` in
`wanted_messages.yml`, `""` turns it off). A rider is taken off the horse. A cop does not pull a driver out of a car that
moves; whoever still sits in a vehicle when the cuffs go on is taken out at that moment, however the arrest came about
(a cop, a bust, a bounty hunter, `/glw cuff`). The same happens before the move to the jail.

Taking them out costs no time: the wind-up (`Cuff_Cooldown_Ticks`) goes on, and it ends in the cuffs whatever they do with
the seat. A cop takes them out once per wind-up; a player who climbs back into the boat or onto the horse is taken out of it
by the cuffs. A cop who can no longer reach the spot where they landed walks up to them for about 2 seconds, still cuffing; one
who is out of reach after that has broken out of the cuff.

A cuffed or jailed player gets into no gadget car, and neither does one a cop is cuffing right now. When that cop dies, gives
up or loses reach of them, they may get in again. If a cuffed or jailed player drives all the same (another plugin seated
them), they are taken out as soon as the car moves.

Debug lines:

- `TAKEN_OUT <player> step=<cuffing|cuffs|jail|steer> vehicle=<car type or entity type> out=<true|false> at=<x>,<y>,<z>`:
  `cuffing` is a cop's wind-up, `cuffs` the moment the cuffs go on, `jail` the move to the cell, `steer` a restrained
  player's car that moved. `out=false` means another plugin refused the exit; a gadget car is parked all the same.
- `DRIVE_REFUSED <player> by=<board|cuffing|steer> car=<type>`: once per click on a car (`board` is a cuffed or jailed
  player, `cuffing` one a cop is cuffing), or once per drive.

---

## Squad Tactics

Every tier fights as a squad. Shooters spread over a **formation arc** around the player, so they never stand
shoulder to shoulder on one side. Melee tiers always surround the player evenly, whatever the arc says.

| Tier       | Role   | Formation arc | Strafe | Reposition |
|------------|--------|---------------|--------|------------|
| Officer    | Melee  | surround      | 10°    | every 4 s  |
| Sergeant   | Melee  | surround      | 10°    | every 4 s  |
| Lieutenant | Ranged | 200°          | 10°    | every 4 s  |
| SWAT       | Ranged | 270°          | 15°    | every 3 s  |
| Military   | Ranged | 330°          | 20°    | every 2 s  |

A shooter that is walking aims a little worse (`Moving_Aim_Error`). Set `Tactics.Enabled: false` (for every tier, or
in one tier's own `Tactics` block) to restore 0.11's positioning only: shooters freeze in their firing band, with no
formation, no strafing and no order / contact / reload / check-fire radio lines. It is not a full rollback to 0.11:
casualty, backup and dispatch radio, retreat to cover and the cuff-then-fight escalation stay on. Switch those off
with `Radio.Enabled: false`, `Backup.Enabled: false`, `Retreat.Enabled: false` and `Radio.Responder_Max: 0`.

### Squad Roles (0.13.0)

Each new cop takes a **role** inside its squad, laid over its tier: the role decides how the cop is dressed and armed,
where it stands and how it fights, and it shows in the cop's name. Roles fill in the order of the wanted level's
`Squad_Composition`; cops past the end of the list (backup, extra cops) take its last role. Everything about the roles
lives in its own file, `copsncrooks/cop_roles.yml`, written on first start when it is missing (an older `cops.yml` is never
touched). Delete the file and the same built-in roles apply.

| Role         | From level | Looks like                                    | Gun by tier (3 / 4 / 5)        | Does                                                                                   |
|--------------|------------|-----------------------------------------------|--------------------------------|----------------------------------------------------------------------------------------|
| ➤ Pointman   | 1          | Blue leather cap                              | rifle / steyr_aug / steyr_aug  | Front and centre, close in; the squad's radio voice while no Commander is on it        |
| ⚔ Assault    | 1          | Black balaclava, chainmail                    | mp5 / steyr_aug / golden_ak47  | The fan's ends, pushing in and strafing wide                                           |
| ★ Commander  | 3          | Glinting gold helmet                          | revolver / revolver / golden_ak47 | Radio voice from the rear of the band; when it goes down: "Commander down!", fall back |
| ⛨ Defender   | 3          | Shield, the squad's heaviest armour           | shotgun / shotgun / sawn_off or shotgun | Holds the centre post up front; its shield takes half of every hit from its front |
| ⌖ Marksman   | 3          | Green ghillie hood and leggings               | scout / scout / awp            | Stands 22-32 blocks out, far behind the rest; slower but surer shots                   |
| ✚ Medic      | 4          | Red cap, white leather, a golden apple        | revolver / mp5 / mp5 or steyr_aug | Walks over to hurt squad mates and patches them up (see Field Care below)          |

Every role keeps its identity piece on every tier, while its armour and gun grow with the tier: Officer and Sergeant
light (leather/chain), Lieutenant chain/iron, SWAT iron/diamond, Military diamond/netherite. The Medic always carries
the weakest gun of its squad, but never a weak one at Military. Tiers 1 and 2 are melee (`Can_Use_Weapons: false`):
their cops keep the tier's melee weapon whatever the role's `Weapon_Pool` says.

The Marksman's band is clamped under its gun's reach (`Projectile.Distance`), so it only stands far with a long gun:
the scout (100) and the awp (120) leave its 22-32 band whole, the M4 rifle (10) would pull it in to 8-10.

The default callsign `Format` is `"%rank% %role% &f%name% &7#%badge%"`: `Officer ✚ Medic Bob #1592` above the head,
with the role's colour and symbol from its `Display` block. `%rank%` stays the tier's `Display_Name`; for a cop with
no role (`Roles_Enabled: false`) `%role%` disappears with its space. The radio does not read this `Format`: it names a
cop with `Speaker_Name` (see Police Radio). Remove `%role%` from `Cops.Names.Format` to hide the role on the hologram.
Set `Roles_Enabled: false` in `cop_roles.yml` to spawn
every cop as its plain tier again.

The Defender's front cone is judged from whoever dealt the damage: the shooter for a bullet or arrow, the attacker for
anything else. Area damage (a grenade, fire) is credited to its thrower, so a blast behind a Defender is still halved
while the thrower stands in front of it. The Commander fall-back is a retreat: `Cops.Retreat.Enabled: false` turns it
off, and each cop that falls back may radio the Fall_Back line right after "Commander down!".

### Field Care (0.13.0)

A cop at or below `Field_Care.Health_Fraction` (half) of its max health is **hurt**: it limps (`Limp_Speed`, 0.7 of its
tier speed), bleeds (redstone-block blood at random body spots, denser the more hurt, with a heavier burst on every hit taken) and radios "I'm hit!" once. A **Medic** cop of the same squad within
`Medic_Radius` (36 blocks, enough to reach a Marksman at its far post) walks straight over to it (a direct route, not from cover to cover), and the squad calls
"Covering fire!". Once the medic is within `Heal_Range` (2.5 blocks) both hold still: the patient crouches and both keep
shooting. A patient on its way to cover is treated once it gets there, never held in the open; the time it spends
walking there does not count toward the 15 s below. After `Channel_Ticks` (3 s) the patient gets `Heal_Fraction` (half)
of its max health back, with heart particles and "Patched up". A hit on the medic starts the 3 s over ("Pinned down"). A
squad without a Medic cop never heals; a medic that cannot reach its patient within 15 s gives up. If another plugin
cancels the heal, the treatment ends quietly and that cop is not treated again for 15 s.

| Key (`Cops.Field_Care`) | Default | Does                                                     |
|-------------------------|---------|----------------------------------------------------------|
| `Enabled`               | true    | false: no limp, bleeding or treatment                    |
| `Health_Fraction`       | 0.5     | Hurt at or below this share of max health (0-1)          |
| `Limp_Speed`            | 0.7     | A hurt cop's speed, as a share of its tier speed (0.1-1) |
| `Medic_Enabled`         | true    | false: cops still get hurt, but nobody treats them       |
| `Medic_Radius`          | 36.0    | Blocks a medic answers a hurt squad mate within (2-64)   |
| `Heal_Range`            | 2.5     | Blocks from the patient the medic treats it from (1-6)   |
| `Channel_Ticks`         | 60      | Ticks one treatment takes                                |
| `Heal_Fraction`         | 0.5     | Share of max health one treatment restores (0-1)         |
| `Hurt.Bleed_Particle`   | BLOCK_CRACK | Blood particle; drawn with redstone-block data (`BLOCK` on 1.20.5+), falls back to red dust |
| `Hurt.Bleed_Count`      | 6       | Particles per spot (1-50), up to double at death's door  |
| `Hurt.Bleed_Spots`      | all six | HEAD, CHEST, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG; a burst picks 1-2 |

Every key is optional: a `cops.yml` without the block gets these defaults.

"I'm hit!" and "Patched up" are `Radio.Priority` lines, so other squad chatter never swallows them. A `cops.yml` from
before 0.13.0 keeps its own `Radio.Priority` list: add `"Hit"` and `"Patched_Up"` to it.

---

## Police Radio

Cops talk on the radio, and the lines show up in chat. Every player within `Radio.Range` (32 blocks) of the speaking
cop hears them, bystanders included. The hunted player hears their own pursuers from `Radio.Target_Range` (64
blocks). Each line plays a short click sound.

- **Contacts:** a cop that spots the player calls out the distance and direction, and the squad calls it when it
  loses sight of them.
- **Orders and acknowledgements:** the squad leader orders members to push in or take a flank, and the ordered cop
  answers ("Copy.") a moment later. Shooters also call out repositioning, reloading and check-fire.
- **Casualties:** "Officer down!" when a cop dies, or a leader change when the leader dies. Since 0.21.2 a cop killed
  where no cop saw the killer or the body says nothing: dispatch asks for him (`Radio_Check`) and reports him missing
  (`Officer_Missing`) on a timer from his last radio check-in, then sends backup to that spot. See Silent officers below.
- **Dispatch:** a new wanted level, a tier escalation, and the stand-down when the player is cleared. A cop who saw a
  crime radios it in (`Officer_Report`, 0.21.2: "%reporter% reports %crime% near %place%. All units respond.", spoken by
  dispatch about the crime spot, never where the player is by then, after `Dispatch_Wanted` when the report raises his
  first star; a report on a player no squad hunts that raises no star says nothing). A landed 911 call
  ("[DISPATCH] 911 caller reports Car theft near the Docks.", `Caller_911`, the crime by its display name) is a dispatch
  line since 0.21.1, so it plays even when the call has just made the player wanted and no cop is out yet. The
  caller's own lines are in [wanted-bounty.md](./wanted-bounty.md#witnesses-and-911-calls-0200).
- **Responders:** a Contact, Officer Down or Backup call pulls in up to `Radio.Responder_Max` (2) nearby cops within
  `Radio.Range`. Only cops that are idle, walking home or chasing a civilian answer, including cops from another
  wanted player's group. A cop that is cuffing, guarding or hunting a player of its own never leaves it. This is the
  cops hearing each other, so it works even when no player is near.
- **Backup:** when a cop goes down, the squad requests `Backup.Extra_Cops` (1) extra cops for
  `Backup.Duration_Ticks` (30 s), at most once per `Backup.Cooldown_Ticks` (60 s). When the backup runs out, the
  surplus cops that aren't fighting walk home.
- **Regroup (0.15.0):** "Two down! Pull back to cover, backup is coming!" when the squad falls back, and "Backup's
  here! All units, push together!" when it pushes. See Regroup below.
- **Shots fired (0.15.0):** the nearest cop of the hunted player's squad says where it heard a shot. See Shot Noise below.
- **Dispatch (0.16.0):** "3 units en route from Central, ETA 12 s." when units leave a station, "Squad down. Backup inbound
  in 13 s." after a wipe, "Lost him heading north-east. Units ahead, pick him up." on a hand-off, "Holding the corner." and
  "Eyes on suspect near the Docks, moving north-east." from posted cops, and "Units returning to patrol." when the trail
  goes cold. Every line may carry `%place%`, the district name at the spot, or "the area" (`Unknown_Place`).
- **Resisting**, **retreat** and **field care** lines, as described above.
- **A chase with a car, and the arrest (0.24.0):** the lines below. The suspect hears each one, also when the squad says
  something else in the same moment.

  | Line | Said when | By | Example |
  |------|-----------|----|---------|
  | `Vehicle_Pursuit` | a police car joins the chase and he still sits in a gadget car | the cop at its wheel | "In pursuit of a red Sports Car, heading north-east." |
  | `Suspect_Bailed` | he leaves his car by himself in sight of a cop of his chase | the cop who sees him | "He's out of the car, on foot!" |
  | `Roadblock_Set` | a barrier is placed, about a second later | dispatch | "Roadblock is up near the Docks." |
  | `Spikes_Hit` | his car hits a spike strip | the squad leader; dispatch when no cop is left | "Spikes got him, his tyres are gone!" |
  | `Pull_Over_Fled` | a driver does not stop for a pull-over, about a second later; it names the car that was told to stop, also when he has left it | dispatch | "He ran the stop, red Sports Car, heading south." |
  | `Out_Of_Car` | a cop takes him out of his standing car to cuff him | that cop | "Out of the car, hands where I can see them!" |
  | `Cuffing` | a cop starts to cuff him | that cop | "Cuffing him, cover me." |
  | `In_Custody` | the cuffs are on, after a bust too | the cop who cuffed him | "Suspect in custody." |

  `%vehicle%` is the car the way the suspect description says it (`Suspect.Named_Car` in `wanted_messages.yml`), or
  "vehicle" (`Suspect.Vehicle`) when it is not a car of `items/cars.yml`. `%direction%` is the way he went: from the police
  car to him, or from where he was told to stop. A spike strip that is laid is not announced, since that would warn him. A
  car that is wrecked under him says nothing either. `Spikes_Hit`, `Out_Of_Car` and `In_Custody` are priority lines whatever
  your `Radio.Priority` list says. Cooldowns per squad, under `Radio.Cooldown_Ticks`: 400 for `Vehicle_Pursuit`, 200 for
  `Suspect_Bailed`, `Roadblock_Set`, `Pull_Over_Fled` and `Cuffing`, none for the other three.

**Speaker names (0.16.1):** a cop's name on the radio is set by `Speaker_Name` in `cop_radio_messages.yml`, a template
with these placeholders:

- `{rank}`: the tier's `Display_Name`, colour kept, e.g. `&9Officer`.
- `{role}`: the role word in its colour, without the symbol, e.g. `&cMedic`. Empty for a cop with no role.
- `{name}`: the first name from `Cops.Names.First_Names`. Empty when that list is empty.
- `{number}`: the badge number, e.g. `1592`.

An empty placeholder takes its colour code with it and the doubled space goes. The line's own colour resumes after the
name, so a coloured name does not recolour the rest of the line. The default `"{rank} {role} &f{name} &7#{number}"`
gives `Officer Medic Bob #1592`, the same text as before. For a rank and name only, use `"{rank} {name}"`. The same
name is used wherever the radio names a cop: the speaker, a `%unit%` in a line, and a `%member%` a cop is named by.

Lines are throttled per squad and per player, so chat never floods. Every line is in `copsncrooks/cop_radio_messages.yml`
(Spanish: `_es.yml`). Each key is a list that one entry is picked from at random, and `[]` silences that line.
`Radio.Enabled: false` silences the radio for players but keeps responders and backup working.

Debug (0.24.0): `RADIO <key> hunted=<name|-> heard=<n> suspect=<true|false>` is logged once for each radio line that
somebody heard, gang shouts included. `heard` counts the players who got it, `suspect` says whether the hunted player is one
of them. It belongs to the module `Gangland` in `Debug.Modules`, not to `Cops N Crooks`.

---

### Silent officers (0.21.2)

Each cop keeps a last radio check-in: where he was and when. A cop whose squad is in contact checks in every half
second; any other cop (a beat cop, a squad cop searching) every `Check_In.Check_In_Seconds` (10). A cop killed by a
player where no cop saw the killer and no cop saw the body fall becomes a **silent unit**:

1. He leaves his squads without `Man_Down`, a casualty or a backup request. His role keeps its slot in the squad, and a
   beat cop's station holds his replacement, so no refill appears for a death nobody knows of. Only a cop who held a
   slot holds one: a walker the squad sent home, or one stranded past `Pursuit.Max_Distance`, holds none. A silent
   Commander still leads, so a Commander the squad sent home keeps walking. The chase's evasion clock holds while he
   is the only cop "on" the suspect.
2. `Check_In_Seconds` after his last check-in dispatch says `Radio_Check`.
3. `Silent_Seconds` (20) after it, `Officer_Missing` names his last check-in. The squad records the casualty and
   requests backup; when it was hunting the killer its cold-trail hold is released, the new units spawn on the
   suspect's side of that spot (no hand-off lead past it) and the squad is tipped there. A beat cop's station sends
   the nearest beat cop of the station to walk to the spot; the held replacement follows once `Respawn_Seconds` (30)
   have passed since the death (at the station spot, or while a player has it in view at a nearby spot nobody sees,
   T-606), never at `Officer_Missing` itself. Both hold the spot (no wander, no walk back to the beat) until `Scene_Seconds` (60) after dispatch learned
   of the death (`Officer_Missing`, or a 911 call first); a replacement that spawns later stays on its beat. A cop with neither (his squad gone since) sends nobody.
4. When his squad was hunting the killer, and is still his squad, the kill counts now (`Pursuit_Presumed`). Otherwise
   (his squad gone since counts as none) a scene opens at the
   spot for `Scene_Seconds` (60): the first unit within 6 blocks says `Scene_Found`; a cop who sees the killer while he is
   within `Scene_Radius` (32) of it counts the kill and says `Scene_Suspect`; nobody spots him in time: `Scene_Clear`, no stars.
   A cop spawned less than `Spawn_Grace_Seconds` (3) ago can do neither: he does not count the kill nor find the
   scene until his grace is over (owner ruling T-601, 0.21.2 R3; 0 = off). Debug: `SCENE grace <killer> at=x,y,z
   cop=<name>`.

A cop who saw only the body radios `Officer down!` at once and a scene opens at the body. A cop who saw you hit him
(an `Assault_Cop` report on the radio) keeps the radio live too: that report stands and the kill is not counted
again. A civilian's 911 call about the kill that lands first closes that kill's silence (the one whose body lay where
the call says). One kill counts once: a call landing after `Pursuit_Presumed` or a scene counted it commits nothing. A squad's backup spawns on the suspect's side of the
spot and is still held to `Pursuit.Max_Distance` (80) of him, so a killer who left more than about 80 blocks from the
scene is not found there. Only a death starts a silence: a stuck or
vanished cop always answers. The silent path needs `Kill_Cop` in `wanted.yml` `Witnesses.Crimes` (the heat ledger on);
`Check_In.Enable: false` restores the 0.21.1 radio.

## Losing the Cops and the Chase (0.15.0 and 0.15.2)

The chase around a wanted player is configured in `copsncrooks/wanted.yml` (heat, evasion, HUD, charge sheet) and
`copsncrooks/wanted_messages.yml`; see [Wanted & Bounty](./wanted-bounty.md) for the player-facing rules.

- **Evasion reads the squad's sightings.** Every cop in the group shares what it sees. The evasion clock counts "no
  cop has seen you" from the squad's last sighting, and a cop that is walking home (`RETURNING`) does not count as
  pursuit. Since 0.21.2 no live hunting cop is no escape: the search runs on at the last-known spot at
  `No_Cop_Inside_Speed` inside the zone, and the fixed decay timer stays off while the squad exists. With every cop
  dead, dispatch says `Stand_Down` when the chase ends.
- **Evasion end decisions (0.15.2+).** With `Drop_Mode: ONE_STAR` (the default), every evasion drops one star. With `ALL_STARS`, every evasion drops all. With `AUTO`, the cops judge the chase and decide: a rampage drops one star at a time, a small chase or a long quiet one drops all stars, leaving the zone drops half your stars. The server can learn typical chase lengths and escape habits to tune timers and identify repeat offenders. Full rules in [Wanted & Bounty](./wanted-bounty.md).
- **Regroup.** When `Regroup.Casualties` (2) cops of one squad die within `Regroup.Window_Seconds` (20), the whole squad
  falls back to cover for at most `Regroup.Fall_Back_Seconds` (15), radios for backup (the regroup grants it itself
  when none is active), and pushes together once all of it, backup included, is within `Regroup.Arrival_Radius` (24)
  blocks of the suspect, or when `Fall_Back_Seconds` runs out. With `Backup.Enabled: false` it falls back and pushes
  without the two radio lines. One regroup per `Regroup.Cooldown_Seconds` (60) and squad; a squad
  that cuffs first never regroups. `Regroup.Enabled: false` keeps the 0.13.0 behaviour. A Commander call for a fall-back
  during a regroup keeps the longer of the two.
- **Shot noise.** A Bartizan weapon fired by a wanted player inside `Shot_Noise.Radius` of a cop of his squad (GUN 48,
  THROWABLE 16, MELEE 0 = silent; a type that is not listed is silent) reports the shooter's position to the squad.
  The squad counts it as a sighting, so evasion resets, and the nearest cop calls "Shots fired!" (throttled to once
  per `Cooldown_Ticks.Shots_Fired`, 3 s, per shooter). The line respects the radio gaps like any line outside
  `Radio.Priority`, so it can be dropped right after another squad line; the sighting always lands. Players who are not
  wanted, and NPC shooters, are ignored.
- **Wanted HUD.** The boss bar, star card, title, siren, zone ring and compass are shown to the hunted player only and
  disappear when the chase ends.

---

## How a chase ends

### Surrender (0.21.0)

At 1 to 3 stars you can give yourself up. Crouch with empty hands (or with a white banner in hand) while the squad can see you.
The cops hold their fire and the arrest uses the surrender scale: half the sentence, half the fine and 75% bail. Standing up
before the cuffs land ends it. Hitting a cop within `Resist_Window_Seconds` (10) adds `Resisting_Arrest`. Above `Max_Stars`
(3) the cops do not take you alive and the line `Too_Hot` plays.

Config: `copsncrooks/detainment.yml` under `Detainment.Surrender` (`Enabled`, `Max_Stars`, `Sentence_Multiplier`,
`Fine_Multiplier`, `Bail_Multiplier`, `Resist_Window_Seconds`). Texts: `copsncrooks/wanted_messages.yml` `Surrender.Accepted`,
`Surrender.Resisted`, `Surrender.Too_Hot`. Needs Citizens (no cop NPCs, no surrender).

### Busted (0.21.0)

With downed mode on, a lethal hit while a cop of your hunting squad is in that cop's cuff radius arrests you instead of
downing you. The charge sheet is the only charge and your inventory is seized as for any arrest. Void falls and `/kill` do
not count. A death with no cop nearby is unchanged.

Config: `copsncrooks/detainment.yml` under `Detainment.Busted` (`Enabled`, default `true`). Set it to `false` to restore the
0.20.0 death. Title and subtitle: `copsncrooks/wanted_messages.yml` `Busted.Title` and `Busted.Subtitle`.

Known limit: T-395. A second lethal cop hit in the same tick can still down a busted suspect when several cops shoot at 3
stars or more. Deferred, no grace period in 0.21.0.

### Lockpicks (0.21.0)

While you are cuffed, a lockpick in your inventory counts each sneak tap double, so you break free in half the taps. Each
weighted tap can snap the lockpick, and the line `Lockpick.Snapped` plays when it does. Lockpicks work on `/glw cuff` even
without Citizens.

Config: `copsncrooks/detainment.yml` under `Detainment.Break_Free.Lockpick` (`Tap_Weight` 2, `Snap_Chance` 0.05). Text:
`copsncrooks/wanted_messages.yml` `Lockpick.Snapped`.

### Crew heat (0.21.0)

A crime is shared with online gang mates and allies within 16 blocks of the crime spot, and the line `Crew_Heat.Shared` tells
each of them whose crime it was. Trespass_Restricted, Evading_Police and Brandish_Near_Cop are not shared by default. Ids
unknown to this build are ignored. Needs the gang module.

Config: `copsncrooks/wanted.yml` under `Wanted.Crew_Heat` (`Enable`, `Radius` 16.0, `Exclude_Crimes`). Text:
`copsncrooks/wanted_messages.yml` `Crew_Heat.Shared` (`%player%` is who committed the crime, `%crime%` the crime).

### Rescue (0.21.0)

A crew mate frees you by holding right-click on the cop guarding you for `Hold_Seconds` (3). The rescuer sees the progress line
with the seconds left. When the cuffs come off, both of you gain `Stars` (1) and each gets a line. Needs the gang module.

Known limits: CJ-24 is partly fixed (the rescue path works; the rest of CJ-24 stays open). T-367: a freed prisoner who stands
still can be re-cuffed by the guard who was just released, in the same second. Owner check on a two-client rescue.

Config: `copsncrooks/detainment.yml` under `Detainment.Rescue` (`Enabled`, `Hold_Seconds`, `Stars`). Texts:
`copsncrooks/wanted_messages.yml` `Rescue.Progress`, `Rescue.Freed`, `Rescue.Freed_By`.

### Standoff (0.21.0)

When the cops cannot reach a suspect (no route, or unreachable for 10 seconds), or two cops are killed within 30 seconds of
each other, the squad rings him instead of feeding officers in. Up to four cops take posts in a ring 12 blocks out and the rest
take cover. A countdown of 45 seconds runs, with a negotiation line every 15 seconds. If it runs out the squad moves in and the
suspect gains one star. Only cops in pursuit or combat take part. Patrol, warning and overwatch cops stay out. A standoff
cannot start again for the same suspect within 60 seconds.

Standoff state is kept in memory. A restart forgets a standoff in progress.

Config: `copsncrooks/cops.yml` under `Cops.Standoff` (`Enabled`, `Timer_Seconds`, `Negotiate_Seconds`, `Unreachable_Seconds`,
`Man_Down_Count`, `Man_Down_Window_Seconds`, `Spot_Radius`, `Post_Count`, `Post_Radius`, `Stars_On_Timeout`,
`Cooldown_Seconds`). Radio lines: `copsncrooks/cop_radio_messages.yml` (and `_es`) `Lines.Standoff`, `Lines.Negotiate`,
`Lines.Standoff_Over`.

### Breach (0.21.0)

Against an indoor suspect (more than `Roof_Blocks` (2) of roof above him), up to `Stack_Size` (3) cops stack at a door within
`Door_Radius` (6) of his last known spot and go through together. The stack goes in when it is full or after
`Stack_Wait_Seconds` (6), and officers enter `Entry_Gap_Ticks` (20) ticks apart. At `Flashbang.Min_Stars` (4) stars a flashbang
goes in first: players within `Flashbang.Radius` (8) of the door with a clear line to it are blinded and slowed for
`Flashbang.Ticks` (40). No block is broken. A squad breaches at most once per `Cooldown_Seconds` (30).

Config: `copsncrooks/cops.yml` under `Cops.Breach` (`Enabled`, `Roof_Blocks`, `Door_Radius`, `Stack_Size`, `Stack_Wait_Seconds`,
`Entry_Gap_Ticks`, `Cooldown_Seconds`, `Flashbang.*`). Radio lines: `Lines.Stack_Up`, `Lines.Breach`, `Lines.Flashbang`.

### Pursuit report (0.21.0)

Every chase ends with a report sent to the suspect in chat: how it ended (`Escaped`, `Surrendered`, `Busted`, `Arrested`,
`Wasted`, `Paid_Off` or `Cleared`), how long it lasted, the peak stars, cops down, times cuffed and the cost to the city
(`Per_Cop_Down` 2500 for each cop killed, plus `Per_Heat` 10 for each point of chase heat). A chase that never reached
`Min_Peak_Stars` (1) gets no report.

A chase of `Breaking_News.Min_Stars` (4) or more, or lasting `Min_Seconds` (120) or more, is a server-wide headline when it is
live and again when it ends. Live headlines are at least `Cooldown_Seconds` (300) apart.

Known limit: the report counters are kept in memory. A report that spans a restart counts from the restart.

Config: `copsncrooks/wanted.yml` under `Wanted.Pursuit_Report` (`Enable`, `Min_Peak_Stars`, `City_Cost`, `Breaking_News.Enable`,
`Breaking_News.Min_Stars`, `Breaking_News.Min_Seconds`, `Breaking_News.Cooldown_Seconds`). Texts:
`copsncrooks/wanted_messages.yml` `Pursuit_Report.*` (`Header`, `Ending`, `Duration`, `Peak`, `Cops_Down`, `Busts`, `Cost` and the
`Endings` names) and `Breaking_News.Live` / `Breaking_News.End`.

### Clean getaway (0.21.0)

A clean getaway is the evasion clock taking your last star after a cop has seen you. It pays XP by the peak of stars you
earned through crimes:

| Peak earned stars | XP (`Wanted.Getaway.Experience`) |
|---|---|
| 1 | 0 |
| 2 | 25 |
| 3 | 75 |
| 4 | 175 |
| 5 | 350 |

Only stars raised by crimes count (crimes, kill combos, rescues, standoff timeouts). Stars from signs, bribes or admin
commands never count, so a bought five pays nothing. Any other ending (surrender, busted, arrest, death, the safety-net
timer, a contact, a bribe) pays nothing. A cop must have seen you before the search that ran out. Crimes listed in
`Wanted.Getaway.Exclude_Crimes` never count toward the peak.

Your gang mates and allies who are wanted right now, with at least one star earned through crimes, each get half of your
XP (rounded down) and a chat line. There is no distance limit, and a mate wanted only through a sign does not qualify.

Limits: one paid getaway per `Wanted.Getaway.Cooldown_Seconds` (600) per player; a getaway inside the cooldown pays nothing and
shares nothing. `Wanted.Getaway.Daily_Cap` (1000) caps the XP a player gains from getaways each server-local day, crew
shares included. The report ends with `Getaway: +75 XP`, `Getaway: daily XP cap reached`, or no line when there is nothing to
say. Cooldowns and daily totals are kept in memory, so a restart resets them.

Config: `copsncrooks/wanted.yml` under `Wanted.Getaway` (`Enable`, `Experience`, `Cooldown_Seconds`, `Daily_Cap`,
`Exclude_Crimes`). Texts: `copsncrooks/wanted_messages.yml` `Getaway.Line`, `Getaway.Capped`, `Getaway.Share`. Without Citizens
there are no sightings, so no getaway XP is paid.

### The city's Most Wanted (0.21.0)

The online player with the most earned stars holds the title "the city's Most Wanted". The title needs at least
`Wanted.Most_Wanted.Min_Stars` (4) earned stars, held for `Hold_Seconds` (10) before the title can go to that player. A
challenger takes it only with strictly more earned stars. On a tie the current holder keeps it; otherwise the player who
reached the level first keeps it.

- **Broadcast.** When the title changes hands every online player reads one line. The broadcasts are at most one per
  `Cooldown_Seconds` (120) server-wide. A change inside the cooldown is silent, but the title still moves.
- **Radio.** When the new holder has a cop group (Citizens present), police dispatch says one line near him. Without a group
  the radio line is skipped and the title and broadcast still happen.
- **Losing the title.** The title drops silently when the holder quits, is arrested, dies, escapes or falls below
  `Min_Stars`. It passes to the next qualified player (announced) or stays vacant (no broadcast).
- **Placeholders** for scoreboards, the same for every viewer: `%gangland_cnc_most_wanted%` (the holder's name, empty when
  vacant) and `%gangland_cnc_most_wanted_stars%` (the holder's earned stars, `0` when vacant).
- **No effect on play.** No glow, no extra cops and no tier change.

Config: `copsncrooks/wanted.yml` under `Wanted.Most_Wanted` (`Enable`, `Min_Stars`, `Hold_Seconds`, `Cooldown_Seconds`).
Texts: `copsncrooks/wanted_messages.yml` `Most_Wanted.New`; `copsncrooks/cop_radio_messages.yml` (and `_es`) `Lines.Most_Wanted`.

## Where the Police Come From (0.16.0)

Until 0.15 a cop popped into existence near the suspect. From 0.16.0 the police have **stations**: units leave the
nearest station, take time to arrive, and the squad plays out like a response, not a spawn. Everything here has its own
`Enabled` switch in `copsncrooks/cops.yml` (`Cops.Dispatch`, `Breather`, `Handoff`, `Perimeter`) and `wanted.yml`; switching
one off restores the 0.15 behaviour for that part.

### Stations, dispatch and ETA

An admin places a **station** with the setup wand (below). Cop spawners within `Dispatch.Station_Radius` (32 blocks)
of a station belong to it; `/glw cop spawner set` assigns a new spawner to a station that close, and saving a station
takes the spawners already standing near it.

When a player turns wanted, every missing cop becomes a **pending unit** that leaves the nearest station of the
player's world:

- The **ETA** is the horizontal distance from the station to the suspect divided by `Dispatch.Unit_Speed` (10
  blocks per second), clamped to `Min_Eta_Seconds` (0) .. `Max_Eta_Seconds` (40) and rounded up to whole seconds.
- The squad radios it: "3 units en route from Central, ETA 12 s." (`Dispatch_En_Route`, with the place of the crime in
  the `Dispatch_Wanted` line). Since 0.21.1 the line is said once per squad per 30 s
  (`Cops.Radio.Cooldown_Ticks.Dispatch_En_Route: 600`), so a refill does not sound like a new dispatch.
- A unit appears out of sight: first at a spawner of its station, otherwise on a hidden ring around the suspect,
  otherwise (every spot is visible) the old spawn rules. "Out of sight" means no player who matters has a clear line
  of sight to the spot (a block ray, not a facing cone); the hunted player counts at any distance.
- **Never in front of him (0.21.1).** No unit, refill or post-escape search squad spawns where the hunted player is
  looking: a spot within 60 degrees of his eye direction with a clear line to it is refused on every path, the old
  spawn rules included (the unit then waits for the next spawn run). A unit sent after a hand-off spawns between him and
  the spot it heads for, or ahead of him, only on hidden spots, so only while he cannot see them. Every spot also stays within 0.75 x
  `Cops.Pursuit.Max_Distance` (60 blocks) of him, so a fresh cop is not past the pursuit leash the second it spawns.
- **Lost cops leave (0.21.1).** A cop that gave up the chase beyond `Cops.Pursuit.Max_Distance` is removed as soon as
  no player is looking at it, instead of walking home for up to five minutes. One whose way home is blocked does the
  same: it never vanishes in front of a player (within `Visibility_Check_Distance`, never less than 24 blocks) and keeps
  walking until nobody looks. `Return.Max_Ticks` still ends a walk home that takes too long, but only once nobody
  within 24 blocks is looking at it, or once someone has stared at it from that close for `Return.Watched_Cap_Seconds`
  (60) past `Max_Ticks`: nobody can pin a walker forever. On the post-escape search
  the leash is measured to the spot the squad is searching, not to where he hides: searchers there are neither sent
  home nor replaced however far off he is, and a replacement only appears within reach of that spot. Nobody saw where the player went, so the
  replacement searches the squad's last-known spot, never where he is now. A level drop calls off units no longer needed before they arrive, and sends home the cops already there beyond the new level's count, a cop holding a perimeter post included (the squad's last Commander stays; a cop in a fight, cuffing or guarding goes once he is free). A new wanted level fields that level's count whatever the last one ended with: walkers still in range are called back only as many as it needs (its Commander first), and cops still hunting beyond it go home, whether the stars went one at a time or all at once. Cops sent home that are still in range are the first called back when the level rises again or a cop falls; one called back is back on duty, so if it gives up the chase later it walks home for good. Cops answering a radio call stay even when they put the squad over its count, and the post-escape search keeps every cop it called back, even one a star drop had marked for home or a backup
  that ran out mid-search. While the whole squad is lost
  (cops walking home, a hand-off pending, units on the road) the evasion countdown pauses instead of restarting.
- **Tips are not sightings (0.21.1).** The crime scene, a hand-off seed and a hit from cover tell the squad where to
  search; only a cop who really sees the player makes the squad chase his live position.
- A world with no station keeps the old ring spawn with no delay (ETA 0).
- **The chase clock waits for the cops.** While units are on the road and none stands in the world, the evasion clock holds:
  no search opens and no star can drop. A unit that fails to spawn for 10 s past its ETA stops counting.
- A **logout** drops every unit on its way. After the **rejoin** the first units are sent only once
  `Rejoin_Grace_Seconds` (15) have passed, and still need their ETA; the cops are not dropped on the spot where he
  reappeared, and the chase clock holds until a unit arrives.

### Mixed squads

`cop_roles.yml` `Squad_Composition` entries may carry a tier: `"Marksman@3"` is a Marksman of tier 3; `"Marksman"` keeps
the star's tier. The bundled file mixes tiers from three stars up (1-2 stars have no `@`):

| Stars | Squad |
|---|---|
| 3 | Commander@3, Pointman@2, Defender@3, Marksman@3, Assault@2 |
| 4 | Commander@4, Pointman@3, Defender@4, Marksman@4, Medic@3, Assault@3 |
| 5 | Commander@5, Pointman@4, Defender@5, Marksman@5, Medic@4, Assault@4 |

Five stars used to fall back to the four-star squad; it now has its own entry. Remove the `@suffixes` from a line to
get one tier for the whole squad again. An unknown or invalid tier is reported at startup and counts as "the star's tier".

### The breather

When a squad is **wiped out** (it loses every cop within `Breather.Wipe_Window_Seconds`, 10 s) the replacement does not
arrive at once: the player gets a breather of `Breather.Seconds` for his star level (15, 13, 10, 8 and 6 seconds for
1 to 5 stars) plus the units' ETA, and the radio says "Squad down. Backup inbound in N s." (`Wipe_Refill`). A wipe is
counted once; a new casualty after the breather starts a new one.

### The perimeter

When a suspect of at least `Perimeter.Min_Level` (3) stars is out of sight and a search opens, up to `Perimeter.Posts` (2)
cops (Marksmen and Defenders first; the last free cop is never posted) walk to **posts** on a ring around the search
zone, hold within `Leash_Radius` (4 blocks) and watch him. The ring radius is the smaller of the zone radius and 0.8 x
`Sight_Range` (40), so the posts can see the middle of the zone, and each post keeps `Lane_Length` (16) blocks of clear
lane toward the centre. The perimeter ends when a post sights him ("Eyes on suspect near the docks, moving north-east."),
when he is seen by anyone (the cops pursue again), when the search ends, or after `Max_Seconds` (60). It posts once per
search; a new sighting re-arms it. A posted cop that the suspect attacks drops its post and fights.

### The hand-off

When the suspect outruns the cops that chased him (the pursuers give up and walk home) the squad leader radios his
heading ("Lost him heading north-east. Units ahead, pick him up.") and the **next units appear near him, toward where
they are sent**: for `Handoff.Bias_Seconds` (10) new units spawn around the point `Spawn_Between` (0.5, midway) of the
way from where he really is to the spot they head for, held within `Spawn.Max_Distance` of him and never in his view
(0.21.1); when no hidden spot fits there they spawn within `Cone_Degrees` (60) of the heading as before. They head where the squad saw
him going: `Lead_Blocks` (24) past his last-known spot along that heading (short of a wall, on dry ground there; over water or lava, a seagrass or kelp bed, a waterlogged block, or into unloaded chunks, they search the last-known spot), and
search there once they arrive. Neither the heading nor that spot is his live position (0.21.1). A second hand-off with
no news of him since leads from the same last-known spot again, never on from the first lead. The first unit gives the squad that spot once, and not at all if
a cop has spotted him since. The heading is read over the last `Heading_Seconds` (2) the squad knew of his movement.
The hand-off fires when the chase leashed out even if the walker that gave up was already taken off the map while a
perimeter post still held the chase, as long as that was within `Bias_Seconds` of the chase falling away, or he has
since run more than `Pursuit.Max_Distance` past a post while posts alone held the chase (a cop that chased him on for
longer than `Bias_Seconds` after that walker went ends this); a post killed or called off is no lost chase, and
a cuff never is (0.21.1). A unit sent ahead still gives up once it is `Pursuit.Max_Distance` from him, so it does not
reach a lead farther than that from him. There is no hand-off on the post-escape search: he has no stars, so
nobody radios units ahead of him. `/glw wanted clear` on a player at zero stars ends his post-escape search: the cops
say "Suspect cleared" and walk home. After "Suspect cleared" the squad says nothing more, not even an order it was
about to give.

### Hideouts and the cold trail

Two things change how fast the "nobody has seen you" clock runs (`wanted.yml` `Wanted.Evasion`, capped together with
the zone speed by `Max_Speed`, 4.0):

- **Hideout** (`Hideout.Speed`, 2.0): searching **inside a hideout** that is not the one he was last seen in. A hideout is
  a turf owned by a gang (open to that gang's members only), a gang waypoint (radius 8 blocks when the waypoint's own
  radius is 0, at most 64) or an admin-placed `hideout` region (open to everyone). A rival gang's hideout does not count.
- **Cold trail** (`Quiet_Speed`): the longer he stays quiet (no crime, no new star, no cop sighting, offline time
  never counts) the faster the clock runs, `Per_Minute` (0.25) for every full quiet minute up to `Max` (2.0). After
  `Backup_Skip_Seconds` (60) of quiet the next backup wave is skipped and the squad radios "Units returning to patrol."

### Bribe stars

An admin can place **pickup points** (wand mode `pickup`). Each holds a floating `NETHER_STAR` (`Wanted.Bribe_Stars.Item`).
A wanted player who stands within `Pickup_Radius` (1.5 blocks) while **no cop has seen him recently** takes it: he
loses `Stars` (1) and the item returns `Respawn_Seconds` (300) later. With a cop watching he gets "Not with a cop
watching." and the star stays. Taking one counts as a crooked contact (cause `CONTACT`); see
[Wanted & Bounty](./wanted-bounty.md) for the phone and the sign, which follow the same unseen rule.

### The setup wand

`/glw cop setup wand` gives admins the **setup wand** (`Setup.Wand.Item`, `BLAZE_ROD` unless changed in
`copsncrooks/setup.yml`): left click sets pos1, right click pos2, and a particle outline of the selection is shown to
the admin holding it. `mode` chooses what `save <name>` stores:

| Mode | Stores | Uses |
|---|---|---|
| `station` | a police station at pos1 (and assigns the cop spawners within `Station_Radius`) | pos1 |
| `district` | a named district: the place name the radio speaks ("the Docks") | pos1 + pos2 cuboid |
| `hideout` | a hideout region, open to everyone | cuboid |
| `restricted` | a restricted-area region (tag `restricted`; stored for later releases, no behaviour in 0.16) | cuboid |
| `breaker` | a breaker structure region plus a trigger point where you stand (stored for later releases, no behaviour in 0.16) | cuboid |
| `pickup` | a bribe-star pickup point | pos1 |

Regions are cuboids bounded in height as well as width, so pick pos2 at the right height. A station name must be
unique (a duplicate saves nothing). The commands are listed under Commands below; the wand and every sub-command need the
`gangland.command.cop.setup` permission.

### Districts and place names

A district is a named region (`district` tag). The radio uses it everywhere: "wanted in the Docks", "Lost visual near the
Docks", "Eyes on suspect near the Docks". Any module can publish places: a named turf, an admin region or a gang hideout waypoint all
answer to `PlaceNames` (see [the api guide](../gangland-api.md)). The smallest region at a spot wins. With no named
region the radio says "the area" (`Unknown_Place`).

---

## Spawner System

Cops spawn from **spawner locations** you place in the world. When the system needs to spawn cops for a wanted player,
it looks for the nearest spawner within 80 blocks and spawns from there.

If no configured spawner is nearby, it falls back through a series of phases:

1. **Phase 1** — Attempts to find a valid location in a ring approximately 30 blocks behind the player.
2. **Phase 2** — Shrinks the search radius progressively until a valid spot is found.
3. **Global fallback** — Spawns at any valid location if all else fails.

Each spawner candidate is validated: the location must have at least two open sides and solid ground beneath it, and
must not be indoors in a way that would trap the NPC.

Since 0.16.0 spawners also **belong to stations** (`Cops.Dispatch.Station_Radius`): a station's units spawn at its own
spawners first, out of sight of the suspect. See "Where the Police Come From" above. A spawner or jail you placed in a world
that was not loaded yet when Gangland started keeps its id (older versions could hand that id to a new row and overwrite
the unloaded world's row).

---

## Commands

All commands require appropriate permissions.

Usage lines show short placeholders (`<action>`, `<mode>`); tab completion lists the choices. A bare `/glw cop setup`, `cop spawner` or `cop item` answers `Missing Arguments` with its usage (0.21.3).

### Spawner Management

| Command                          | Description                                                 |
|----------------------------------|-------------------------------------------------------------|
| `/glw cop spawner set`           | Places a cop spawner at your current location.              |
| `/glw cop spawner remove <id>`   | Removes the spawner with the given ID.                      |
| `/glw cop spawner list`          | Lists all configured spawners with their IDs and locations. |
| `/glw cop spawner info <id>`     | Shows details about a specific spawner.                     |
| `/glw cop spawner teleport <id>` | Teleports you to a spawner's location.                      |

### Setup (0.16.0)

Needs `gangland.command.cop.setup`. Kinds for `list`, `remove` and `tp` are `station`, `region` and `point`.

| Command                                    | Description                                                                              |
|--------------------------------------------|------------------------------------------------------------------------------------------|
| `/glw cop setup wand`                      | Gives you the setup wand: left click = pos1, right click = pos2.                         |
| `/glw cop setup mode <mode>`               | `station`, `district`, `hideout`, `pickup`, `restricted` or `breaker`: what `save` stores. |
| `/glw cop setup save <name...>`            | Stores the selection under a name according to the mode.                                 |
| `/glw cop setup list [kind]`               | One row per placed item: kind, id and name, with a clickable `tp`. A player sees the world and coordinates in the hover; the console gets them as text.                                     |
| `/glw cop setup remove <kind> <id>`        | Removes a row; removing a station frees its spawners.                                    |
| `/glw cop setup quickstart <name>`         | Creates a jail where you stand, a station named `<name>` at that spot, and links them in one step. Refuses with one line, creating nothing, when a jail is within 5 blocks, the name is taken, or no name is given. A station's link names the jail its transport serves; booking takes the nearest jail with a free cell. |
| `/glw jail setexit <id>`                   | Sets the jail's exit. For a linked station that has no spawner yet, places two cop spawners beside the exit (never inside a cell volume). |
| `/glw cop setup tp <kind> <id>`            | Teleports you to a station, a point, or the centre of a region.                          |
| `/glw cop setup link <stationId> <jailId\|none>` | Sets the jail this station's transport takes prisoners to, or `none`. Booking still takes the nearest jail with a free cell. |

### Items (0.20.0)

| Command | Description |
|---|---|
| `/glw cop item <police_scanner\|scanner_map> [player]` | Gives a Police Scanner or a Scanner Map to yourself or the named online player. Permission `gangland.cop.item` (operators by default). Console needs the player name. |

### Active Cops

| Command         | Description                          |
|-----------------|--------------------------------------|
| `/glw cop list` | Lists all currently active cop NPCs. Each cop is named with the fixed default format (`Officer Medic Bob #1592`), not your `Speaker_Name` or `Cops.Names.Format`. |

---

## Configuration

Cop behavior lives in `cops.yml`: tier definitions, AI tuning and, since 0.15.1, the cop count scaling, behaviour,
spawn, pursuit, return and navigation knobs that used to be in `settings.yml` (same `Cops.*` paths; navigation is
`Cops.Navigation`, a copy of `settings.yml` `NPC_Navigation`, and the guarding radius is `Cops.Behaviour.Guard_Radius`,
formerly `Detainment.Transit.Guard_Radius`). The jail, bail, bribe and sentence knobs moved to `detainment.yml` and
`Wanted.Kill_Combo` to `wanted.yml`. For one release a value still tuned in `settings.yml` is used, with a console
warning naming the new file, while the module file holds the shipped default; copy it over and delete it from
`settings.yml`.

The module's own files (`cops.yml`, `cop_roles.yml`, `cop_radio_messages(_es).yml`, `wanted.yml`,
`wanted_messages.yml`, `detainment.yml`) live in `plugins/Gangland_Warfare/copsncrooks/`. Older versions kept them in `npc/`; on the
first boot after the update each one is moved from `npc/` to `copsncrooks/` with its values intact. If a file exists in
both folders, the `copsncrooks/` one is used and the `npc/` copy is left alone with a console warning.

The 0.16.0 blocks (`Cops.Dispatch`, `Breather`, `Handoff`, `Perimeter` in `cops.yml`; `Wanted.Evasion.Hideout`,
`Quiet_Speed`, `Max_Speed` and `Wanted.Bribe_Stars` in `wanted.yml`; `setup.yml`) are listed with every default in the
[Configuration Reference](../developer/configuration.md). A server that keeps its old files reads the shipped defaults for
every key it lacks; see the [0.16.0 migration guide](../migration-0.16.0.md).

---

### Tier Configuration (`cops.yml`)

Tiers are numbered `1` through `5` under `Cops.Tiers`. Each tier defines the stats and equipment for that cop rank.

```yaml
Cops:
   Tiers:
      1:
         Display_Name: "&9Officer"   # The %rank% in Cops.Names.Format (supports & color codes)
         Health: 20.0                # Max health points
         Damage: 2.0                 # Melee damage per attack
         Speed: 1.0                  # Movement speed multiplier (1.0 = normal player speed)
         Cuff_Radius: 3.0            # Blocks from target at which this tier can attempt a cuff
         Can_Use_Weapons: false      # Whether this tier fires Gangland ranged weapons
         Skip_Cuffing: false         # If true, skips cuffing entirely and goes straight to lethal combat
         Difficulty: EASY            # EASY / NORMAL / HARD / DEADLY: aim error, reaction time, fire rate, melee hit chance
         Fire_Rate_Multiplier: 0.1   # Gun cadence as a fraction of the weapon's own fire rate (0.1 = the 0.11 cadence)
         Tactics:                    # Overrides Cops.Tactics key by key for this tier
            Formation_Arc: 200.0
         Weapon_Pool: # Items the cop can carry. One is selected randomly on spawn.
            - "WOODEN_SWORD"          # Vanilla Bukkit material name
            - "weapon:rifle"          # Custom Gangland weapon — prefix with "weapon:" then the weapon name
         Helmet: ""                  # Vanilla armor material for the helmet slot (empty = none)
         Chestplate: ""              # Vanilla armor material for the chestplate slot
         Leggings: ""                # Vanilla armor material for the leggings slot
         Boots: ""                   # Vanilla armor material for the boots slot
```

`Fire_Rate_Multiplier` defaults to `1 / Cops.Behaviour.AI_Tick_Rate`, which keeps the 0.11 cadence. A vanilla
`BOW`/`CROSSBOW` counts from a 15-tick base, so at `0.1` it fires every 150 ticks before `Difficulty`. See
[Migrating to 0.12.0](../migration-0.12.0.md), section 5.

`Weapon_Pool` accepts two formats:

- Plain vanilla material (e.g., `IRON_SWORD`, `CROSSBOW`) — gives the NPC that vanilla item.
- `weapon:<name>` (e.g., `weapon:rifle`) — gives the NPC a configured Gangland weapon from the `weapon/` folder.

---

### Tactics, Melee, Radio, Backup, Retreat and Stuck (`cops.yml`)

```yaml
Cops:
   Melee:
      Reach: 3.0                   # A swing lands only within this many blocks
      Approach: 2.0                # Melee cops surround here (capped at Cuff_Radius - 0.5); full damage inside it
      Damage_Spread: 0.15          # Damage varies by up to +/-15%
      Edge_Damage: 0.7             # Fraction of full damage at the edge of Reach
   Tactics:                        # Defaults for every tier; a tier's own Tactics block overrides key by key
      Enabled: true                # false = 0.11 positioning only (freeze in band); radio/backup/retreat stay on
      Formation_Arc: 270.0         # Degrees the shooters spread over (melee tiers always surround)
      Strafe_Degrees: 15.0         # Side-step per reposition
      Reposition_Ticks: 60         # Server ticks between repositions (+/-25%)
      Moving_Aim_Error: 0.10       # Extra aim error while walking
   Radio:
      Enabled: true                # false silences chat; responders and backup still work
      Range: 32.0                  # Who hears a line, and how far other cops hear a call
      Target_Range: 64.0           # How far the hunted player hears their pursuers
      Squad_Gap_Ticks: 30          # Gap between two lines of one squad (priority lines and acks skip it)
      Player_Gap_Ticks: 20         # Gap between two low-priority lines reaching one player
      Ack_Delay_Ticks: 25          # Delay before an ordered cop answers
      Responder_Max: 2             # Nearby cops pulled in per call (0 = none)
      # Priority (line kinds that skip the gaps), Cooldown_Ticks (per-kind repeat cooldown; 0.15.0 adds Regroup 1200,
      # Regroup_Push 1200 and Shots_Fired 60) and Sound: see the file
   Backup:
      Enabled: true
      Extra_Cops: 1                # On top of the wanted-level count, capped by Max_Per_Player
      Duration_Ticks: 600          # 30 s; afterwards the surplus cops that aren't fighting walk home
      Cooldown_Ticks: 1200         # 60 s between requests from one group
   Check_In:                       # 0.21.2; every key falls back to the value shown
      Enable: true                 # false = a dead cop's squad radios at once (needs Kill_Cop in Witnesses.Crimes too)
      Check_In_Seconds: 10         # a cop on patrol checks in this often; Radio_Check this long after his last one
      Silent_Seconds: 20           # Officer_Missing this long after his last check-in
      Scene_Radius: 32.0           # the killer seen by any cop this close to the scene: the kill counts
      Scene_Seconds: 60            # the scene stays open this long, then goes cold (no stars)
      Spawn_Grace_Seconds: 3       # a cop spawned this recently neither counts the kill nor finds the scene; 0 = off
      Pursuit_Presumed: true       # his squad hunted the killer: the kill counts at Officer_Missing
      Show_Timer: true             # the killer's action bar counts down to Officer_Missing
   Regroup:                        # 0.15.0; every key falls back to the value shown
      Enabled: true
      Casualties: 2                # Cops lost inside Window_Seconds that trigger a pull-back
      Window_Seconds: 20
      Fall_Back_Seconds: 15        # Longest stay in cover before the squad pushes anyway
      Cooldown_Seconds: 60         # One regroup per squad per this long
      Arrival_Radius: 24.0         # Push once the whole squad, backup included, is this close
   Shot_Noise:                     # 0.15.0
      Enabled: true
      Radius:                      # Blocks a cop hears a shot, by weapon type; 0 or unlisted = silent
         GUN: 48
         THROWABLE: 16
         MELEE: 0
   Retreat:
      Enabled: true
      Health_Fraction: 0.3         # Retreat at or below 30% health
      Radius: 12.0                 # Blocks searched for cover the player can't see
   Stuck:                          # Optional block (0.13.0); every key falls back to the value shown
      Enabled: true                # false = a cop that finds no way to the player stays where it is
      Recycle_Seconds: 12          # A cop stranded this long, out of the player's sight, is replaced
      Avoid_Spawner_Seconds: 60    # Its spawner is skipped for replacements this long (0 = never)
```

A stranded cop is not replaced while the player is looking at it (in front of him, clear line, within
`Cops.Spawn.Visibility_Check_Distance`, never less than 24 blocks), while another player faces it, or while it is within
melee reach on his level with nothing in between. Once it has been stranded for twice `Recycle_Seconds`, a view only
keeps it within 24 blocks, the player's own and every other player's alike. With its spawner skipped, the replacement comes from the next spawner within `Spawner_Max_Y_Diff`, or from
the ring around the player at his level (for a player indoors, the street outside counts too). The wanted-level cop
count and `Max_Per_Player` still cap the total. A recycle tells the squad nothing new (0.21.1): the replacements search
around the squad's last-known spot on its widening circle, and the evasion countdown keeps running, so a player who
slipped away unseen from a spot the stranded cops could not reach gets away instead of being found by magic.

---

### Roles and Squad_Composition (`copsncrooks/cop_roles.yml`, 0.13.0)

Every key is optional; an entry under `Roles` is read key by key over the built-in role of the same name (a new name
starts from a plain role). The shipped file lists the whole catalogue with a comment per key. A bad value (an unknown
material, a colour that is not `#RRGGBB` or `R, G, B`, a number out of range) is reported at startup and the built-in
value kept.

```yaml
Roles_Enabled: true
Roles:
   Medic:
      Display:
         Name: "Medic"               # the word, also used by radio lines
         Color: "&c"
         Symbol: "✚"                 # "" = none
      Fan_Placement: CENTER          # ANY, CENTER or FLANK
      Ranged_Min_Distance: 8.0       # the role's own firing band, clamped under the gun's Projectile Distance
      Ranged_Max_Distance: 12.0
      Health_Multiplier: 1.0
      Leader_Priority: 0             # the highest live priority speaks for the squad
      Strafe_Degrees: 15.0           # replaces the tier's Tactics.Strafe_Degrees
      Fire_Rate_Scale: 1.0           # multiplies the tier's Fire_Rate_Multiplier
      Difficulty_Bonus: 0            # steps above the tier's Difficulty
      Block_Fraction: 0.0            # damage taken off a hit from inside the front cone (the Defender: 0.5)
      Block_Cone_Degrees: 60.0
      Medic: true                    # treats hurt squad mates
      Commander: false               # its death: Commander_Down, the squad falls back for 5 s
      Retreat:
         Health_Fraction: 0.5        # read over cops.yml Cops.Retreat
      Weapon_Pool:                   # weapon:<Bartizan weapon>; other entries are vanilla items held without Bartizan
         - "weapon:pistol"
      Gear:                          # Helmet, Chestplate, Leggings, Boots, Off_Hand
         Helmet:
            Material: LEATHER_HELMET
            Leather_Color: "#B02E26" # or "176, 46, 38"
            Glow: false
         Off_Hand: GOLDEN_APPLE      # a plain material name works too; "" empties the slot
      Tiers:                         # by level number or the tier's Display_Name without colours (Military)
         5:
            Weapon_Pool:
               - "weapon:mp5"
               - "weapon:steyr_aug"
            Gear:
               Chestplate: NETHERITE_CHESTPLATE
Squad_Composition:
   3:
      - "Commander"
      - "Pointman"
      - "Defender"
      - "Marksman"
      - "Assault"
```

Which gear a cop wears, slot by slot, and which weapon pool it draws from:

1. the role's entry for the cop's tier (`Roles.<Name>.Tiers.<tier>`),
2. else the role's own `Gear` / `Weapon_Pool`,
3. else the tier's own `Wearables` / `Weapon_Pool` from `cops.yml`.

On a melee tier step 2's `Weapon_Pool` is skipped (the cop keeps its melee weapon). A role pool with no vanilla item
keeps the tier's vanilla items, which the cop holds when no Bartizan weapon resolves (Bartizan missing, unknown name).

### AI Settings (`cops.yml` → `Cops.Behaviour`)

```yaml
Cops:
   Behaviour:
      Max_Per_Player: 8             # Hard cap on active cop NPCs per wanted player at any time
      AI_Tick_Rate: 10              # Ticks between each AI decision cycle. Lower = faster reactions, more CPU.
      Spawn_Check_Rate: 40          # Ticks between checks that decide whether to spawn more cops
      Cuff_Radius: 3.0              # Default cuff radius in blocks (individual tiers override this)
      Max_Cuff_Attempts: 3          # Cuffs the player may break out of (across the group) before the group fights
      Cuff_Cooldown_Ticks: 100      # Ticks between consecutive cuffing attempts
      Alert_Range: 40.0             # Sight range: a cop sees a wanted player this close with line of sight; shared by the squad
      Combat_Range: 4.0             # Distance at which a melee cop starts a swing (ranged cops fire within Alert_Range)
      Attack_Cooldown_Ticks: 20     # Server ticks between melee swings
      Guard_Radius: 5.0             # Blocks the guarding cop stays within the cuffed player (was Detainment.Transit)
```

---

### Spawn Settings (`cops.yml` → `Cops.Spawn`)

```yaml
Cops:
   Spawn:
      Min_Distance: 10.0            # Minimum spawn distance from the player (blocks)
      Max_Distance: 50.0            # Maximum spawn distance from the player (blocks)
      Phase1_Min_Distance: 30.0     # Target ring radius for Phase 1 (preferred, behind-player) spawn attempts
      Radius_Shrink_Step: 5.0       # How much the ring radius shrinks per Phase 2 iteration
      Vertical_Search_Range: 10     # Blocks searched above and below the player's Y to find valid ground
      Y_Offset: 0                   # Vertical offset from the player's Y when searching (0 = same level)
      Min_Open_Sides: 2             # Minimum open horizontal sides required at a spawn position
      Spawner_Preference_Radius: 80.0  # Blocks within which a placed cop spawner is preferred over a random position
      Visibility_Check_Distance: 48.0  # Distance within which nearby players trigger despawn visibility checks
      Phase1_Attempts: 20           # Number of spawn attempts in Phase 1 (preferred ring)
      Phase2_Attempts: 15           # Number of attempts per shrink step in Phase 2
```

---

### Navigation Settings (`cops.yml` → `Cops.Navigation`)

```yaml
Cops:
   Navigation:
      Stuck_Check_Interval: 5       # AI ticks between movement-progress samples for stuck detection
      Max_Stuck_Checks: 3           # Consecutive stuck samples before the cop retries pathfinding
      Max_Hopeless_Stuck_Checks: 6  # Consecutive stuck samples before navigation is considered permanently failed
      Hopeless_Close_Threshold: 8.0 # If the target is within this many blocks, a hopeless cop still tries to navigate directly
      Min_Progress_Distance: 0.75   # Minimum blocks moved between samples to count as progress (not stuck)
      Ranged_Min_Distance: 7.0      # Ranged cops hold their firing position when target is closer than this
      Ranged_Max_Distance: 12.0     # Ranged cops hold position when target is farther than this
```

`Recalculation_Ticks` (10) and `Min_Repath_After_Loss_Ticks` (2) live in the same `Cops.Navigation` block; the old `settings.yml` `NPC_Navigation` values are honoured for one release.

---

### Pursuit Settings (`cops.yml` → `Cops.Pursuit`)

```yaml
Cops:
   Pursuit:
      Max_Distance: 80.0            # A pursuing cop farther than this from the player (blocks) is rotated out and replaced
      Max_Ticks: 120                # AI ticks a cop may stay stuck while no squad member sees the player (120 ≈ 60 s)
```

---

### Return Settings (`cops.yml` → `Cops.Return`)

```yaml
Cops:
   Return:
      Max_Ticks: 600                # AI ticks before a cop with no target is force-despawned (600 ≈ 30 s)
      Station_Arrival_Distance: 3.0 # Blocks from the spawn station at which the cop considers itself arrived and despawns
      Watched_Cap_Seconds: 60       # 0.21.1: past Max_Ticks a player within 24 blocks keeps it this long at most (0 = no cap)
```

---

### Cop Count Scaling (`cops.yml` → `Cops.Count`)

```yaml
Cops:
   Count:
      Formula_Enabled: false        # If true, evaluates the Formula string instead of the linear calculation
      Formula: "base + (level - 1) * perLevel"
      # Custom expression when Formula_Enabled is true.
      # Available variables: level, base, perLevel, max
      Base: 2                       # Cops spawned at 1 wanted star (also the 'base' variable in the formula)
      Per_Level: 1                  # Additional cops per additional wanted star (also 'perLevel' in the formula)
      Max: 8                        # Hard cap — result is always clamped to this value

```

---

## Known Limits (0.16.0)

These are accepted for 0.16 and are the next cards, not bugs to report:

- **Dying resets all stars.** A death clears the wanted level, which also ends a chase the cops were winning.
- **Hospital camping.** After the 5 second hospital respawn shield a player can wait at his hospital; nothing keeps cops
  there yet.
- **Vehicles and pearls outrun posts.** Perimeter posts are on foot and fixed; a car, a boat or an ender pearl crosses the
  ring unseen.
- **Waypoint teleports still escape**, under the normal waypoint rules (cost, timer, cooldown).
- **A logout no longer escapes.** The chase is restored on rejoin (the pending units wait out `Rejoin_Grace_Seconds`).
- **Spawn distances need a restart.** After `/glw reload` the `Cops.Spawn` distances and attempts keep their boot values for
  the out-of-sight search until the server restarts; everything else reloads at once.
- **Breaker regions do nothing yet.** They are stored for a later release. Restricted regions drive trespass from 0.20.0
  (see [wanted-bounty.md](./wanted-bounty.md), Trespass).

---

## Patrols, warnings and pull-overs (0.20.0)

Beat cops walk the streets between calls. They are groupless: each one belongs to a station, not a squad, so
they are not dispatched as a squad and they fight back like any other cop (`Assault_Cop` and `Kill_Cop` apply).

- **Beats at stations.** Each station keeps `Cops.Patrol.Cops_Per_Station` patrol cops (default 2). A player within
  `Cops.Patrol.Activation_Radius` (64 blocks) wakes a station's patrol. Patrol cops walk up to
  `Cops.Patrol.Beat_Radius` (24 blocks) from the station, pausing `Pause_Seconds_Min` to `Pause_Seconds_Max` at each
  beat point. Beat cops despawn only when nobody is within `Despawn_Radius` (96 blocks) for `Despawn_After_Seconds`
  in a row; a player inside the radius keeps them.
  Tier comes from `Cops.Patrol.Tier` (1 = Officer). A station that loses a beat cop waits `Cops.Patrol.Respawn_Seconds`
  (30) before a replacement walks out (0.21.1). A beat cop never spawns at a station spot a player within
  `max(24, Visibility_Check_Distance)` is looking at with a clear line (owner ruling R6, 0.21.2). Once it is due (at
  once for the first ones, `Respawn_Seconds` after a loss) a watched station's cop spawns instead at a nearby spot no
  player has in view, within `max(24, Visibility_Check_Distance)` of the station (a ring spot behind a wall, as the squad units use, else
  on open ground a ring spot outside every player's view cone, behind the nearest player first)
  and walks to the station, where his beat begins; a replacement owed to an `Officer_Missing` walks to that spot
  first. No such spot this second (players looking every way, or no ground): the next second tries again (owner ruling T-606, 0.21.2 R3). Debug:
  `PATROL station=<name> held=watched` (no spot this second), `PATROL station=<name> spawn=offsite at=x,y,z`.
- **Sighting a wanted player.** With `Cops.Patrol.Report_Wanted: true` a patrol cop who sees a wanted player reports
  that player's position to the squad already hunting them and opens no new call. The radio line for that report is
  `Patrol_Sighting`.
- **Brandish warning** (`Cops.Warning`). A cop within `Range` (12 blocks) of a player holding a weapon tells the player
  to put it away (`Wanted_Messages` `Patrol.Put_Away`, time left `%seconds%`). Complying in time sends `Patrol.Complied`;
  the same player is warned again only after `Repeat_Seconds` (30), counted from the verdict of the last warning since
  0.21.1 and shared by every beat cop. A warning the player ignores (still holding the weapon, still in view when time
  is up) sends `Patrol.Ignored` naming the cause and commits `Brandish_Near_Cop` as seen by a cop, which gives the first
  star at once on the shipped heat (67 x 1.5; an older `wanted.yml` keeps its lower value, see `migration-0.21.1.md`). Time up with the cop out of view sends `Patrol.Lost_Sight` and costs nothing. Only beat
  cops on patrol warn, a wanted player is reported instead, and darkness, dim light and sneaking shrink `Range` (`Cops.Sight`).
  Cops never attack from the warning state. The star title shows the star row only (`Wanted.Hud.Title.Gain.Subtitle`
  `%stars%`); the cause card goes to chat.
- **Pull-over** (`Cops.Pull_Over`). A cop within `Range` (24 blocks) signals a driver whose speed is above
  `Speed_Limit` (12 blocks per second) to stop (`Patrol.Pull_Over`). The driver has `Comply_Seconds` (6) to slow below
  `Stop_Speed` (1.0) and hold it for `Stop_Hold_Seconds` (2). A completed stop charges `Ticket_Amount` (150.0) from the
  wallet only (`Patrol.Ticket`); the same driver is not pulled over again for `Repeat_Seconds` (120).
- **Evading_Police.** A driver who runs from a traffic stop gets `Patrol.Fled` and the `Evading_Police` wanted reason
  (`wanted.yml`, 100 points) is published.
- **Turn it off.** Warnings and pull-overs both need beat cops, so `Cops.Patrol.Enable: false` turns them off too and
  cops then only answer calls. There is no separate patrol switch for them; `Cops.Warning.Enable` and
  `Cops.Pull_Over.Enable` only turn each one off on its own.

## Masks, outfits and disguises (0.20.0, reworked in 0.21.5, difficulty in 0.21.6)

The cops know you by the description on the radio. Every reported crime stores a suspect description: your headwear, chest,
legs, boots, the weapon in your hand, and what you travel in. The squad leader radios it
(`Suspect_Description`, and `Caller_911` for the call that starts the chase), and the words come from `wanted_messages.yml`
(`Suspect.*`).

- **What the description says.** Each worn piece is named: the Bartizan item key first (`police vest`, not "iron
  chestplate"), then `<dye> jacket` for a dyed leather tunic or `<dye> leather <piece>`, then the material. Armour display
  names are ignored, so renaming an item cannot fake a change. Example: `masked in a carved pumpkin, wearing red jacket,
  armed with AK-47, on foot`. A suspect with nothing on is `in plain clothes`. A weapon is named only when it is one (a
  Bartizan weapon by its clean name, or a held sword, axe, bow, crossbow or trident); a cobblestone in the hand is not.
- **The vehicle (0.24.0).** A car of `items/cars.yml` is named by its `Color_Name` and `Display_Name`: `in a red Sports
  Car`. The color is left out when the type has none or the name already says it as a word of its own (`in a Black Sports
  Car`; an `Armored Van` that is red is still `in a red Armored Van`). A horse, donkey or mule is `on a horse`, anything else `in a vehicle`, and without one you are `on foot`. The words are
  `Suspect.In_Named_Car`, `On_Horse`, `In_Vehicle` and `On_Foot`. Without the gadget module every vehicle, a horse too, is
  `in a car` (`Suspect.In_Car`), as before.
- **Swapping cars (0.24.0).** The vehicle is one piece of the description. It counts as changed when you go from one of on
  foot, car, horse and other vehicle to another, or into a car of another type or color. Two cars of the same type and
  color are the same to the cops. Like your clothes it is learned while a cop who knows you sees you, so a swap in sight is
  seen and a swap out of sight is one changed piece.
- **Masks.** A mask item in `Cops.Disguise.Mask_Items` (or a Bartizan wearable in `Mask_Wearables`) makes the line
  `masked in a <mask>`. A mask counts as one head change.
- **The rule, as a player hears it.** The cops remember you. Your stars set how long: 3, 5, 10 or 20 seconds. No cop
  hunting you may have a clear line to you for that long, and no other cop may have you within 12 blocks. If one sees you
  before it runs out, they saw the change. When the chat says the cops lost you, it also says how many of head, chest,
  legs, boots and vehicle must differ. After that, a cop who sees you walks past. Fight a cop in sight of any
  of them and you are known again.
- **Changing clothes (0.21.6).** Out of every cop's sight for `Memory_Seconds`, change at least `Changes_Needed` +
  `Extra_Changes` of: headwear, chest, legs, boots, vehicle. Stripping counts as changing: an emptied slot is a
  difference. The cops then no longer know you: they do not acquire you, pursue you, cuff you or **fire** on you, and
  perimeter posts, the Marksman and standoff posts do not see you either. The weapon is described, so drawing one in view
  makes the cops radio the new look (at most once per `Suspect_Description` cooldown, 1200 ticks), but it never counts as
  a change. A total above 5 means clothes alone never fool the cops of that difficulty.
- **How hard, by stars.** The row is the `Difficulty` of the tier for your current stars (`Cops.Tiers`), not of the cop who
  sees you; a role's `Difficulty_Bonus` does not count. Memory and pieces both follow your stars as they change. The
  shipped scale (`Cops.Disguise.By_Difficulty`, YAML only):

  | Stars (shipped) | Difficulty | `Memory_Seconds` | Pieces (`Changes_Needed` 2 + `Extra_Changes`) |
  |---|---|---|---|
  | 1-2 | EASY | 3 | 2 |
  | 3 | NORMAL | 5 | 2 |
  | 4 | HARD | 10 | 3 |
  | 5 | DEADLY | 20 | 4 |

  The memory and piece numbers are reasoned tuning, not measured in a long play session. On foot, the top rows may only be
  reachable by car: the tier `Speed` multiples put the cops at about 4.3 to 6.0 blocks per second against a 5.6 sprint,
  and new cops spawn on a ring 10 to 50 blocks out. That is for the owner's playtest to settle (the DIS-ESCAPE-3/4/5
  acceptance rows); the numbers change in YAML only.
- **Who counts as the cops' eyes.** Evaluated each AI tick, for every live squad cop and every beat cop; a cop walking home
  (`RETURNING`) never counts.
  - A cop **hunting you** counts to `Alert_Range` (40). While the cops know you, the bare line is enough: darkness,
    crowds and sneaking only stop a **first** pick-up, they no longer shake a cop with a clear line. While the cops
    know you, such a cop also **looks through glass, iron bars and fences** to the same range: the plain line stops at
    glass and bars (measured live), so a cop at a window would otherwise be blind. A wall, a closed door or leaves hide
    you however close the cop stands. A first pick-up still needs the plain line. A Marksman on overwatch counts to the larger of `Alert_Range` and his `Sight_Range`.
  - **Any other** live cop (a beat cop, another player's squad) counts as a patrol does: `Patrol.Warning.Range` (12) with
    the sight factors on. A beat cop inside it already reports you to the squad, so the boss bar and the memory agree.
  - There is no view cone, so a cop facing away counts.
- **Fire gate (0.21.6).** A cop holds fire on a player the filters refuse, in `PURSUING` and in `COMBAT`, and keeps walking
  the search. So "The cops don't recognise you" is true at 3 stars and up too. Vanilla entity targets are still fired on.
  **Hitting a cop** in sight of that cop or any cop gives you away at once: a police outfit is blown (hunted or not, so a
  0-star attacker in the outfit is fired back on), and if you are hunted you are known in what you wear, so a hit and a
  duck behind a wall still pays. Within `Witness_Floor` (6) the cop you hit knows who did it with no line at all, so a shot
  past a slab or a grenade over a wall from that close counts too. A hit from farther off, out of every cop's sight,
  changes nothing by itself. A beat cop you have fooled walks past and goes back on its beat; one you hit also goes back
  when the cops stop hunting you (the search gives up, the squad ends, your stars are cleared).
- **A cop's own report starts the memory.** When a cop reports a crime, the memory starts at the landing, so a swap in front
  of the reporting cop is seen. A report from a civilian or the 911 call does not start it: nobody with a badge saw the
  change, so a swap during it still pays.
- **The look from the crime.** A crime someone reports through the witness gate (a 911 call, a cop report) records the look
  you had at the moment of the crime, not when the report lands 3 or 8 seconds later. Pulling on a mask during the call
  does not hide the crime, and taking it off before the report lands does not either. A look a cop learned by seeing you
  after the crime stands: the report does not rewind it.
- **The police outfit.** Wearing `Police_Outfit` (`police_helmet` and `police_vest`) at `Outfit_Max_Level` (2) stars or
  fewer fools every cop, including posts, from the first tick (a freshly dispatched squad that never watched you put it
  on is fooled at once). It is blown for the rest of the chase, including the post-escape search, when you commit a crime
  in it, hit a cop in it in sight, or a cop sees you put it on. **A blown outfit never fools**: it is known whatever else
  changed. Taking a piece off and on again does not reset it. It clears when a chase ends (chase end or the search giving
  up), never at a quit. A crime committed while nobody hunts you clears a blow left from before (a hit at 0 stars, a chase
  whose stars were cleared while you were offline, or a crime that started no chase), and then blows it again only if
  that crime is committed in the outfit.
- **Escape.** An escape keeps the description through the post-escape search, so searchers and posts walk past a changed
  look instead of re-starring any outfit. It ends the memory, and a search after it reads EASY whatever the chase's peak.
- **Nobody hunts you.** At 0 stars with no search running, the description is neither re-learned nor re-radioed, and a
  stale one no longer filters you: beat cops warn for brandishing whatever you wear.
- **Quitting.** A quit clears the description and any look held for a report that has not landed yet. A report deferred
  to the next join records the look at the join. A relog is no escape: with no description the cops know you at first
  sight.
- **First 911 call.** The first 911 call of a chase names the real description, never "unknown suspect".
- **Night pursuit (0.21.6).** Role cops (Marksman, SWAT and the other squads) keep their tier's `Ignore_Darkness` again at
  4 and 5 stars. It was lost in 0.20.0 when the role overlay rebuilt the tier, so 0.21.6 makes night pursuit at 4 to 5
  stars harder than 0.21.5 was, beyond disguises.

### What you are told

A chat line is sent once per change, while a cop can see you; the Lost line is the one exception, said while no cop does.
While you are recognised, a new look is told when the cops radio it, so the radio's cooldown paces it too. A line set to
`''` in `wanted_messages.yml` (`Disguise.*`) turns off.

| State | Chat |
|---|---|
| Recognised | `The cops recognise you: <description>` |
| Lost (the memory just ran out unseen; said once) | `The cops lost you. They want: <description>. N of head, chest, legs, boots, vehicle must differ.` |
| Not recognised (the memory ran out and enough pieces differ) | `The cops don't recognise you.` |
| Outfit holds (police outfit, 2 stars or fewer, not blown) | `In the police outfit, the cops take you for one of their own.` |
| Outfit blown | the Recognised line, naming the outfit |

The Lost line states what they want, so it holds even if you already changed; N is for your stars at that moment. It is
skipped when no change can help: an outfit worn at its star cap, a blown outfit, or a count above the five compared
pieces. It is not paced: hiding and showing repeatedly can say Lost and Recognised once per memory.

The boss bar is unchanged: IN SIGHT while the cops see you, SEARCHING otherwise; stars drop on the evasion clock as usual.
Known disagreements: at night a hunting cop at 20 blocks has lost you by the sight factors while its bare line keeps the
memory (the bar reads SEARCHING), and a hunting cop behind glass keeps the memory while the bar reads SEARCHING. A breach (4 and more stars, indoors) acts on the squad's last-known spot with no lock-on gate, so an earned
disguise indoors can still draw a stack-up whose flashbang blinds anyone with a line to the door.

Debug lines: `DISGUISE <player> state=<seen|outfit|blown|match|mismatch>`, `SUSPECT <player> desc=<text>`, and since 0.24.0
`SUSPECT_VEHICLE <player> kind=<ON_FOOT|CAR|HORSE|OTHER> type=<car type|-> color=<color name|->` when a cop who sees the player
learns another vehicle, and `DISGUISE_PIECES <player> changed=<none|head,chest,legs,feet,vehicle> needed=<n>` when the pieces
that differ from the description change.

Upgrading from 0.21.5: see [`migration-0.21.6.md`](../migration-0.21.6.md). Earlier: [`migration-0.21.5.md`](../migration-0.21.5.md)
(`Match_Needed` is replaced by `Changes_Needed`).

## Tracker tags (0.20.0)

At `Cops.Tracker.Min_Level` (2) stars, a ranged cop of your squad who sees you riding any vehicle for `Tag_Seconds` (4) in
total tags it. The radio says `Tracker_Tagged`.

- While you ride a tagged vehicle, every `Ping_Seconds` (6) the squad gets a sighting at its position. Your stars stay solid,
  and the action bar shows the tag.
- The tag expires `Expire_Seconds` (150) after tagging. Leaving the car and riding another, untagged one stops the pings.
- Tags are stored on the vehicle, so a tagged car stays tagged across a restart.

Debug line: `TRACKER <player> state=<tagged|ping|expired> vehicle=<entityId>`.

## Police scanner and sirens (0.20.0)

- **Scanner.** A player who carries the Police Scanner (anywhere in the inventory) hears every cop radio line spoken by a
  squad with a member within `Cops.Scanner.Range` (160 blocks). The per-player gap still applies.
- **Sirens.** Every `Cops.Siren.Interval_Seconds` (5), for each wanted player, the nearest pursuing cop of their squad that is
  more than `Min_Distance` (24 blocks) away plays the siren sound at its own position, audible to everyone nearby. It stops
  once that cop is within 24 blocks.
- **Getting one.** Admins give it with `/glw cop item police_scanner [player]`. Shops and traders can list it as
  `copsncrooks:police_scanner`.

Debug line: `SIREN <player> cop=<callsign> dist=<d>`.

## Darkness and crowds hide you (0.20.0)

Cops spot you from a fraction of their alert range, depending on the light at your eyes and the crowd around you.

- Light level 0 to `Dark_Max_Level` (4): cops see you from `Dark_Factor` (0.4) of their range. Levels 5 to `Dim_Max_Level` (8):
  `Dim_Factor` (0.7). Level 9 and above: full range.
- Walking (not sprinting) with nothing in your hand, among `Crowd_Min_Civilians` (3) or more civilians within `Crowd_Radius` (4
  blocks), for `Crowd_Out_Of_Contact_Seconds` (2) after the squad last saw you: `Crowd_Factor` (0.6).
- Sneaking multiplies by `Sneak_Factor` (0.7). The factors multiply and never go below `Min_Factor` (0.25).
- Firing a gun, burning or glowing resets you to full range for `Shot_Reset_Seconds` (5).
- Tiers with `Ignore_Darkness: true` (bundled: SWAT and Military) ignore the light factor. Set it by hand on your own tiers.

Debug line: `SIGHT <player> factor=<f> light=<l> crowd=<c> sneak=<s>` (once per player per 5 s).

## Marksman overwatch (0.20.0)

At `Cops.Overwatch.Min_Level` (4) stars, when the squad loses contact, the Marksman stops chasing and walks to a roof: one of
`Columns` (8) ring columns between `Ring_Min` (10) and `Ring_Max` (20) blocks from the last spot he saw you, at least `Min_Height`
(4) blocks higher, with a clear line to that spot. `Reach_Seconds` (20) limits how long he has to reach the roof.

- From the perch he watches with a `Sight_Range` (48-block) view. Seeing you reports a sighting, so your stars stay solid, and
  radios `Overwatch_Spotted` with your position.
- Overwatch ends when the chase ends, your stars fall below 4, or after `Max_Seconds` (120). He is never handed off or recycled
  while perched. After `Max_Failures` (3) failed perches he gives up.

Debug line: `OVERWATCH <player> state=<perch|spotted|give_up|end> at=<x,y,z>`.

## Scanner map (0.20.0)

Holding the Scanner Map (either hand) shows a live map centred on you: blue markers for your squad's cops, a red circle for the
search zone while you are being searched for, and green markers for admin hideout regions on screen (`Show_Hideouts`). It
refreshes every `Refresh_Ticks` (10).

- It keeps working after a restart and after relog.
- Admins give it with `/glw cop item scanner_map [player]`. Shops can list `copsncrooks:scanner_map`.
- Not shown yet: turf and gang hideouts (the region provider is point based), and the chopper marker.

Debug line: `SCANNER_MAP <player> cops=<n> circle=<true|false> hideouts=<n>` (throttled to 5 s).

## The hot-cash bag (0.20.0)

Cash you pick up while wanted goes into your **bag**, not your wallet. The bag pays out once, when the chase ends: it banks
into your wallet on a getaway, converts at the fence's cut on any other clear, is seized if you are busted, and spills on the
street if you die or quit. The full table of endings is in [wanted-bounty.md](./wanted-bounty.md#the-hot-cash-bag-0200).

- The action bar shows `Bag: $X` while the bag holds money.
- The bag is capped per chase (`Wanted.Bag.Max_Per_Chase`). A full bag refuses the pickup: the cash stays on the ground.
- Cops drop no cash with the bundled settings (`Money.Drop_Sources.COP.Enabled: false`).
- Every key is in [migration-0.20.0.md](../migration-0.20.0.md).

Debug lines: `BAG <player> +<amount> source=<pickup|store> bag=<total>`, `BAG <player> end cause=<CAUSE> outcome=<banked|converted|seized|spilled> bag=<b> paid=<p>`.

## Fence the bag (0.20.0)

`/glw contact fence`, or the "Fence the bag" slot on the phone contacts page, sells the bag for wallet cash minus the fence's cut
(`Wanted.Bag.Fence_Cut`, default 35 percent). Stars are not touched.

- Same gate as the crooked contact: contacts enabled, you are wanted, no cop can see you, and the contacts cooldown is free.
  A successful fence starts the shared cooldown.
- Refused while you are in cuffs, in transit or jailed. An empty bag starts no cooldown.
- Handcuff and jail bribes take from the bag first and charge your wallet only for the rest.

Debug lines: `FENCE <player> bag=<b> paid=<p>`, `FENCE <player> refused reason=<cuffed|empty>`.

## Crew lookout (0.20.0)

A gang mate who is not wanted and hears a police line about you passes it on. You get the line once, prefixed `[Lookout <name>]`,
even when you are out of radio range.

- No relay when the mate is wanted, in no gang or another gang, is the player the squad hunts, or `Cops.Lookout.Enable` is
  `false`. Civilian gang shouts never relay, and a line you heard yourself is not relayed again.
- Your radio gap still applies. Priority lines bypass it exactly as for direct delivery.
- Without the gang module there is no relay.

Debug line: `LOOKOUT <hearer> -> <hunted>`.

## Mounted units (0.23.0)

While you drive a car of the gadget module no cop is given a horse (0.24.0): the police come for a driver by car, see
[Police cars](#police-cars-0231). A cop already on a horse when you get into a car keeps it. On foot, on a horse or in any
other vehicle you meet mounted cops as before, and a cop left without a horse can still get one when you leave the car
within a second of his arrival.

A mounted cop (police horse) dismounts when it leaves the chase for any state other than PURSUING, COMBAT, RETURNING or
IDLE. Those dismount states are CUFFING, GUARDING, POSTED, WARNING, PATROL and OVERWATCH. A tier that skips cuffing never
enters CUFFING, so it stays mounted for that reason.

A dismounted horse is not destroyed. It stands still, protected (no damage, not rideable, no stall check), where the cop
got off, and waits for him. The cop walks back to it and mounts again in two cases:

- **Chase:** the cop is PURSUING or in COMBAT, you are more than 8 blocks from him (or offline or in another world), and
  the horse is within `Cops.Mounted.Remount_Radius` (default 24) of him. He mounts once he is within 3 blocks of the
  horse. Within 8 blocks of you he keeps fighting on foot. Outside the radius the horse keeps waiting, with no log line
  per tick.
- **Heading home:** the cop is RETURNING or IDLE and the horse is within the radius. He mounts and rides home on it.
  Outside the radius the horse is given up instead: it is destroyed, no free horse is left, and the cop goes on foot.

`Remount_Radius: 0` never remounts: the horse waits through the chase and is given up when the cop heads home. A cop who
is a K9 handler never remounts.

A cop who dies or is downed while his horse waits frees the horse. It becomes a loose saddled horse at the horse's spot,
which can be stolen (Horse_Theft) and expires as a free horse does. Any other end of the chase (group changed, target
offline, rider gone, or shutdown or reload) removes a waiting horse with no free horse. Hitting a cop who is off his
horse never rolls `Cops.Mounted.Knock_Off_Chance`.

A player cannot mount or leash a police horse, ridden or waiting; a freed horse can be taken (Horse_Theft). No NPC (cop,
bounty hunter, civilian) hurts police horses, ridden or waiting; a player's hit still lands.

Debug line: `MOUNTED <player> cop=<id> horse=<id> state=dismounted at=x,y,z`, logged once per get-off. The same line
logs `state=remounted` when the cop mounts again, `horse=- state=not_mounted_suspect_drives` (once per cop) when he would
have had a horse but the suspect drives a car, `state=abandoned` when the horse is given up, and `state=freed` when
the cop dies or is downed while the horse waits.

## API

The main entry point for the cops system is `CopService`, accessible from the plugin context.

```java
CopService copService = gangland.getContext().get(CopService.class);

// Check if a player is being pursued
boolean pursued = copService.isBeingPursued(player);

// Manually trigger a cop spawn for a player
copService.

spawnCopsFor(player);

// Despawn all cops currently targeting a player
copService.

despawnCopsFor(player);
```

The `CopSpawnManager` handles spawner persistence:

```java
CopSpawnManager spawnerManager = gangland.getContext().get(CopSpawnManager.class);

// Get all registered spawner locations
List<CopSpawner> spawners = spawnerManager.getSpawners();
```

---

## Related Systems

Cops N Crooks is the umbrella for several NPC / economy systems that ship in the same module. Each has its own
feature doc:

- [Traders](./traders.md) — stationary shop NPCs with buy / barter / sell / tip and a per-player mood model.
- [Bank & Banker](./bank.md) — the Banker NPC and tiered bank-balance ladder.
- [Jail & Detainment](./jail-detainment.md) — handcuffs, jail, bail, bribery, and sentence timers.
- [Wanted & Bounty](./wanted-bounty.md) — how players accumulate stars and how bounties are placed and claimed.

---

[← Changelog](../v0.7.5-DEV/CHANGELOG.md) | [Back to Index](../README.md) | [Next: Traders →](./traders.md)

## Record, jail and the road (0.22.0)
Shipped in 0.22.0 with the page's "Record, jail and the road" card. Player-facing detail is in
[the 0.22.0 changelog](../v0.22.0/CHANGELOG.md); this section is the reference for what the cops side does.

### Criminal record and Dead or Alive
- Every uncancelled crime the city learns about is written to the record (`criminal_record`) with its heat, district and
  time. Jail intake marks open crimes SERVED; escape and death keep them OPEN. Config: `copsncrooks/record.yml`
  (`Bounty_Per_Heat`, `Recognized`, `Dead_Or_Alive`, `Cool_Share_Per_Day`, `Payoff.*`, `Recognize.*`).
- Recognition (0 stars, district record >= `Recognized`, a cop within `Recognize.Sight_Range` with line of sight) starts
  you at one star with cause `RECOGNIZED`. Dead or Alive (record >= `Dead_Or_Alive`) keeps the chasing cops in combat.
  Both release the force flags they raised when the wanted episode ends.
- `/glw record`, `/glw record pay [district]`, `/glw record <player>` (`gangland.command.record.others`, op).

### Jail food
- A jailed player may eat edible items, including commissary food (T-1048). Chorus fruit is excepted.

### Bounty hunters (`copsncrooks/hunters.yml`)
- Heat-triggered posse (notoriety plus posted money) of civilian type `bounty_hunter` (Citizens needed). One
  `NpcSquad` per posse, seeded from `LastReported`. Hunters never call 911 and never attack bystanders.
- Capture replaces the lethal hit when a posse member is within `Capture_Radius`: `DEAD_OR_ALIVE` handcuffing, transit,
  posted money burned. Endings: `CAPTURE`, `DEATH`, `GAVE_UP`, `STOOD_DOWN`, `QUIT`, `WIPED`. Like a cop bust, the capture
  needs `User.Death.Respawn.Enable` true (T-1017).
- `/glw hunter send <player>` (op) is the test hook. `/glw hunter license` and `/glw hunter contracts` are the licence
  lane: `Hunters.License` (price, days, contract cooldown and minutes, compass refresh, capture hold, fine share and cap).
  The contract compass carries its own target: the last spot the city saw him, refreshed every 5 seconds, never his live
  position. Your other compasses are not changed (while you are searched for, they show your way out). If you die or are
  downed, the contract compass is not dropped, and you get it back when you respawn or stand up. For developers: two
  paths, `PlayerDeathEvent`/`PlayerRespawnEvent` (vanilla death) and the downed mark with `PlayerUndownedEvent`
  (`User.Death.Respawn.Enable` true), both in `LicenseCompassListener`. The spot is an untracked lodestone on the item,
  and `HunterCompass` never calls `Player.setCompassTarget`. The `captor_id` column on `detainment`
  records who captured a prisoner.
- **Capture window** (`Hunters.License.Capture_Window_Seconds`, default 15). When a licensed hunter's lethal hit on his own
  contract target would not leave the target capturable through the core downed state, the hit does not kill. The target is
  held downed in `DownedPlayerRegistry` for the window, frozen and untouchable; both are told when it opens and closes. A
  capture inside the window runs the capture flow and stands him up. Every other exit (`TIMEOUT`, `TARGET_QUIT`,
  `HUNTER_QUIT`, `HUNTER_DIED`, `HUNTER_RESTRAINED`, `CONTRACT_ENDED`, `RELOAD`) is the postponed death, credited
  to the hunter, exactly once. `SHUTDOWN` kills uncredited (known limit, T-1018). The window does not need
  `User.Death.Respawn.*` changed.

### Prisoner transport (`copsncrooks/transport.yml`)
- After a cuff, a driver cop and `Escort_Size` escorts (state `TRANSPORTING`) walk the prisoner to the nearest station with
  a jail. When the escort spawns beyond `Leash_Distance` from the prisoner, the escort walks to him first, with no leash teleport.
  The prisoner is brought to the escort only when that pickup ends (they meet, or 30 s pass), and is then walked to the
  station. The leg is memory only and ends at the station (intake as before), on RESCUED, or by falling back to the timer.
- Gang mates and allies get the `Alert` line every `Alert.Interval_Seconds`.

### Gang heat and raids (`copsncrooks/gang_heat.yml`)
- Gang crimes inside the gang's own turf heat it. Warning at `Warn_Share` of `Raid_At`; at `Raid_At` members inside get
  `Raid.Stars` stars (cause `RAID`). A jailed member during a raid loses that turf's income for
  `Raid.Income_Loss_Minutes`. Heat and raids are memory only.

### Roadblocks and spike strips (`copsncrooks/roadblocks.yml`, gadget `Car_Tyres_Shredded`)
- At `Min_Stars` and above `Min_Speed`, a barrier of `Barrier_Material` is laid on the road ahead of the suspect, only where
  `CopSpawnManager.watched` says no player can see it. `Staff_Cops` cops stand at it. It vanishes `Restore_Seconds` after the driver could have reached it
  through temp blocks.
- Route search: the barrier is searched for along the route, starting at the nearest distance (`Distance_Ahead`) and moving
  out in `Search_Step` blocks up to `Max_Distance_Ahead`. The corridor is checked first; a straight road is the fallback.
  A spot is taken only if nobody watches it. With no candidate, nothing is placed and no cooldown starts.
- Restore and travel time are capped at 30 seconds (D-22-51c).
- At `Spike.Min_Stars` a `Spike.Material` strip replaces the barrier, with the same route search and keys under `Spike`.
  A car crossing it fires `CarSpikedEvent` once per strip. A car drawn from a model (see [models.md](models.md)) that
  crossed one stays without tyres.
- Debug line `ROADBLOCK none <player> reason=<disabled|stars|speed|cooldown|no_line|watched|material|empty> d=<distance>` (at most once per 5 s per player).

### Pursuit breakers (`copsncrooks/breakers.yml`)
- The setup wand's BREAKER save stores the targeted block (6-block ray trace) as trigger. An arrow or Bartizan bullet hitting
  it drops the structure through temp blocks as cosmetic falling blocks; cops within `Stun_Radius` are slowed and damaged.
- The structure is rebuilt after `Restore_Seconds`. A fired breaker cannot fire again until rebuilt. The pursuit report
  shows `Breakers <n>` last (`Pursuit_Report.Breakers` in `wanted_messages.yml`).

### Temporary blocks (`TempBlocks`)
- Used by roadblocks and breakers. Table `cop_temp_block` saves the original block data before the change. Restores run at
  the timer, at shutdown, when the chunk loads, and at startup. Placing over an already-temporary block keeps the first
  original.

### Cop and bounty docs in the rest of the card
- Sign changes (`keystone-sign`), posters, the phone board, friend bail and the precinct payroll powerups are documented in
  [wanted-bounty.md](wanted-bounty.md), [jail-detainment.md](jail-detainment.md), [trade-signs.md](trade-signs.md) and
  [turf.md](turf.md).

## Heavy units (0.23.0)
Three police units join the chase: a K9 dog with its handler, a police helicopter over the chase, and mounted police on
horses. All three are on by default and turn off in `copsncrooks/cops.yml` (`Cops.K9.Enabled`, `Cops.Chopper.Enabled`,
`Cops.Mounted.Enabled`). None adds a command, a permission or a database table. The mounted police are described in
[Mounted units (0.23.0)](#mounted-units-0230) above; this section covers the dog, the chopper and their settings.

### K9 with handler (`Cops.K9`)
- **Who and when.** From wanted level `Min_Level` (2) on foot, one dog per chase. The dog spawns at the feet of the first
  group cop who is pursuing or in combat, not a medic or commander, and is not watched. That cop is the handler.
- **Heel.** The dog follows its handler. Beyond 48 blocks, and while neither is watched, it is teleported back to him.
- **Send to attack.** From heel, when the target is within `Attack_Range` (24) of the handler with a line of sight, and
  the squad is not in a post-escape search, a cease-fire or a standoff. The radio says `K9_Attack`.
- **Track (fetch is track).** When the squad has had no sighting, the handler sends the dog after the scent. The trail
  lasts `Scent_Seconds` (60). Water breaks it: a dog tracking from before the water loses the trail; a new sighting
  starts a new trail. No item is fetched. The dog also tracks during the post-escape search; only the attack send is held
  off there.
- **Check and return.** While out, the handler checks every `Check_Interval_Seconds` (5). A dog still answering but out
  for `Return_Seconds` (40) is called back (`K9_Recall`). A dog silent for `Overdue_Seconds` (20) worries the party: the
  handler says `K9_Overdue`, the squad fans out and attacks. A dog within `Answer_Radius` (32) of its handler always
  answers, so worry only fires for a far, stuck or dead dog.
- **Stuck dog.** A dog stuck while tracking is called back to its handler. A dog stuck while following or returning is
  moved beside its handler, but only when no player can see either spot.
- **Hurt or killed.** A player who hurts or kills the dog is assaulting its handler: escalation and every copAttacked
  hook (heat included). No `Kill_Cop` is booked. The radio says `K9_Down` when it goes down.
- **Police animals.** No NPC (cop, bounty hunter, civilian) hurts the police dog or police horses; a player's hit still lands.
- **Handler down.** A dead, removed or returning handler hands the dog to the nearest fighting cop. With none left the dog
  leaves.
- **Config.** `Health` (20.0), `Speed` (1.35), `Bite_Damage` (4.0), `Attack_Range` (24.0), `Bark_Radius` (6.0),
  `Scent_Seconds` (60), `Check_Interval_Seconds` (5), `Return_Seconds` (40), `Overdue_Seconds` (20), `Answer_Radius`
  (32.0). The radio cooldowns are under `Cops.Radio.Cooldown_Ticks`.
- **Without Citizens** (or its WOLF controller) there are no dogs. One warning is logged; nothing else changes.

### Police chopper (`Cops.Chopper`)
- **Who and when.** From wanted level `Min_Level` (3) a helicopter launches over the chase. At `Second_Min_Level` (5) a
  second one comes. Each has its own health and cooldown. Level 0 for `Second_Min_Level` means never.
- **Types (0.24.0).** `Type` names the type of the first helicopter and `Second_Type` the type of the second, both ids
  from the map `Types`. A type may set `Model`, `Health`, `Callsign`, `Speed` (top speed in blocks a second, 1 to 20),
  `Above`, `Orbit_Radius`, `Orbit_Seconds` and `Beam_Radius`. A key left out takes the value directly under
  `Cops.Chopper`; `Speed` and `Callsign` exist only in a type, and left out they are 12 and `Air One`. The shipped types:

  | Type | Used as | `Model` | `Health` | `Speed` | Circle | `Beam_Radius` | `Callsign` |
  |---|---|---|---|---|---|---|---|
  | `patrol` | `Type` | `police_chopper` | 100 | 12 | 12 blocks in 30 s | 24 | Air One |
  | `heavy` | `Second_Type` | `heavy_chopper` | 250 | 9 | 12 blocks in 30 s | 32 | Air Two |
  | `scout` | nothing | `scout_chopper` | 60 | 16 | 8 blocks in 15 s | 24 | Air Three |

  - Without `Types`, `Type` and `Second_Type` both helicopters use the values directly under `Cops.Chopper`, as before.
    So does a helicopter whose type id is unknown, with one warning per load.
  - A type belongs to the first or the second helicopter, not to a wanted level. A level change never swaps the type of a
    helicopter in the air, and a new one after a shoot-down is of the same type.
  - **Clearance.** The box that keeps a helicopter out of blocks covers its cabin. Rotors and tail may pass through blocks,
    as before. Measured from the middle of the helicopter, the box reaches 1.5 blocks to each side and 1 up and down for
    `police_chopper`, a model of your own, the Parts and a helicopter without a type; 2.8 and 1.5 for `heavy_chopper`; 1.2
    and 0.9 for `scout_chopper`. A helicopter does not come while its box does not fit where it starts. A shot hits this
    box and the zones of the model.
- **Station.** It hovers `Above` (25) blocks over the squad's last known position and orbits it at `Orbit_Radius` (12)
  every `Orbit_Seconds` (30). `Orbit_Radius: 0` hovers in place. It spawns `Spawn_Distance` (48) blocks behind you.
- **Spotlight.** You are lit when you are within `Beam_Radius` (24) blocks horizontally of a live chopper and a clear ray
  from your eye to the chopper's height reaches the sky. Leaves, glass, roofs and tunnels block the ray; fluids do not.
  A chopper level with or below your eye never lights you. While lit you glow for everyone (`setGlowing`); the glow is
  cleared when the light goes, on stand-down, reload and quit, and never clears a glow the chopper did not set.
- **Shoot it down.** The chopper has the `Health` of its type, counted in weapon damage; each shipped type sets its own
  (table above). `Cops.Chopper.Health` (100) applies to a file without types and to a type without the key. Every player
  bullet, shotgun pellet, arrow and blast that reaches it takes away its own damage, and it goes down at 0 or below. No
  bullet or pellet is merged or dropped: eight pellets of 3 that land in one tick take 24.
  - **Distance.** With Bartizan 0.6.3 or newer a bullet stops on the helicopter's hitboxes and its damage is the one
    Bartizan gives it there, the gun's distance drop included, as on a player. A gun with `Damage.Dropoff` takes away
    less from far away. Of the shipped weapons only the pistol has a Dropoff (Bartizan 0.6.3 `weapon/pistol.yml`), so
    pistol shots take away less at range; with the other shipped weapons range makes no difference.
  - **Blasts and vanilla hits.** Damage on a part (an arrow, melee, a Bartizan blast) takes away its Bukkit damage. One
    blast that damages several parts in one tick counts once, with its largest damage. A limit: two separate blasts
    of one player that reach the helicopter in the same game tick count as the larger one, because the hit event
    does not say which part was hit. No shipped weapon does this (no Cluster or Airstrike, rocket cooldown 10). Each
    arrow is its own hit. A
    rocket that hits the helicopter directly also blasts it, and both count, as on a player hit directly. Vanilla
    explosions (TNT, creepers) do not reach the chopper (Keystone KS-FL-12).
  - **Older Bartizan.** Before 0.6.3 there is one hit per trigger pull, with the gun's base damage, when the crosshair
    is on the helicopter within `Gun_Range` (96) and no block is in the way. There are no pellets and no distance drop
    on that path.
  - **Down.** A downed chopper crashes after `Crash_Seconds` (8) and books the `Chopper_Down` crime (250 heat,
    `copsncrooks/wanted.yml`). The downed slot cannot relaunch for `Search_Time_Bought` (30) seconds.
  - **Old key.** `Hit_Points` (a count of hits, up to 0.23.0) is no longer read. A cops.yml that still has it gets the
    default `Health` and one warning per load that names both keys.
- **Lost body.** A body removed without a shoot-down (chunk unload, reload) frees its slot. It is not a crime.
- **Model.** With `Cops.Chopper.Model` (an id from `models.yml`, 1.19.4+; see [models.md](models.md)) the helicopter is
  that drawn model; left out it is `police_chopper` while the Parts are the three shipped ones. Otherwise, and always below
  1.19.4, three vanilla placeholder parts from `Cops.Chopper.Parts`. Each pivot must sit inside the helicopter box
  (half width 1.5, half height 1.0); an invalid part is skipped with one warning. A type's own `Model` follows the same
  rules, and the Parts are the same for every type.
- **Radio.** The dispatch voice (`Dispatch_Format`) says `Chopper_Up`, `Chopper_Spotted`, `Chopper_Lost` (only on a
  lit-to-unlit edge while a live chopper still flies) and `Chopper_Down`. `%callsign%` in these lines is the `Callsign` of
  the helicopter's type: the one that arrives, lights you or goes down. `Chopper_Lost` names the one that lit you last, or
  one still flying when that one is gone. `Chopper_Up` is said a little after the launch (`Radio.Ack_Delay_Ticks`, 25,
  for the first helicopter and twice that for the second), so the wanted announcement of the same moment does not swallow it, and its cooldown runs per
  callsign, so the second helicopter reports in as well. Two helicopters with one callsign report in once.
- **Scanner map.** Each live chopper is drawn as a white pointer.
- **Rundown.** The pursuit report prints `Choppers downed: n` only when n is above zero, after `Cops_Down` and before
  `Busts`.
- **Without Citizens** the chopper still flies, lights and glows: its body needs no Citizens.

### Config blocks
The three blocks are in `copsncrooks/cops.yml`. A missing block reads the defaults above, so an existing server is
unchanged except for the new units. The full text to paste is in
[migration-0.23.0.md](../migration-0.23.0.md#2-new-blocks-to-paste-optional-missing-blocks-use-the-defaults).

| Block | Keys (defaults) |
|---|---|
| `Cops.K9` | `Enabled` (true), `Min_Level` (2), and the timing and fight keys listed under K9 above |
| `Cops.Chopper` | `Enabled` (true), `Min_Level` (3), `Second_Min_Level` (5), `Above` (25.0), `Orbit_Radius` (12.0), `Orbit_Seconds` (30.0), `Spawn_Distance` (48.0), `Beam_Radius` (24.0), `Health` (100.0), `Gun_Range` (96.0), `Search_Time_Bought` (30), `Crash_Seconds` (8), `Model` (none), `Parts`, `Type`, `Second_Type` and `Types` (none; the shipped file sets `patrol`, `heavy` and the three types above) |
| `Cops.Mounted` | `Enabled` (true), `Min_Level` (2), `Speed` (1.6), `Knock_Off_Chance` (0.25), `Free_Horse_Seconds` (120), `Remount_Radius` (24) |
| `Cops.Radio.Cooldown_Ticks` | `K9_*` and `Chopper_*` keys (in ticks; 20 per second) |
| `wanted.yml` `Wanted.Heat.Crimes` | `Horse_Theft` (60), `Chopper_Down` (250) |

### Debug lines
The house shape is `TAG <player> key=value`, written to the module debug log when the module is in `Debug.Modules` in `settings.yml` with `Debug.Enabled: true` (restart after changing it).
- `K9 <player> state=<HEEL|ATTACK|TRACK|RETURN> handler=<id> dog=<id> at=<x>,<y>,<z>`; also `K9 <player> bite`,
  `K9 <player> heel dist=<n>`, `K9 <player> check out=<ms> silent=<bool> result=<r>`,
  `K9 <player> fanout spot=<x,y,z> mode=<m>`, `K9 <player> state=closed ...`, `K9 <player> handover handler=<id>`,
  `K9 <dog> stuck state=<s> moved=<n> fires=<n> navStuck=<bool> hopeless=<bool> unreachableMs=<ms> goal=<x,y,z>` (the dog's stuck check), `K9 <dog> stuck-teleport to handler state=<s> fires=<n>` (a frozen unwatched dog is put back beside its handler), and
  `K9 <dog> stuck-teleport recall from TRACK fires=<n>` (a frozen dog on a far goal is recalled to RETURN).
- `CHOPPER <player> lit=<true|false>`, `CHOPPER <player> slot=<n> state=<s> at=<x,y,z>`,
  `CHOPPER <player> slot=<n> launch deferred`, `CHOPPER <player> slot=<n> parts=<n> cmd=<c>`,
  `CHOPPER <player> slot=<n> type=<id> callsign=<name> health=<n>` (only for a helicopter with a type),
  `CHOPPER <player> hit by=<name> hp=<health left> damage=<damage taken>`.
- `SCANNER_MAP <player> cops=<n> circle=<n> hideouts=<n> choppers=<n>` (the scanner map line gains `choppers`).
- `MOUNTED <player> cop=<id> horse=<id> state=<s> at=<x,y,z>`, where `s` is `mounted`, `dismounted`, `remounted`, `abandoned`, `stalled`, `knocked`, `freed`, `stolen` or `expired`
  (see the mounted section above). `horse=- state=not_mounted_suspect_drives` is a cop left without a horse because the suspect
  drives a car.
- `POLICE_CAR <player> cop=<id> car=<id> body=<id> state=<s> at=<x>,<y>,<z>`, where `s` is `spawned`, `own_sight`, `parked`,
  `remounted`, `abandoned`, `wrecked`, `stalled`, `freed`, `stolen` or `expired` (see
  [Police cars (0.23.1)](#police-cars-0231) below).
- `NPC_CAR_TICK car=<id> applied=<n> stepSinceLastTick=<n> stepAvgPerTick=<n> onGround=<bool>`, logged by the gadget car task when `Gangland Gadgets` is in `Debug.Modules`.
- `TRANSPORT pickup <player> result=<reached|timeout> after=<ms>`, logged once when the escort's walk to the prisoner ends
  (see [Prisoner transport](#prisoner-transport-copsncrookstransportyml)).

## Police cars (0.23.1)

Cops chase drivers in police cars. The cars are gadget cars built and driven through the gadget module, so police cars
need the gadget module; without it the cops chase on foot and the log says so once. The block is `Cops.Police_Cars` in
`copsncrooks/cops.yml`. Police cars add no command, no permission and no database table.

### When a police car is sent
- You are at wanted level `Min_Level` (2) or higher, you are driving a gadget car, and a cop has just seen you.
  Once you have left the car no new police car is sent.
- One cop who is pursuing or in combat, is not on a horse, is not a K9 handler and is not in sight of a player gets into a
  new police car about 32 blocks behind you on your trail. A cop gets one try: if it fails he is never tried again. At
  most `Max_Per_Chase` (2) police cars run in one chase, driven or waiting.
- `Car_Type` (`police_cruiser` in the shipped file, a black and white sedan with a light bar) is the car the cops drive, an
  id from the gadget module's `items/cars.yml`. A file without the key means `sports_car`. When `items/cars.yml` does not
  have the type, the cops drive `sports_car` and the console shows one warning; when it does not have `sports_car` either,
  no police cars come. `Enabled: false` or `Max_Per_Chase: 0` turns them off.

### Trail
The police car follows the road you drove, not a straight line: while cops hunt you, each move of your car is recorded as a
point, and the police car steers along those points. It brakes early when your trail has gone quiet, so it stops short of a parked car instead of ramming
it. The shipped `Bail_Distance` holds for a car of up to 0.9 blocks per tick (18 blocks per second, the police cruiser); a
faster one may need a larger value. A police car keeps about 6 blocks behind a driving police car ahead of it in its chase. A second car is not sent while the first is still close behind the spawn point. A police car whose cop was killed is an obstacle: no police car is sent while it stands within 6 blocks of your trail between the spawn point and you, and a police car following your trail stops about 6 blocks short of it. Police cars cannot drive around it, so a car held there for 5 seconds is stalled (removed, its cop goes on foot).

The car follows your trail up to the point where you were last seen. Since 0.24.0 the cop at the wheel also counts: while he
recognises you and sees you within `Cops.Spawn.Visibility_Check_Distance` (48 blocks, less in the dark or in a crowd) he
stays on your trail, even when no other cop sees you. The other cops learn nothing from his look past their own
`Alert_Range` (40). He gives up 5 seconds after the last sighting. The car also drives off the moment it is sent, and the
cruiser is a little faster than the sports car (0.9 against 0.8), so on an open road it closes in on a driver at full speed.

Cars use their real `Max_Speed` from 0.23.1 (see [migration-0.23.1.md](../migration-0.23.1.md#2-cars-reach-their-max_speed)).

### Sharp bends
A police car slows for a sharp bend. Two keys in the gadget module's `gadget/gadget_settings.yml`, under `Gadgets.Car`,
decide how, and they apply to police cars (NPC-driven cars) only, never to player cars:

- `Npc_Corner_Speed` (0.3 blocks per tick, 6 blocks per second): the speed the car slows to for a sharp bend. 0 turns the
  slowdown off.
- `Npc_Corner_Angle` (45 degrees, 10 to 90): the bend angle that counts as sharp.

A car that slowed for a bend speeds up again once it has turned at least `Npc_Corner_Angle` from the way it came in and the road ahead runs straight again, or once the bend is behind it or no longer on its trail.

This only slows the car for a bend in the trail it follows. It does not see walls and does not steer around them.

### Get out and get in
- **Get out.** If you stop and get out, the cop stops and gets out when you are within `Bail_Distance` (10, range 4 to 32) of
  him or he is at the end of your trail, and he comes at you on foot. His car stays where he left it, parked, with the
  cop waiting for it. He also gets out when he leaves PURSUING or COMBAT.
- **Get in.** If you drive off in his sight and the car is within `Remount_Radius` (24, 0 = never) of him, he walks back,
  gets in and drives after you in the same car. A cop who is a K9 handler never gets back in.
- A cop who is heading home (RETURNING or IDLE) does not walk back to his car.

### Sent home
When the chase ends (your wanted level is cleared, you are jailed, you go offline, or its cops are gone), every police car
of that chase is removed, within a second: driven, waiting or left by a dead cop. Only a car a player sits in at that
moment stays (see "taken" below). The cops walk home. While the cops still search for you after an escape, the chase is
not over. One cop's car also goes when that cop leaves the group or heads home.

### Stalled
A police car with its cop driving that cannot move for 5 seconds while it has somewhere to go is stalled. It is removed and
the cop is not given another car.

### Death, theft and clean-up
- **A wrecked car** (destroyed, or lost with its chunk) is removed. The cop is not given another car.
- **A dead cop's car** stays where it is, locked. A lockpick hotwires it (`Car_Theft`, as for any car) and a player can then
  drive it off. If nobody takes it within `Free_Car_Seconds` (120, at least 10) it is removed, and at once when the chase
  ends first.
- **A waiting car** (the cop got out) is taken the same way: a player who sits in it takes it.
- **A taken car** is no part of the chase any more, so the end of the chase does not remove it. Nothing happens to it while a
  player sits in it. Once nobody does, it is removed `Free_Car_Seconds` later; getting back in stops the clock. It stays a
  police car: no garage takes it and it cannot be picked up.
- **No car survives a restart or a reload.** Police cars are never saved; a shutdown or a reload removes every one of
  them, driven, waiting, freed or taken. Only a car a player sits in during a reload stays, until `Free_Car_Seconds` after
  he left it.
- **A removal that fails is tried again** every second until the car is gone.

### Config
Block `Cops.Police_Cars` in `copsncrooks/cops.yml`. A missing block reads the defaults, so an existing server is unchanged
except for the new units. The text to paste is in
[migration-0.23.1.md](../migration-0.23.1.md#3-new-block-to-paste-optional-a-missing-block-uses-the-defaults).

| Key | Default | Meaning |
|---|---|---|
| `Enabled` | true | Cops chase drivers in police cars. |
| `Min_Level` | 2 | Lowest wanted level (1 to 5) that sends police cars. |
| `Car_Type` | `sports_car` (the shipped file says `police_cruiser`) | The car the cops drive. An unknown type falls back to `sports_car`. |
| `Max_Per_Chase` | 2 | Most police cars in one chase (0 to 6; 0 = none). |
| `Bail_Distance` | 10.0 | Blocks from a non-driving suspect at which the cop gets out (4 to 32). |
| `Remount_Radius` | 24.0 | Blocks within which a cop walks back to his car (0 to 64; 0 = never). |
| `Free_Car_Seconds` | 120 | Seconds a dead cop's car, or a car a player took and left, stands before it is removed (at least 10). |

The gadget module's `Gadgets.Car.Npc_Corner_Speed` (0.3) and `Gadgets.Car.Npc_Corner_Angle` (45.0) are in
`gadget/gadget_settings.yml`.

### Debug
With `Debug.Enabled` on and `Cops N Crooks` in `Debug.Modules`, `POLICE_CAR <player> cop=<id> car=<id> body=<id> state=<s> at=<x>,<y>,<z>` is logged once per change. `s`
is `spawned` (car built), `own_sight` (the squad has lost the suspect and only the cop at the wheel still sees him),
`parked` (cop got out), `remounted` (cop got back in), `abandoned` (chase over or cop gone),
`wrecked` (car lost), `stalled` (could not move), `freed` (cop died, car left locked), `stolen` (a player sat in a waiting
or freed car) or `expired` (a freed or taken car timed out).

### Known limits
- **A wide, gently rounded turn:** a police car measures a bend from the way it came in, so on a wide turn that bends a little at a time it can enter at full speed and slow down only for the second half.
- **A police car that stopped behind you close to a corner:** when it pulls away it is already pointed into the bend and can take the rest of it faster than the corner speed. It stays on the road.
