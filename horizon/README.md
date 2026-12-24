# AutoPickup for Horizon

The [Horizon](https://playhorizon.dev) port of AutoPickup, for Horizon's Minecraft 26.4.1. It is a separate Rust mod with the same settings, commands and config files as the Java one.

It only runs on the server side: single player, a LAN host or a dedicated server. Players who join don't need it.

Java players can join with or without the Java mod. If they have it, its own settings screen and toggle key work here too.

## Compatibility

Tested with these mods. Everything they break or harvest goes to the player:

| Mod | Version |
|:--|:--|
| Panda's Falling Tree's | 0.4.0 |
| Vein Miner | 0.1.2 |
| Horizon Ultimine | 1.0.0 |
| Tree Feller | 0.2.0 |
| VeinSweep | 0.6.5 |
| Prismine | 0.2.7 |
| Right Click Harvest | 0.4.0 |
| Right-Click Crops | 2.0.1 |

Other mods work too if they break blocks as the player, or drop everything on a block the player just broke or clicked.

Items go to the inventory, not into a backpack: a pickup upgrade like the one in Sophisticated Backpacks doesn't see them.

## Building

`cargo horizon-mod` is Horizon's own tool. Install it from the same commit as `sdk` in `Cargo.toml`:

```
cargo install --locked --git https://github.com/horizon-rust/horizon --rev <sdk> cargo-horizon-mod
```

Then, in this folder:

```
cargo horizon-mod build --wasm
cargo horizon-mod check target/horizon-mod/autopickup.hmod
cargo +1.99.1 test
```

The mod is `target/horizon-mod/autopickup.hmod`. To try it, copy it into the game folder's `horizon-mods/` and add `mod.autopickup:true` to `horizon-mods.txt`.

The version is in `horizon-mod.toml` and `Cargo.toml`, and has to match `mod_version` in the main `gradle.properties`.

## Differences from the Java mod

- `/autopickup gui` opens a Minecraft dialog that works for players who don't have the mod. Java players who have it get the Java mod's screen. Operators also get the server's settings and each online player's overrides.
- There is no key to open it. In worlds you own, your settings are also in Options > Mods > AutoPickup > Config.
