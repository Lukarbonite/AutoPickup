//! Who shares a mob's loot and XP, and how it divides.

use crate::settings::Settings;
use crate::toggle::Toggle;
use std::collections::HashMap;

/// How many of a mob's latest attackers can share its drops.
const MAX_ATTACKERS: usize = 10;

/// The players who hit each living mob, most recent first.
#[derive(Default)]
pub struct Attackers(HashMap<u32, Vec<u128>>);

impl Attackers {
    pub fn hit(&mut self, mob: u32, player: u128) {
        let list = self.0.entry(mob).or_default();
        list.retain(|p| *p != player);
        list.insert(0, player);
        list.truncate(MAX_ATTACKERS);
    }

    pub fn of(&self, mob: u32) -> Vec<u128> {
        self.0.get(&mob).cloned().unwrap_or_default()
    }

    pub fn forget(&mut self, mob: u32) {
        self.0.remove(&mob);
    }
}

/// The killer first, then every other attacker who is nearby and shares too.
pub fn participants(
    settings: &Settings,
    killer: u128,
    attackers: &[u128],
    pickup: Toggle,
    split: Toggle,
    is_here: impl Fn(u128) -> bool,
) -> Vec<u128> {
    let mut all = vec![killer];
    if !settings.is_on(killer, split) {
        return all;
    }
    for player in attackers {
        if *player != killer
            && settings.is_on(*player, pickup)
            && settings.is_on(*player, split)
            && is_here(*player)
        {
            all.push(*player);
        }
    }
    all
}

/// Divides `total` evenly; the killer, first in line, also gets what is left over.
pub fn shares(total: u32, count: usize) -> Vec<u32> {
    let count = count.max(1) as u32;
    let mut shares = vec![total / count; count as usize];
    shares[0] += total % count;
    shares
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sharing(players: &[u128]) -> Settings {
        let mut s = Settings::default();
        for p in players {
            let c = s.preferences.entry(*p).or_default();
            c[Toggle::MobLoot.index()] = Some(true);
            c[Toggle::SplitMobLoot.index()] = Some(true);
        }
        s
    }

    fn who(s: &Settings, attackers: &[u128], here: impl Fn(u128) -> bool) -> Vec<u128> {
        participants(s, 1, attackers, Toggle::MobLoot, Toggle::SplitMobLoot, here)
    }

    #[test]
    fn only_attackers_who_share_and_are_here_take_part() {
        let s = sharing(&[1, 2, 4]);
        assert_eq!(who(&s, &[3, 2, 1, 4], |p| p != 4), vec![1, 2]);
    }

    #[test]
    fn nobody_shares_unless_the_killer_does() {
        assert_eq!(who(&sharing(&[2]), &[2], |_| true), vec![1]);
    }

    #[test]
    fn the_leftover_goes_to_the_killer_and_nothing_is_lost() {
        assert_eq!(shares(10, 3), vec![4, 3, 3]);
        assert_eq!(shares(1, 3), vec![1, 0, 0]);
        for total in 0..70 {
            for count in 1..11 {
                assert_eq!(shares(total, count).iter().sum::<u32>(), total);
            }
        }
    }

    #[test]
    fn attackers_are_recent_first_unique_and_capped() {
        let mut a = Attackers::default();
        for p in 0..15 {
            a.hit(7, p);
        }
        a.hit(7, 10);
        assert_eq!(a.of(7).len(), MAX_ATTACKERS);
        assert_eq!(a.of(7)[..3], [10, 14, 13]);
        a.forget(7);
        assert!(a.of(7).is_empty());
    }
}
