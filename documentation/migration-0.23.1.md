# Migrating to 0.23.1
[← Back to Documentation Index](./README.md)

## Cars reach their Max_Speed

A car used to move at about half its `Max_Speed`: the server's ground drag halved the speed of a minecart off its rails. From 0.23.1 a car moves at `Max_Speed`, so every car is about twice as fast, accelerates and brakes over twice the distance, and turns on a circle twice as wide. The speed shown to cops (pull-over `Speed_Limit` 12 blocks per second, roadblocks over 6) is now the real one.

To keep 0.23.0's feel, halve `Max_Speed`, `Acceleration` and `Deceleration` of each car in `items/cars.yml` (`Turn_Speed` stays). Nothing to do otherwise.
