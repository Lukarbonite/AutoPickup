# AutoPickup

![Fabric](https://img.shields.io/badge/modloaders-fabric-blue?style=for-the-badge)![Neoforge](https://img.shields.io/badge/neoforge-orange?style=for-the-badge)![Forge](https://img.shields.io/badge/forge-purple?style=for-the-badge)
![Minecraft](https://img.shields.io/badge/minecraft-1.12.2%20--%2026.4-green?style=for-the-badge)
![License](https://img.shields.io/badge/license-AGPL%203.0-lightgrey?style=for-the-badge)

**AutoPickup** is a highly configurable server-side mod that automates the collection of items and experience orbs. It features session tracking, a multi-tier permission system, and extensive mod compatibility to ensure drops are attributed to the correct players, even when using high-speed mining mods or engaging in group combat.

---

<details open>
<summary><h2>✨ Features</h2></summary>

### Core Functionality
- **🎒 Seamless Collection:** Items from broken blocks and mob kills are instantly added to your inventory
- **⭐ Smart Experience Handling:** Experience is cached and applied after a short delay, ensuring tools take durability damage *before* Mending activates
- **🚀 Lag-Free:** Prevents item and experience orb entities from spawning, reducing server load
- **📦 Overflow Protection:** If your inventory is full, items safely drop at your feet
- **🔧 Granular Control:** Toggle individual features independently via commands or config GUI

### Advanced Features
- **👥 Mob Loot Splitting:** Share mob drops and XP with nearby players who participated in the kill
- **🎮 Per-Player Permissions:** Server admins can override settings for specific players
- **💾 Client Profiles:** Automatic per-server/world configuration profiles for seamless server switching
- **🔌 Extensive Mod Compatibility:** Works automatically with VeinMiner, LiteMiner, TreeHarvester, Traveler's Backpack, FallingTree, Panda's Falling Trees and more
- **🚜 Farm-Safe:** Only picks up what your own actions break. Automated farms (pistons, water, bonemeal/moss, droppers) running nearby are never siphoned into your inventory

![One-Block Mining](https://github.com/Lukarbonite/AutoPickup/raw/1.21.0-1/assets/ONE_BLOCK.gif)

</details>

---

<details>
<summary><h2>⚙️ Configuration</h2></summary>

AutoPickup uses a flexible three-tier permission system:

1. **Server Defaults** - Global fallback settings
2. **Admin Overrides** - Per-player forced settings (highest priority)
3. **Client Preferences** - Individual player choices (only if the server allows them, and only once
   the player's client has sent them; players without the mod start with the server defaults)

### 🖥️ Configuration Menu (Client)

You can configure your personal preferences via the menu. Use **Mod Menu** for a easy access on Fabric.
Otherwise, use /autopickup gui

**Settings available:**
- Master Toggle
- Block Item Pickup (also covers item frames, boats and minecarts)
- Block Experience Pickup
- Mob Loot Pickup
- Mob Experience Pickup
- Split Mob Loot (share drops with nearby attackers)
- Split Mob XP (share experience with nearby attackers)

> **Note:** Your client settings only apply if the server admin has enabled the corresponding "Allow" setting for that feature.

![YACL Menu](https://github.com/Lukarbonite/AutoPickup/raw/1.21.0-1/assets/YACL_MENU.gif)

---

### 📜 Commands

Everyone can run `/autopickup` and `/autopickup gui`. Changing the global configuration, or another
player's settings, requires being a server operator.

#### Status and Menu

| Command           | Description                                      |
|:------------------|:-------------------------------------------------|
| `/autopickup`     | Display the server's settings and, for a player, their own (see below) |
| `/autopickup gui` | Open the configuration menu (needs the client mod) |

A player sees three columns; the console sees only the first two:

```
Feature              | Server                       | You
Master Toggle        | CLIENT DECIDE (default: ON)  | ON  (server default)
Mob XP               | CLIENT DECIDE (default: OFF) | OFF (server default)
Mob Loot             | OFF                          | ON  (admin override)
```

`CLIENT DECIDE` means players may choose that setting; the default is what they get until they do.
**You** is the value that applies to you and where it comes from: `admin override`, `your setting`
or `server default`.

#### Global Configuration (operators)

`/autopickup global <key> <true|false> [silent]` sets one global value. Keys are not case sensitive;
`silent` suppresses the confirmation message.

| Key                  | Description                                          | Default |
|:---------------------|:-----------------------------------------------------|:--------|
| `master`             | Master toggle: disables the mod entirely if false    | `true`  |
| `blocks`             | Autopickup items from broken blocks                  | `true`  |
| `blockXp`            | Autopickup experience from broken blocks             | `true`  |
| `mobLoot`            | Autopickup loot from killed mobs                     | `false` |
| `mobXp`              | Autopickup experience from killed mobs               | `false` |
| `splitMobLoot`       | Share mob loot among nearby attackers                | `false` |
| `splitMobXp`         | Share mob XP among nearby attackers                  | `false` |
| `allow_master`       | Let players choose the master toggle themselves      | `true`  |
| `allow_blocks`       | Let players choose block item pickup                 | `true`  |
| `allow_blockXp`      | Let players choose block XP pickup                   | `true`  |
| `allow_mobLoot`      | Let players choose mob loot pickup                   | `true`  |
| `allow_mobXp`        | Let players choose mob XP pickup                     | `true`  |
| `allow_splitMobLoot` | Let players choose mob loot splitting                | `true`  |
| `allow_splitMobXp`   | Let players choose mob XP splitting                  | `true`  |

When an `allow_*` key is `false`, the server value applies to every player who has no override.

#### Per-Player Settings

`/autopickup setPlayerConfig <targets> <key|all> <true|false|reset> [silent]`

- **Operators** set an override for any player, which beats both the server value and the player's
  own preference. `reset` removes it.
- **Other players** may target only themselves, and only for settings whose `allow_*` key is `true`.
  This sets their own preference, never an override. It is saved, so it lasts across restarts;
  this is how players without the mod choose. A player's preference is simply the last value they
  set, by this command or with the mod's config menu. When the menu's settings replace one set by
  command, the player is told "Your AutoPickup settings were updated from your client".

Keys are the same as above without the `allow_` ones; `all` applies to every setting at once.

> The mod's client also uses a few internal commands (`ap_config_sync`, `check_perm`, `query_global`,
> `query_player`) to sync with the server. They are not meant to be typed.

---

### 📂 Configuration Files

**Server Config:** `config/AutoPickup/global_config.json`

```json
{
   "autoPickup": true,
   "autoPickupBlocks": true,
   "autoPickupBlockXp": true,
   "autoPickupMobLoot": false,
   "autoPickupMobXp": false,
   "autoPickupSplitMobLoot": false,
   "autoPickupSplitMobXp": false,
   "allowMaster": true,
   "allowBlocks": true,
   "allowBlockXp": true,
   "allowMobLoot": true,
   "allowMobXp": true,
   "allowSplitMobLoot": true,
   "allowSplitMobXp": true
}
```

**Client Config:** `config/AutoPickup/client_default.toml` (or per-server profiles in `presets/`)

```toml
# AutoPickup Client Configuration
master = true
blocks = true
blockXp = true
mobLoot = false
mobXp = false
splitMobLoot = false
splitMobXp = false
```

**Player Preferences:** `config/AutoPickup/preferences/<player-uuid>.json`, one file per player
(in singleplayer, `config/AutoPickup/worlds/<world>/preferences/`). Holds only the settings that
player chose, with the mod's config menu or `setPlayerConfig` on themselves:

```json
{
   "mobXp": true
}
```

**Player Overrides:** `config/AutoPickup/player_overrides.json`

```json
{
   "player-uuid-here": {
      "overrideMaster": true,
      "overrideBlocks": null,
      ...
   }
}
```

### Required on 1.12.2

- **MixinBooter** (11.0 or newer) - Provides Mixin on Forge 1.12.2

### Optional But Recommended Client Dependencies

- **Mod Menu** - Access config screen in-game
- **YetAnotherConfigLib (YACL)** - Required for YACL config GUI (Vanilla GUI fallback)

</details>

---

<details>
<summary><h2>✅ Compatibility</h2></summary>

AutoPickup hooks into core Minecraft mechanics and works seamlessly with most mods out of the box.

### 🔧 Explicitly Supported Mods

| Mod                        |   Status   | Notes                                                                               |
|:---------------------------|:----------:|:------------------------------------------------------------------------------------|
| **VeinMiner**              |    Full    | Whole vein chain collected with XP, at any length (see note below)                   |
| **TreeHarvester**          |    Full    | Logs/leaves collected; saplings auto-replanted if enabled                           |
| **Traveler's Backpack**    |    Full    | Items route to backpack filter first (If the Auto Pickup upgrade is there it works) |
| **FallingTree**            |    Full    | Tree items handle the different break modes                                         |
| **Panda's Falling Trees**  |    Full    | Tree items are handled by AutoPickup after fall animation                           |
| **RightClickHarvest**      |    Full    | Right-click crop harvests (including tall sugarcane) picked up automatically        |
| **LiteMiner**              |    Full    | Whole vein chain collected with XP, at any length                                   |
| **FTB Ultimine**           |    Full    | Ultimined blocks, merged drops and right-click crop harvests collected with XP      |
| **Butchery**               |    Full    | Carcasses dropped by player-killed mobs go to the killer as mob loot                 |
| **General Block Breakers** | Compatible | Any mod or mechanic that breaks blocks and attributes the break to the player       |

> **VeinMiner** is handled in one of two ways depending on its version. VeinMiner **2.12.1+** breaks each vein block through the vanilla player path (`ServerPlayerGameMode.destroyBlock`), so AutoPickup catches it automatically like any general block breaker, so no dedicated code needed. Minecraft 26.2 and newer rely on this implicit support alone. Older Minecraft versions also keep AutoPickup's dedicated VeinMiner compatibility mixin, which only acts on VeinMiner 2.12.0 and below. Either way, whole vein chains are collected with XP.

### 📋 Technical Details

AutoPickup intercepts drops at these injection points:

- `Block.dropResources()` - Primary block drop handling
- `ServerPlayerGameMode.destroyBlock()` - Tracks the player's own block break and marks their break as "on the stack," so drops caused synchronously by that break (chain-mining, plant-column collapse) are attributed while independent farm drops are not
- `Level.destroyBlock()` - Non-player breaks from mods/vanilla (chain-miners like LiteMiner, and bamboo/sugarcane/cactus columns collapsing after their base is broken)
- `ServerLevel.addFreshEntity()` - Item entity spawning and falling-block entity tracking (FallingTree and any mod that spawns drops directly)
- `LivingEntity.dropFromLootTable()` - Mob loot generation
- `LivingEntity.die()` - Scopes a player kill so drops spawned directly during the death (equipment, mods like Butchery spawning carcasses from the death event) count as mob loot. The corpse is then tracked until its next tick, so the lead a leashed mob drops then is collected too
- `LivingEntity.dropExperience()` - Mob XP orbs
- `Block.popExperience()` - Block XP orbs
- `ExperienceOrb.award()` - Captures XP spawned directly by block-breaking mods that bypass the vanilla XP pipeline
- `ServerPlayerGameMode.useItemOn()` - Right-click harvesting (sweet berries, jukebox disc ejection, crops via the RightClickHarvest mod, etc.)
- `ItemFrame.hurt()` / `hurtServer()` - Items removed from item frames by left-clicking
- `VehicleEntity.hurt()` / `hurtServer()` - Boats and minecarts broken by a player, with everything stored in them (chest boats, chest and hopper minecarts)
- `Mob.interact()` / `ShearsItem.interactLivingEntity()` - Shearing drops (wool, snow golem pumpkins, mooshroom mushrooms)
- `BrushableBlockEntity.dropContent()` - Brushing suspicious sand/gravel
- `LivingEntity.dropFromEntityInteractLootTable()` - Brushing armadillos for scutes

On **1.12.2**, block and mob drops come from Forge's `HarvestDropsEvent`, `LivingDropsEvent` and `LivingExperienceDropEvent`, and the rest from the 1.12.2 equivalents of the hooks above (`PlayerInteractionManager.tryHarvestBlock()` / `processRightClickBlock()`, `World.destroyBlock()`, `WorldServer.spawnEntity()`, `Block.dropXpOnBlockBreak()`, `EntityItemFrame.attackEntityFrom()`, `EntityMinecart` / `EntityBoat.attackEntityFrom()`, `ItemShears.itemInteractionForEntity()`). `EntityLivingBase.onDeath()` is scoped from its call in `attackEntityFrom()`, so drops that horses, donkeys, llamas and pigs make after the drops event (inventory, chests, saddles) count as mob loot too, and leads dropped by the corpse on its next tick are collected the same way. The mod compatibility above does not apply there.

This broad compatibility means **most mods work automatically** without explicit support.

![MultiBlock Mining](https://github.com/Lukarbonite/AutoPickup/raw/1.21.0-1/assets/MULTI_BLOCK.gif)

</details>

---

<details>
<summary><h2>🎮 Mob Loot Splitting</h2></summary>

When **Split Mob Loot** or **Split Mob XP** is enabled, rewards from mob kills are shared among participants:

### How It Works

1. **Damage Tracking:** The mod tracks the last 10 unique players who damaged each mob
2. **Eligibility Check:** On mob death, only players who:
   - Are online and not spectating
   - Have **Master** enabled
   - Have the specific **Mob Pickup** feature enabled
   - Have the specific **Split** feature enabled
   - Are in the same world as the killer
3. **Distribution:**
   - Items are split evenly; the killer receives any remainder
   - Experience is split evenly; the killer receives any remainder
   - Items that don't fit in inventories are dropped at the mob's location

### Example

Player A (killer), B, and C all damaged a zombie. Settings:

- **Player A:** Master ✅, Mob Loot ✅, Split Mob Loot ✅
- **Player B:** Master ✅, Mob Loot ✅, Split Mob Loot ✅
- **Player C:** Master ✅, Mob Loot ✅, Split Mob Loot ❌

**Result:** Only A and B receive split loot. Player C gets nothing because they disabled splitting.

</details>

---

<details>
<summary><h2>👩‍💻 Developer API</h2></summary>

### Adding as a Dependency

**Gradle:**

```groovy
dependencies {
   compileOnly(files("libs/autopickup-platform-x.x.x.jar"))
}
```

### Using the API

```java
import com.lukarbonite.autopickup.AutoPickupApi;

public class QuestRewards {

   public void giveReward(Player player, List<ItemStack> items, int xp) {
      if (!isModLoaded("autopickup")) {
         // Fallback: manual drops
         items.forEach(stack -> player.dropItem(stack, false));
         player.addExperience(xp);
         return;
      }

      // AutoPickup handles:
      // - Inventory insertion
      // - Traveler's Backpack routing
      // - Config checks (Master, Blocks, etc.)
      List<ItemStack> remaining = AutoPickupApi.tryPickup(player, items);

      // Drop items that didn't fit
      remaining.forEach(stack -> player.dropItem(stack, false));

      // AutoPickup handles:
      // - Mending calculations
      // - Config checks
      AutoPickupApi.tryPickupBlockExperience(player, xp);
   }

   // For mob-related rewards
   public void giveMobReward(Player player, List<ItemStack> loot, int xp) {
      List<ItemStack> remaining = AutoPickupApi.tryPickupFromMob(player, loot);
      remaining.forEach(stack -> player.dropItem(stack, false));

      AutoPickupApi.tryPickupMobExperience(player, xp);
   }
}
```

### API Methods

| Method | Description                                                  |
|:-------|:-------------------------------------------------------------|
| `tryPickup(PlayerEntity, List<ItemStack>)` | Pickup items from blocks (respects Master + Blocks settings) |
| `tryPickupFromMob(PlayerEntity, List<ItemStack>)` | Pickup items from mobs (respects Master + MobLoot settings)  |
| `tryPickupBlockExperience(PlayerEntity, int)` | Give block XP (respects Master + BlockXP settings)           |
| `tryPickupMobExperience(PlayerEntity, int)` | Give mob XP (respects Master + MobXP settings)               |
| `isMasterEnabled(PlayerEntity)` | Check if autopickup is enabled for player                    |
| `isBlocksEnabled(PlayerEntity)` | Check block item pickup setting                              |
| `isBlockXpEnabled(PlayerEntity)` | Check block XP pickup setting                                |
| `isMobLootEnabled(PlayerEntity)` | Check mob loot pickup setting                                |
| `isMobXpEnabled(PlayerEntity)` | Check mob XP pickup setting                                  |

> **Note:** All `try*` methods return lists of items that could not be picked up (full inventory).

</details>

---

<details>
<summary><h2>📜 License</h2></summary>

This project is licensed under the **GNU Affero General Public License v3.0** (AGPL-3.0).

You are free to:
- ✅ Use in modpacks
- ✅ Modify for personal use
- ✅ Distribute modified versions (must also be AGPL-3.0)

See the [LICENSE](LICENSE) file for full details.

</details>
