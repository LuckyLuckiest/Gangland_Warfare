# 0.23.0 Changelog - Heavy units
[← Back to Documentation Index](../README.md)

Read [migration-0.23.0.md](../migration-0.23.0.md) before you start the server. It lists the blocks to paste, the database
change (none) and the behaviour that changed. Upgrade from 0.22.0. Every new unit is on by default; a server that does
not paste the new blocks gets the built-in defaults.

## Requires
- **Keystone 1.17.0**, inherited from 0.22.0. Older Keystone stops Gangland at start.
- **gangland-api 3.0 and `Host_Api: 3.0`**, inherited from 0.22.0. 0.23.0 adds no api surface and changes no `module.yml`. Update all the jars together.
- **Citizens** is needed for the K9 dogs and the mounted police (the WOLF and HORSE controllers, present in every Citizens 2.0.41+ build). Without it there are no dogs, no horses and no cops. The police chopper still flies: its body needs no Citizens.
- **Bartizan** (soft, as before). cops-n-crooks needs it.

## New
### K9 with handler
- **A dog joins the chase** from wanted level 2, on foot. One dog per chase. It spawns at the feet of a group cop who is pursuing or in combat, out of view, and that cop becomes its handler. The dog is not a squad member and is not counted in `Max_Per_Player`.
- **Send to attack.** The handler sends the dog at a suspect within 24 blocks who is in sight. The dog bites for 4 damage.
- **Track.** When the squad has had no sighting for a while, the handler sends the dog after the scent. The scent trail lasts 60 seconds. Water breaks it: a dog tracking from before the water loses the trail. Fetch means track; the dog does not bring back items.
- **Come back.** The handler recalls the dog; it answers within 32 blocks of the handler. A dog out too long is called back, and a dog that goes silent worries the party: they fan out and attack.
- **Hurting the dog.** A player who hurts or kills the dog is assaulting its handler (escalation and heat as for an assault on an officer). No `Kill_Cop` is booked.
- **Handler down.** If the handler dies or leaves the group, the dog goes to the nearest fighting cop. With none left, the dog leaves.
- **Tracks after an escape.** The dog tracks the scent during the search after an escape, not only while the squad is hunting.
- **Stuck dog.** A dog stuck in place is brought back to its handler.
- **Police animals are safe.** Cops no longer hurt police horses or the dog.

### Police chopper
- **Air One** flies over a chase from wanted level 3. A second chopper comes at level 5. Each chopper has its own hit points and cooldown.
- **Station.** It hovers 25 blocks above the squad's last known position and orbits it at 12 blocks, one orbit per 30 seconds. It spawns 48 blocks behind you.
- **Searchlight.** You are lit when you are within 24 blocks of the chopper and nothing blocks the sky above you. Roofs, tunnels, leaves and glass cover you. While lit you glow for everyone; the glow clears when the light goes.
- **Shoot it down.** A chopper takes 15 hits; each player hit removes one. Vanilla damage on any part counts as one hit. A downed chopper crashes after 8 seconds. Shooting one down is the crime `Chopper_Down` (250 heat), and the downed slot cannot relaunch for 30 seconds.
- **Model.** Three vanilla placeholder parts (`Cops.Chopper.Parts`). Custom art is not in this release.

### Mounted police
- **Police horses** come from wanted level 2 in open country (sky visible and no turf claim). A group cop rides a horse at speed 1.6 while pursuing or in combat.
- **Knock-off.** A player's hit can knock the rider off (25% chance). A rider who dies or goes down frees the horse.
- **Free horses.** A freed horse nobody takes is removed after 120 seconds. A player who rides it off commits `Horse_Theft` (60 heat).
- **Dismounting.** A mounted cop who is cuffing, guarding, posted, warning, on patrol or in overwatch dismounts on foot. His horse stays on that spot and waits. When he chases again he walks back, mounts and rides on. A cop is never a mounted cop and a dog handler at once.
- **Remount radius.** `Cops.Mounted.Remount_Radius` (default 24, range 0 to 64) is how far a cop walks back to his waiting horse. Inside it he remounts when he chases again or heads home. Outside it the horse keeps waiting during a chase, and when he heads home it is removed for good. At 0 he never remounts: the horse still waits through the chase and is removed when he heads home.
- **No player riders.** A police horse cannot be mounted or leashed by a player, whether it is ridden or waiting.

## Changed
- **Scanner map.** Each live chopper shows as a white pointer. The debug line `SCANNER_MAP` gains `choppers=<n>`.
- **Chase rundown.** The pursuit report prints `Choppers downed: n` after `Cops_Down`, only when at least one chopper went down. The lines run Header, Ending, Duration, Peak, Cops_Down, Choppers_Down, Busts, Cost, and Breakers last.
- **Chopper and dog sight.** A chopper lighting you or a dog barking counts as a squad sighting, so ungated crimes are seen. Gated crimes still need a witness report.

## Fixed
- **T-1050** prevented before release: a police dog's death would have booked `Kill_Cop` (150 heat) through the heat tracker. Managed police (cops and dogs) are now excluded from that booking.
- **T-1054** a police horse, ridden or waiting, cannot be mounted or leashed by a player.
- **T-1055** a dog handler is never mounted or remounted onto a police horse.

## Known issues
- **Explosives do not hurt the police chopper** (Keystone KS-FL-12). Shooting it is the only way down.
- **Mounted police are verified on Paper 1.21.11 with Citizens 2.0.43 only.** Other builds may behave differently.
- **Nothing persists.** A restart mid-chase leaves no dog, horse or chopper. A freed horse is not saved until a player rides it off.

## Not in this release
- An item-retrieving fetch (the dog tracks the scent only).
- A second dog per chase and dogs in car chases.
- A `Kill_K9` crime.
- A player as K9 handler, and a player-flown helicopter (0.24.0 or later).
- Seats on the chopper, and custom chopper art.
- Choppers and dogs counting toward `Max_Per_Player`.
- Gated crimes treating a chopper or dog sighting as a witness report.

## Decisions taken by default
Questions with no owner answer were settled by the approved design, the page's recommendation or the safest default that keeps shipped behaviour: D1 to D16 (the K9 design), the flight design's rows and D-23-01 to D-23-37 (the chopper, mounted and release decisions). The decision log is part of the release record and is not shipped with the plugin. The rundown order above is the one the council ruled and supersedes the earlier order that put Breakers before Choppers_Down.

## Docket
- **T-1050** prevented before release (see Fixed). Bugs found while building 0.23.0 are in the bug docket with their status.

## API
- **`gangland-api` 3.0**, inherited from 0.22.0. 0.23.0 adds no api member, no command, no permission and no module `Host_Api` change.
