//! Holds XP for a moment, so a tool takes its damage before Mending repairs it.

use std::collections::HashMap;

/// Ticks without new XP before a player gets what is waiting.
const RELEASE_TICKS: u8 = 2;

struct Waiting {
    points: u32,
    ticks: u8,
}

#[derive(Default)]
pub struct XpCache(HashMap<u128, Waiting>);

impl XpCache {
    pub fn add(&mut self, player: u128, points: u32) {
        if points == 0 {
            return;
        }
        let waiting = self.0.entry(player).or_insert(Waiting { points: 0, ticks: 0 });
        waiting.points = waiting.points.saturating_add(points);
        waiting.ticks = RELEASE_TICKS;
    }

    /// Counts one tick and takes out what is ready.
    pub fn tick(&mut self) -> Vec<(u128, u32)> {
        for waiting in self.0.values_mut() {
            waiting.ticks = waiting.ticks.saturating_sub(1);
        }
        self.0.extract_if(|_, w| w.ticks == 0).map(|(player, w)| (player, w.points)).collect()
    }

    /// Takes out everything a player is owed, for when they leave.
    pub fn take(&mut self, player: u128) -> Option<u32> {
        self.0.remove(&player).map(|w| w.points)
    }

    pub fn take_all(&mut self) -> Vec<(u128, u32)> {
        self.0.drain().map(|(player, w)| (player, w.points)).collect()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn xp_comes_out_once_after_the_delay() {
        let mut xp = XpCache::default();
        xp.add(1, 3);
        assert!(xp.tick().is_empty());
        assert_eq!(xp.tick(), vec![(1, 3)]);
        assert!(xp.tick().is_empty());
    }

    #[test]
    fn more_xp_restarts_the_wait_and_adds_up() {
        let mut xp = XpCache::default();
        xp.add(1, 3);
        xp.tick();
        xp.add(1, 4);
        assert!(xp.tick().is_empty());
        assert_eq!(xp.tick(), vec![(1, 7)]);
    }

    #[test]
    fn a_leaving_player_takes_theirs_only() {
        let mut xp = XpCache::default();
        xp.add(1, 3);
        xp.add(2, 5);
        xp.add(3, 0);
        assert_eq!(xp.take(1), Some(3));
        assert_eq!(xp.take(1), None);
        assert_eq!(xp.take_all(), vec![(2, 5)]);
    }
}
