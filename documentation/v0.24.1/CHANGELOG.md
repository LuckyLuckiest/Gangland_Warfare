# 0.24.1 Changelog - Damaged cars at sell signs
[← Back to Documentation Index](../README.md)

Upgrade from 0.24.0. Replace the core jar and every module jar together; no config or database change.

## Requires
- **Keystone 1.18.0** and **Bartizan 0.6.3**, unchanged from 0.24.0.
- **gangland-api 3.3**. The gadget module declares `Host_Api: 3.3` and does not load on a 0.24.0 core. See [gangland-api.md](../gangland-api.md), section Api 3.3.

## Changed
- **`[SELL]` signs take whole cars only** (T-1291). A `[SELL]` or `[ITEM-SELL]` sign with `car:<type>` paid the full price for a car with a flat or damaged tyre or missing durability. It now refuses the car as a car-sell sign does, with the same message, `Car_Sell_Worn` in `gadget/gadget_messages.yml`. The car stays with the player, and a whole car of the same type beside it is still sold.

## For module authors
- **`SignSaleCheck`**: a module registers this as a bean to refuse an item at the core's sell signs and to say why.
