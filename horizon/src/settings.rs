//! Works out each player's settings: admin override, then their own choice if allowed, then the server's value.

use crate::toggle::{COUNT, Toggle};
use mod_api::serde_json::{Map, Value};
use std::collections::HashMap;

/// One optional value per setting.
pub type Choices = [Option<bool>; COUNT];

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Source {
    AdminOverride,
    YourSetting,
    ServerDefault,
}

impl Source {
    pub fn label(self) -> &'static str {
        match self {
            Source::AdminOverride => "admin override",
            Source::YourSetting => "your setting",
            Source::ServerDefault => "server default",
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Resolved {
    pub value: bool,
    pub source: Source,
}

/// The server's own values and which settings players may choose for themselves.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Global {
    pub values: [bool; COUNT],
    pub allowed: [bool; COUNT],
}

impl Default for Global {
    fn default() -> Self {
        Self {
            values: Toggle::ALL.map(Toggle::default_value),
            allowed: [true; COUNT],
        }
    }
}

impl Global {
    /// Reads global_config.json. Missing or wrong entries keep their defaults; `None` if it is not a JSON object.
    pub fn parse(text: &str) -> Option<Self> {
        let value: Value = mod_api::serde_json::from_str(text).ok()?;
        let object = value.as_object()?;
        let mut global = Self::default();
        for t in Toggle::ALL {
            if let Some(v) = object.get(t.config_key()).and_then(Value::as_bool) {
                global.values[t.index()] = v;
            }
            if let Some(v) = object.get(t.allow_key()).and_then(Value::as_bool) {
                global.allowed[t.index()] = v;
            }
        }
        Some(global)
    }

    pub fn to_json(&self) -> String {
        let mut lines: Vec<String> = Vec::new();
        for t in Toggle::ALL {
            lines.push(format!("  \"{}\": {}", t.config_key(), self.values[t.index()]));
        }
        for t in Toggle::ALL {
            lines.push(format!("  \"{}\": {}", t.allow_key(), self.allowed[t.index()]));
        }
        format!("{{\n{}\n}}\n", lines.join(",\n"))
    }

    /// Sets a `/autopickup global` key. False if there is no such key.
    pub fn set(&mut self, key: &str, value: bool) -> bool {
        let lower = key.to_ascii_lowercase();
        let (list, name) = match lower.strip_prefix("allow_") {
            Some(name) => (&mut self.allowed, name),
            None => (&mut self.values, lower.as_str()),
        };
        let Some(t) = Toggle::by_key(name) else {
            return false;
        };
        list[t.index()] = value;
        true
    }
}

#[derive(Default)]
pub struct Settings {
    pub global: Global,
    pub overrides: HashMap<u128, Choices>,
    pub preferences: HashMap<u128, Choices>,
}

impl Settings {
    pub fn resolve(&self, player: u128, t: Toggle) -> Resolved {
        let i = t.index();
        if let Some(value) = self.overrides.get(&player).and_then(|c| c[i]) {
            return Resolved { value, source: Source::AdminOverride };
        }
        if self.global.allowed[i]
            && let Some(value) = self.preferences.get(&player).and_then(|c| c[i])
        {
            return Resolved { value, source: Source::YourSetting };
        }
        Resolved { value: self.global.values[i], source: Source::ServerDefault }
    }

    /// Whether `t` is on for the player. Nothing is on while their master toggle is off.
    pub fn is_on(&self, player: u128, t: Toggle) -> bool {
        self.resolve(player, Toggle::Master).value && self.resolve(player, t).value
    }
}

/// Reads one player's preferences file.
pub fn parse_choices(text: &str) -> Option<Choices> {
    let value: Value = mod_api::serde_json::from_str(text).ok()?;
    let object = value.as_object()?;
    Some(Toggle::ALL.map(|t| object.get(t.key()).and_then(Value::as_bool)))
}

pub fn choices_to_json(choices: &Choices) -> String {
    let mut object = Map::new();
    for t in Toggle::ALL {
        if let Some(value) = choices[t.index()] {
            object.insert(t.key().to_owned(), Value::Bool(value));
        }
    }
    pretty(&Value::Object(object))
}

/// Reads player_overrides.json, skipping entries whose name is not a player id.
pub fn parse_overrides(text: &str) -> Option<HashMap<u128, Choices>> {
    let value: Value = mod_api::serde_json::from_str(text).ok()?;
    let mut all = HashMap::new();
    for (id, entry) in value.as_object()? {
        if let (Some(id), Some(entry)) = (parse_uuid(id), entry.as_object()) {
            all.insert(id, Toggle::ALL.map(|t| entry.get(t.override_key()).and_then(Value::as_bool)));
        }
    }
    Some(all)
}

pub fn overrides_to_json(overrides: &HashMap<u128, Choices>) -> String {
    let mut ids: Vec<&u128> = overrides.keys().collect();
    ids.sort();
    let mut object = Map::new();
    for id in ids {
        let choices = &overrides[id];
        if choices.iter().all(Option::is_none) {
            continue;
        }
        let mut entry = Map::new();
        for t in Toggle::ALL {
            entry.insert(t.override_key().to_owned(), choices[t.index()].map_or(Value::Null, Value::Bool));
        }
        object.insert(format_uuid(*id), Value::Object(entry));
    }
    pretty(&Value::Object(object))
}

fn pretty(value: &Value) -> String {
    let mut text = mod_api::serde_json::to_string_pretty(value).unwrap_or_else(|_| "{}".to_owned());
    text.push('\n');
    text
}

pub fn format_uuid(id: u128) -> String {
    let hex = format!("{id:032x}");
    format!("{}-{}-{}-{}-{}", &hex[..8], &hex[8..12], &hex[12..16], &hex[16..20], &hex[20..])
}

pub fn parse_uuid(text: &str) -> Option<u128> {
    let hex: String = text.chars().filter(|c| *c != '-').collect();
    if hex.len() != 32 {
        return None;
    }
    u128::from_str_radix(&hex, 16).ok()
}

#[cfg(test)]
mod tests {
    use super::*;

    const PLAYER: u128 = 0x0123_4567_89ab_cdef_0123_4567_89ab_cdef;

    #[test]
    fn defaults_match_the_java_mod() {
        let s = Settings::default();
        assert!(s.is_on(PLAYER, Toggle::Blocks) && s.is_on(PLAYER, Toggle::BlockXp));
        assert!(!s.is_on(PLAYER, Toggle::MobLoot) && !s.is_on(PLAYER, Toggle::MobXp));
        assert!(!s.is_on(PLAYER, Toggle::SplitMobLoot) && !s.is_on(PLAYER, Toggle::SplitMobXp));
    }

    #[test]
    fn override_beats_preference_beats_server() {
        let mut s = Settings::default();
        let i = Toggle::MobLoot.index();
        s.preferences.entry(PLAYER).or_default()[i] = Some(true);
        assert_eq!(s.resolve(PLAYER, Toggle::MobLoot), Resolved { value: true, source: Source::YourSetting });
        s.overrides.entry(PLAYER).or_default()[i] = Some(false);
        assert_eq!(s.resolve(PLAYER, Toggle::MobLoot), Resolved { value: false, source: Source::AdminOverride });
    }

    #[test]
    fn preference_is_ignored_when_not_allowed() {
        let mut s = Settings::default();
        s.preferences.entry(PLAYER).or_default()[Toggle::Blocks.index()] = Some(false);
        assert!(s.global.set("ALLOW_blocks", false));
        assert_eq!(s.resolve(PLAYER, Toggle::Blocks).source, Source::ServerDefault);
        assert!(s.is_on(PLAYER, Toggle::Blocks));
    }

    #[test]
    fn master_off_turns_everything_off() {
        let mut s = Settings::default();
        assert!(s.global.set("master", false));
        assert!(!s.is_on(PLAYER, Toggle::Blocks));
        assert!(!s.global.set("nonsense", true));
        assert!(!s.global.set("allow_nonsense", true));
    }

    #[test]
    fn files_round_trip() {
        let mut g = Global::default();
        g.set("mobXp", true);
        g.set("allow_blocks", false);
        assert_eq!(Global::parse(&g.to_json()), Some(g));
        assert_eq!(Global::parse("not json"), None);
        assert_eq!(Global::parse("{\"autoPickup\": \"yes\"}"), Some(Global::default()));

        let mut choices = Choices::default();
        choices[Toggle::MobXp.index()] = Some(true);
        assert_eq!(parse_choices(&choices_to_json(&choices)), Some(choices));

        let all = HashMap::from([(PLAYER, choices)]);
        assert_eq!(parse_overrides(&overrides_to_json(&all)), Some(all));
    }

    #[test]
    fn uuids_round_trip() {
        assert_eq!(format_uuid(PLAYER), "01234567-89ab-cdef-0123-456789abcdef");
        assert_eq!(parse_uuid(&format_uuid(PLAYER)), Some(PLAYER));
        assert_eq!(parse_uuid("nope"), None);
    }
}
