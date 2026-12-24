//! Remembers whose drop is whose between the moment a player acts and the moment the drop appears.

use std::collections::{HashMap, HashSet};

/// How long a broken block can pass its owner up to the same block above it (sugar cane, bamboo, cactus).
const COLUMN_TICKS: u64 = 8;
/// How many broken blocks are remembered for that.
const COLUMN_MAX: usize = 256;
/// How many ticks a player can pause before their next break starts a new chain.
const CHAIN_PAUSE: u64 = 2;
/// How many blocks of one chain are remembered.
const CHAIN_MAX: usize = 4096;
/// How far outside a broken block its contents can appear.
const BREAK_MARGIN: f64 = 0.3;
/// How far outside a used block (a jukebox, a composter) its item can appear.
const USE_MARGIN: f64 = 1.1;
/// How far from a broken boat or minecart its contents can appear.
const VEHICLE_REACH: f64 = 1.5;
/// Spots are compared in steps this small, so rounding never tells two copies of one apart.
const SPOT_STEPS: f64 = 65536.0;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ActionKind {
    Break,
    Use,
    Vehicle,
}

/// What a player is doing right now.
#[derive(Clone, Debug)]
struct Action {
    player: u128,
    dimension: String,
    min: [f64; 3],
    max: [f64; 3],
    kind: ActionKind,
    /// The block is being taken out right now, so whatever pops off does so because of it.
    removing: bool,
}

type Spot = [i64; 3];

struct Broken<B> {
    player: u128,
    dimension: String,
    pos: [i32; 3],
    block: B,
    tick: u64,
}

struct Attack {
    player: u128,
    dimension: String,
    at: [f64; 3],
}

/// The blocks a player is breaking in one go. Vein and tree mods pile the drops of all of them on one.
struct Chain {
    player: u128,
    dimension: String,
    blocks: HashSet<[i32; 3]>,
    tick: u64,
}

pub struct Owners<B> {
    tick: u64,
    action: Option<Action>,
    attack: Option<Attack>,
    /// Where the game is about to spawn block drops, and whose they are, if anyone's.
    announced: HashMap<String, HashMap<Spot, Option<u128>>>,
    broken: Vec<Broken<B>>,
    chains: Vec<Chain>,
    /// The blocks clicked this tick. Harvest mods can drop a crop after other players have acted.
    clicked: Vec<(u128, String, [i32; 3])>,
}

impl<B> Default for Owners<B> {
    fn default() -> Self {
        Self { tick: 0, action: None, attack: None, announced: HashMap::new(), broken: Vec::new(), chains: Vec::new(), clicked: Vec::new() }
    }
}

impl<B: PartialEq> Owners<B> {
    pub fn begin_block(&mut self, player: u128, dimension: &str, pos: [i32; 3], kind: ActionKind) {
        let margin = if kind == ActionKind::Break { BREAK_MARGIN } else { USE_MARGIN };
        self.action = Some(Action {
            player,
            dimension: dimension.to_owned(),
            min: pos.map(|c| f64::from(c) - margin),
            max: pos.map(|c| f64::from(c) + 1.0 + margin),
            kind,
            removing: kind == ActionKind::Break,
        });
        if kind == ActionKind::Use {
            self.clicked.push((player, dimension.to_owned(), pos));
        }
    }

    /// A player's block is gone: anything that pops off from now on has another cause.
    pub fn block_removed(&mut self, player: u128, dimension: &str, pos: [i32; 3]) {
        if let Some(action) = &mut self.action {
            action.removing = false;
        }
        let tick = self.tick;
        let current = self.chains.iter().position(|c| c.player == player && c.dimension == dimension);
        let chain = match current {
            Some(i) => &mut self.chains[i],
            None => {
                self.chains.retain(|c| c.player != player);
                self.chains.push(Chain { player, dimension: dimension.to_owned(), blocks: HashSet::new(), tick });
                self.chains.last_mut().expect("just added")
            }
        };
        chain.tick = tick;
        if chain.blocks.len() < CHAIN_MAX {
            chain.blocks.insert(pos);
        }
    }

    pub fn attacked_vehicle(&mut self, player: u128, dimension: &str, at: [f64; 3]) {
        self.attack = Some(Attack { player, dimension: dimension.to_owned(), at });
    }

    /// A boat or minecart broke. It counts only if a player hit that same one just now.
    pub fn vehicle_destroyed(&mut self, at: [f64; 3]) {
        let Some(attack) = self.attack.take_if(|a| near(a.at, at, 0.5)) else {
            return;
        };
        self.action = Some(Action {
            player: attack.player,
            dimension: attack.dimension,
            min: at.map(|c| c - VEHICLE_REACH),
            max: at.map(|c| c + VEHICLE_REACH),
            kind: ActionKind::Vehicle,
            removing: false,
        });
    }

    /// The player whose block break is running, for blocks that pop off because of it.
    pub fn breaking(&self, dimension: &str) -> Option<u128> {
        self.action
            .as_ref()
            .filter(|a| a.removing && a.dimension == dimension)
            .map(|a| a.player)
    }

    /// The player who just broke the same block directly below `pos`.
    pub fn column_owner(&self, dimension: &str, pos: [i32; 3], block: &B) -> Option<u128> {
        let below = [pos[0], pos[1] - 1, pos[2]];
        self.broken
            .iter()
            .rev()
            .find(|b| b.pos == below && b.dimension == dimension && b.block == *block)
            .map(|b| b.player)
    }

    pub fn remember_broken(&mut self, player: u128, dimension: &str, pos: [i32; 3], block: B) {
        if self.broken.len() >= COLUMN_MAX {
            self.broken.remove(0);
        }
        self.broken.push(Broken { player, dimension: dimension.to_owned(), pos, block, tick: self.tick });
    }

    /// A block drop is about to appear at `at`, for `owner` or for nobody.
    pub fn announce(&mut self, owner: Option<u128>, dimension: &str, at: [f64; 3]) {
        self.announced.entry(dimension.to_owned()).or_default().insert(spot(at), owner);
    }

    /// Who an item appearing at `at` belongs to. An announced drop is never anyone else's.
    pub fn owner_of_item(&self, dimension: &str, at: [f64; 3]) -> Option<u128> {
        if let Some(owner) = self.announced_at(dimension, at) {
            return owner;
        }
        self.clicked_at(dimension, at)
            .or_else(|| self.acting_at(dimension, at).map(|a| a.player))
            .or_else(|| self.chain_at(dimension, at))
    }

    /// The player who clicked the very block `at` is in.
    fn clicked_at(&self, dimension: &str, at: [f64; 3]) -> Option<u128> {
        let pos = at.map(|c| c.floor() as i32);
        self.clicked.iter().rev().find(|(_, d, p)| *p == pos && d == dimension).map(|(player, ..)| *player)
    }

    fn announced_at(&self, dimension: &str, at: [f64; 3]) -> Option<Option<u128>> {
        self.announced.get(dimension)?.get(&spot(at)).copied()
    }

    /// The player breaking blocks this very tick, if one of the chain stood at `at`.
    fn chain_at(&self, dimension: &str, at: [f64; 3]) -> Option<u128> {
        let near: Vec<[i32; 3]> = (0..8)
            .map(|corner| {
                std::array::from_fn(|i| {
                    let side = if corner >> i & 1 == 0 { -BREAK_MARGIN } else { BREAK_MARGIN };
                    (at[i] + side).floor() as i32
                })
            })
            .collect();
        self.chains
            .iter()
            .filter(|c| c.tick == self.tick && c.dimension == dimension)
            .find(|c| near.iter().any(|pos| c.blocks.contains(pos)))
            .map(|c| c.player)
    }

    /// Who an orb appearing at `at` belongs to: only breaking a block gives block XP.
    pub fn owner_of_orb(&self, dimension: &str, at: [f64; 3]) -> Option<u128> {
        if let Some(owner) = self.announced_at(dimension, at) {
            return owner;
        }
        self.acting_at(dimension, at)
            .filter(|a| a.kind == ActionKind::Break)
            .map(|a| a.player)
            .or_else(|| self.chain_at(dimension, at))
    }

    fn acting_at(&self, dimension: &str, at: [f64; 3]) -> Option<&Action> {
        self.action
            .as_ref()
            .filter(|a| a.dimension == dimension && (0..3).all(|i| (a.min[i]..=a.max[i]).contains(&at[i])))
    }

    /// Ends everything that only lasts while the player's action runs.
    pub fn end_actions(&mut self) {
        self.action = None;
        self.attack = None;
        self.announced.clear();
        self.clicked.clear();
    }

    pub fn end_tick(&mut self) {
        self.end_actions();
        self.tick += 1;
        let oldest = self.tick.saturating_sub(COLUMN_TICKS);
        self.broken.retain(|b| b.tick >= oldest);
        let tick = self.tick;
        self.chains.retain(|c| c.tick + CHAIN_PAUSE >= tick);
    }
}

fn spot(at: [f64; 3]) -> Spot {
    at.map(|c| (c * SPOT_STEPS).round() as i64)
}

fn near(a: [f64; 3], b: [f64; 3], reach: f64) -> bool {
    (0..3).all(|i| (a[i] - b[i]).abs() <= reach)
}

#[cfg(test)]
mod tests {
    use super::*;

    const A: u128 = 1;
    const B: u128 = 2;
    const WORLD: &str = "minecraft:overworld";

    fn owners() -> Owners<&'static str> {
        Owners::default()
    }

    #[test]
    fn an_announced_drop_matches_only_its_exact_spot() {
        let mut o = owners();
        o.announce(Some(A), WORLD, [1.25, 64.5, 1.75]);
        assert_eq!(o.owner_of_item(WORLD, [1.3, 64.5, 1.75]), None);
        assert_eq!(o.owner_of_item("minecraft:the_nether", [1.25, 64.5, 1.75]), None);
        assert_eq!(o.owner_of_item(WORLD, [1.25, 64.5, 1.75]), Some(A));
        o.end_tick();
        assert_eq!(o.owner_of_item(WORLD, [1.25, 64.5, 1.75]), None);
    }

    #[test]
    fn a_farm_running_in_the_same_tick_keeps_its_drops() {
        let mut o = owners();
        o.begin_block(A, WORLD, [0, 64, 0], ActionKind::Break);
        assert_eq!(o.breaking(WORLD), Some(A));
        o.block_removed(A, WORLD, [0, 64, 0]);
        assert_eq!(o.breaking(WORLD), None);
        o.begin_block(A, WORLD, [0, 64, 0], ActionKind::Use);
        o.announce(None, WORLD, [1.5, 64.5, 0.5]);
        assert_eq!(o.owner_of_item(WORLD, [1.5, 64.5, 0.5]), None);
        assert_eq!(o.owner_of_item(WORLD, [0.5, 65.1, 0.5]), Some(A));
    }

    #[test]
    fn a_broken_chest_spills_to_its_breaker_and_a_farm_beside_it_does_not() {
        let mut o = owners();
        o.begin_block(A, WORLD, [10, 64, 10], ActionKind::Break);
        assert_eq!(o.owner_of_item(WORLD, [10.4, 64.6, 10.5]), Some(A));
        assert_eq!(o.owner_of_item(WORLD, [14.5, 64.6, 10.5]), None);
        o.end_tick();
        assert_eq!(o.owner_of_item(WORLD, [10.4, 64.6, 10.5]), None);
    }

    #[test]
    fn two_players_harvesting_at_once_each_get_their_own_crop() {
        let mut o = owners();
        o.begin_block(A, WORLD, [0, 64, 0], ActionKind::Use);
        o.begin_block(B, WORLD, [1, 64, 0], ActionKind::Use);
        assert_eq!(o.owner_of_item(WORLD, [0.5, 64.5, 0.5]), Some(A));
        assert_eq!(o.owner_of_item(WORLD, [1.5, 64.5, 0.5]), Some(B));
        assert_eq!(o.owner_of_item("minecraft:the_nether", [0.5, 64.5, 0.5]), None);
        o.announce(None, WORLD, [0.5, 64.2, 0.5]);
        assert_eq!(o.owner_of_item(WORLD, [0.5, 64.2, 0.5]), None);
        o.end_tick();
        assert_eq!(o.owner_of_item(WORLD, [0.5, 64.5, 0.5]), None);
    }

    #[test]
    fn a_vein_piled_on_its_first_block_belongs_to_the_miner() {
        let mut o = owners();
        for x in 0..600 {
            o.block_removed(A, WORLD, [x, 64, 0]);
            if x % 32 == 0 {
                o.end_tick();
            }
        }
        assert_eq!(o.owner_of_item(WORLD, [0.7, 64.3, 0.4]), Some(A));
        assert_eq!(o.owner_of_orb(WORLD, [0.5, 64.5, 0.5]), Some(A));
        assert_eq!(o.owner_of_item(WORLD, [0.5, 67.5, 0.5]), None);
        o.announce(None, WORLD, [0.5, 64.0, 0.5]);
        assert_eq!(o.owner_of_orb(WORLD, [0.5, 64.0, 0.5]), None);
        o.end_tick();
        assert_eq!(o.owner_of_item(WORLD, [0.7, 64.3, 0.4]), None);
        for _ in 0..=CHAIN_PAUSE {
            o.end_tick();
        }
        o.block_removed(A, WORLD, [900, 64, 0]);
        assert_eq!(o.owner_of_item(WORLD, [0.7, 64.3, 0.4]), None);
    }

    #[test]
    fn using_a_block_gives_its_items_but_no_xp() {
        let mut o = owners();
        o.begin_block(A, WORLD, [0, 64, 0], ActionKind::Use);
        assert_eq!(o.owner_of_item(WORLD, [0.5, 65.0, 0.5]), Some(A));
        assert_eq!(o.owner_of_orb(WORLD, [0.5, 64.5, 0.5]), None);
        assert_eq!(o.breaking(WORLD), None);
        o.begin_block(A, WORLD, [0, 64, 0], ActionKind::Break);
        assert_eq!(o.owner_of_orb(WORLD, [0.5, 64.5, 0.5]), Some(A));
        assert_eq!(o.breaking(WORLD), Some(A));
    }

    #[test]
    fn a_vehicle_needs_a_hit_on_that_vehicle() {
        let mut o = owners();
        o.vehicle_destroyed([5.0, 63.0, 5.0]);
        assert_eq!(o.owner_of_item(WORLD, [5.0, 63.0, 5.0]), None);
        o.attacked_vehicle(B, WORLD, [5.0, 63.0, 5.0]);
        o.vehicle_destroyed([20.0, 63.0, 5.0]);
        assert_eq!(o.owner_of_item(WORLD, [20.0, 63.0, 5.0]), None);
        o.vehicle_destroyed([5.0, 63.0, 5.0]);
        assert_eq!(o.owner_of_item(WORLD, [5.4, 63.3, 4.8]), Some(B));
    }

    #[test]
    fn a_column_passes_its_owner_up_until_it_goes_quiet() {
        let mut o = owners();
        o.remember_broken(A, WORLD, [0, 64, 0], "bamboo");
        for y in 65..80 {
            o.end_tick();
            assert_eq!(o.column_owner(WORLD, [0, y, 0], &"bamboo"), Some(A), "at {y}");
            o.remember_broken(A, WORLD, [0, y, 0], "bamboo");
        }
        assert_eq!(o.column_owner(WORLD, [0, 80, 0], &"cactus"), None);
        assert_eq!(o.column_owner(WORLD, [1, 80, 0], &"bamboo"), None);
        for _ in 0..=COLUMN_TICKS {
            o.end_tick();
        }
        assert_eq!(o.column_owner(WORLD, [0, 80, 0], &"bamboo"), None);
    }

    #[test]
    fn remembered_blocks_stay_bounded() {
        let mut o = owners();
        for x in 0..2000 {
            o.remember_broken(A, WORLD, [x, 64, 0], "stone");
        }
        assert_eq!(o.broken.len(), COLUMN_MAX);
    }
}
