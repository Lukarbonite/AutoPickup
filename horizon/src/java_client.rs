//! Lets the Java mod's own screen and toggle key work here. It sends commands and reads the answers from its chat.

use crate::settings::{Choices, Global};
use crate::toggle::Toggle;

/// The Java mod looks for this command to tell whether a server has AutoPickup.
pub const SYNC: &str = "ap_config_sync";
pub const OPEN_SCREEN: &str = "[AP_OPEN_GUI]";
pub const REPLACED: &str = "Your AutoPickup settings were updated from your client";

#[derive(Clone, Debug, PartialEq, Eq)]
pub enum Request {
    /// The player's own settings, as they are in their Java mod.
    Sync(Choices),
    Permission,
    Global,
    Player(String),
    Screen,
}

/// What a typed command asks for, or `None` if it isn't one of the Java mod's.
pub fn parse(command: &str) -> Option<Request> {
    let words: Vec<&str> = command.trim_start_matches('/').split_whitespace().collect();
    match words.as_slice() {
        [SYNC, mask] => {
            let mask: i32 = mask.parse().ok()?;
            Some(Request::Sync(Toggle::ALL.map(|t| Some(mask & (1 << t.index()) != 0))))
        }
        ["autopickup", "check_perm"] => Some(Request::Permission),
        ["autopickup", "query_global"] => Some(Request::Global),
        ["autopickup", "query_player", name] => Some(Request::Player(name.trim_matches('"').to_owned())),
        ["autopickup", "gui"] => Some(Request::Screen),
        _ => None,
    }
}

pub fn permission_reply(is_op: bool) -> String {
    format!("[AP_PERM] {}", i32::from(is_op))
}

pub fn global_reply(global: &Global) -> String {
    let pairs = Toggle::ALL.map(|t| i32::from(global.values[t.index()]) | i32::from(global.allowed[t.index()]) << 1);
    format!("[AP_GLOBAL] {}", pack(pairs))
}

pub fn player_reply(name: &str, overrides: &Choices) -> String {
    let pairs = overrides.map(|value| match value {
        None => 0,
        Some(true) => 1,
        Some(false) => 2,
    });
    format!("[AP_DATA] {name} {}", pack(pairs))
}

fn pack(pairs: [i32; 7]) -> i32 {
    pairs.iter().enumerate().map(|(i, pair)| pair << (i * 2)).sum()
}

/// Whether syncing replaces something the player had set.
pub fn replaces(old: Option<&Choices>, new: &Choices) -> bool {
    old.is_some_and(|old| old.iter().zip(new).any(|(old, new)| old.is_some() && old != new))
}

/// Whether a client with this name could have the Java mod. The game's own client and Horizon's can't.
pub fn could_have_java_mod(brand: &str) -> bool {
    !matches!(brand, "" | "vanilla" | "horizon")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reads_what_the_java_mod_sends() {
        let on = |list: &[Toggle]| Request::Sync(Toggle::ALL.map(|t| Some(list.contains(&t))));
        assert_eq!(parse("ap_config_sync 7"), Some(on(&[Toggle::Master, Toggle::Blocks, Toggle::BlockXp])));
        assert_eq!(parse("ap_config_sync 64"), Some(on(&[Toggle::SplitMobXp])));
        assert_eq!(parse("ap_config_sync 0"), Some(on(&[])));
        assert_eq!(parse("autopickup check_perm"), Some(Request::Permission));
        assert_eq!(parse("autopickup query_global"), Some(Request::Global));
        assert_eq!(parse("autopickup query_player \"Sam\""), Some(Request::Player("Sam".to_owned())));
        for other in ["ap_config_sync", "ap_config_sync x", "autopickup", "autopickup global master true", "say hi", ""] {
            assert_eq!(parse(other), None);
        }
    }

    #[test]
    fn answers_like_the_java_server() {
        assert_eq!(permission_reply(true), "[AP_PERM] 1");
        assert_eq!(permission_reply(false), "[AP_PERM] 0");
        let mut global = Global::default();
        assert_eq!(global_reply(&global), "[AP_GLOBAL] 10943");
        global.set("allow_splitMobXp", false);
        assert_eq!(global_reply(&global), "[AP_GLOBAL] 2751");
        let mut choices = Choices::default();
        assert_eq!(player_reply("Sam", &choices), "[AP_DATA] Sam 0");
        choices[Toggle::Blocks.index()] = Some(false);
        choices[Toggle::MobLoot.index()] = Some(true);
        assert_eq!(player_reply("Sam", &choices), "[AP_DATA] Sam 72");
    }

    #[test]
    fn says_so_only_when_something_set_is_replaced() {
        let new = [Some(true); 7];
        assert!(!replaces(None, &new));
        assert!(!replaces(Some(&Choices::default()), &new));
        assert!(!replaces(Some(&new), &new));
        let mut old = new;
        old[3] = Some(false);
        assert!(replaces(Some(&old), &new));
    }

    #[test]
    fn only_modded_java_clients_are_shown_the_command() {
        assert!(could_have_java_mod("fabric") && could_have_java_mod("neoforge"));
        assert!(!could_have_java_mod("horizon") && !could_have_java_mod("vanilla") && !could_have_java_mod(""));
    }
}
