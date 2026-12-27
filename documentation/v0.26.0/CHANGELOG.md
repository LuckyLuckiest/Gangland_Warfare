# Gangland Warfare 0.26.0

Text prompts from Keystone. Needs Keystone 2.1.0 or newer.

**Upgrading: replace Keystone, Gangland Warfare and every module jar in the same restart.** Module jars built for 0.25.0
are refused. Upgrading from 0.24.x or older: follow [migration-0.25.0.md](../migration-0.25.0.md) first, with Keystone
2.1.0 in place of 2.0.0.

Checked with bots on Paper 1.21.11 with Bartizan 0.7.1 and all ten modules, in mode `auto` and in mode `chat`: 124 checks,
none failed. Not checked: MySQL.

## Asking a player for text

The host now asks through Keystone's `TextPrompts` service instead of AnvilGUI. This covers menu buttons of
`Type: anvil`, the banker's amount, new-account and rename prompts, the trader's quantity and multiplier prompts, both
"edit name" commands, `/glw shop title`, the price editor, the shop admin's new-category prompts, the gang
description, the loot chest wand's display name and respawn time, and `/glw debug anvil`.

- New `settings.yml` key `Text_Prompt.Mode`: `auto` (default: an anvil window where the server has one, chat
  otherwise), `anvil` or `chat`. An unknown value counts as `auto`. Where no anvil window can be opened, the question
  is asked in chat.
- In chat the player types the answer as a normal message, or the cancel word. The line is not shown to others and
  does not go to gang chat. A question waits 60 seconds.
- The window or question appears one tick after the click. A player has one prompt at a time; the newest wins.
- Six new messages under `Information.Prompt` in `message_en.yml` and `message_es.yml`: `Current`, `Instruction`,
  `Cancel_Word`, `Cancelled`, `Timed_Out`, `Too_Long`.
- Menu buttons and command descriptions that spoke of an anvil now say the player is asked to type.
- AnvilGUI is no longer part of the Gangland jar or any module jar.

## Bounty menus

`phone_bounty_list` and `phone_wanted_list` now ask for the amount only. The window is titled `Bounty on <player>` and
the menu's command is `/glw bounty set %player% %gangland_anvil_output%`.

As with every new version, the menus in `inventory/` are written fresh and your old file stays as `<name>-old.yml`.
An old bounty menu that you put back still works in an anvil. In chat nothing is pre-filled, so there its players have to
type the name and the amount; an amount alone runs the command with no name. Add `%player%` to the command as above to
ask for the amount only.

## Checks

- The command a menu prompt runs is first offered to `PlayerCommandPreprocessEvent`, so handcuffs, jail, the capture
  window and a gang fight refuse it as they refuse a typed one.
- Handcuffs and jail end the question that waits for the player, also one in chat, so it cannot be answered while
  restrained.
- A placeholder that the player types in an answer is not resolved.
- An answer may be 255 characters at most.
- The trader's quantity and multiplier prompts end the trade if the player died, changed world or is more than eight
  blocks away, or the trader is gone.
- The gang description checks gang and permission again when the answer arrives; the shop title is set on the shop as
  it is then.
- The shop price prompt refuses an exponent beyond 100.
- The line that refuses an old Keystone now names the version this build needs.

## Seized items after a server update

A player who was jailed on Minecraft 1.20.4 or older and released on 1.20.6 or newer got plain items back: a gun was a
shovel, a phone did not open, every stack in a shulker box counted 1. The items are now upgraded when they are given
back, so nobody has to be released before a server update. What is still lost, and what happens to an item that cannot
be upgraded, is in [jail-detainment.md](../features/jail-detainment.md), section "Seized items across a server update".

## For module authors

gangland-api 5.0 (major bump): all ten module jars declare `Host_Api: 5.0`, and a 4.x module jar is refused. Inject the
`TextPrompts` bean; the host no longer provides the AnvilGUI classes. Compile against XSeries 14.1.0, the version that
Keystone ships since 2.0.3. See
[gangland-api.md](../gangland-api.md), section Api 5.0.
