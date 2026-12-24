//! `/autopickup`: the status table, the server's settings and per-player settings.

use crate::java_client;
use crate::settings::{Choices, Resolved, Settings};
use crate::toggle::Toggle;
use mod_api::text::TextStyle;
use mod_api::{Command, Text};

pub const ROOT: &str = "autopickup";
/// The operator level that may change the server's settings and other players'.
pub const OP_LEVEL: u8 = 2;

const NAME_WIDTH: usize = 20;
const SERVER_WIDTH: usize = "CLIENT DECIDE (default: OFF)".len();

pub fn usages() -> Vec<Command> {
    vec![
        Command::new("autopickup"),
        Command::new("autopickup gui"),
        Command::op("autopickup global <key:word> <value:boolean>", OP_LEVEL),
        Command::op("autopickup global <key:word> <value:boolean> silent", OP_LEVEL),
        Command::new("autopickup setPlayerConfig <target:players> <key:word> <value:word>"),
        Command::new("autopickup setPlayerConfig <target:players> <key:word> <value:word> silent"),
        Command::new(&format!("{} <mask:integer>", java_client::SYNC)),
    ]
}

/// Every key `/autopickup global` takes.
pub fn global_keys() -> Vec<String> {
    Toggle::ALL.iter().flat_map(|t| [t.key().to_owned(), format!("allow_{}", t.key())]).collect()
}

/// What `setPlayerConfig` suggests for its key.
pub fn player_keys() -> Vec<String> {
    Toggle::ALL.iter().map(|t| t.key().to_owned()).chain(["all".to_owned()]).collect()
}

/// The keys and values that fit the last word of a command being typed.
pub fn suggest(typed: &str) -> Vec<String> {
    let words: Vec<&str> = typed.trim_start_matches('/').split(' ').collect();
    let options = match words.as_slice() {
        [ROOT, "global", _] => global_keys(),
        [ROOT, "setPlayerConfig", _, _] => player_keys(),
        [ROOT, "setPlayerConfig", _, _, _] => ["true", "false", "reset"].map(str::to_owned).to_vec(),
        _ => Vec::new(),
    };
    let last = words.last().map(|w| w.to_ascii_lowercase()).unwrap_or_default();
    options.into_iter().filter(|o| o.to_ascii_lowercase().starts_with(&last)).collect()
}

/// `true`, `false`, or `reset` for back to the server's value.
pub fn parse_value(text: &str) -> Option<Option<bool>> {
    match text.to_ascii_lowercase().as_str() {
        "true" => Some(Some(true)),
        "false" => Some(Some(false)),
        "reset" | "unset" => Some(None),
        _ => None,
    }
}

/// The settings a key names; `all` is every one.
pub fn parse_key(key: &str) -> Vec<Toggle> {
    if key.eq_ignore_ascii_case("all") {
        return Toggle::ALL.to_vec();
    }
    Toggle::by_key(key).into_iter().collect()
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Edit {
    Override,
    Preference,
    Denied,
}

/// Operators set overrides. Anyone else may only change their own settings, and only allowed ones.
pub fn edit_kind(is_op: bool, is_self: bool, allowed: bool) -> Edit {
    match (is_op, is_self && allowed) {
        (true, _) => Edit::Override,
        (false, true) => Edit::Preference,
        (false, false) => Edit::Denied,
    }
}

/// Changes one choice and says whether anything is still set.
pub fn choose(choices: &mut Choices, t: Toggle, value: Option<bool>) -> bool {
    choices[t.index()] = value;
    choices.iter().any(Option::is_some)
}

pub fn colored(text: impl Into<String>, color: &str) -> Text {
    let mut style = TextStyle::default();
    style.color = Some(color.to_owned());
    Text::literal(text).with_style(style)
}

pub fn value_text(value: Option<bool>) -> Text {
    match value {
        Some(true) => colored("true", "green"),
        Some(false) => colored("false", "red"),
        None => colored("RESET", "yellow"),
    }
}

/// The status table. A player also sees their own values and where they come from.
pub fn status(settings: &Settings, viewer: Option<u128>) -> Vec<Text> {
    let header = format!("{:NAME_WIDTH$} | {:SERVER_WIDTH$}", "Feature", "Server");
    let mut lines = vec![
        colored("--- AutoPickup Global Configuration ---", "light_purple"),
        Text::literal(if viewer.is_some() { format!("{header} | You") } else { header.trim_end().to_owned() }),
        colored("-".repeat(NAME_WIDTH + SERVER_WIDTH + if viewer.is_some() { 26 } else { 3 }), "gray"),
    ];
    for t in Toggle::ALL {
        lines.push(row(settings, t, viewer.map(|v| settings.resolve(v, t))));
    }
    lines
}

fn row(settings: &Settings, t: Toggle, viewer: Option<Resolved>) -> Text {
    let value = settings.global.values[t.index()];
    let (before, after) = match settings.global.allowed[t.index()] {
        true => ("CLIENT DECIDE (default: ", ")"),
        false => ("", ""),
    };
    let line = Text::literal(format!("{:NAME_WIDTH$} | ", t.label()))
        .append(colored(before, "aqua"))
        .append(on_off(value))
        .append(colored(after, "aqua"));
    let Some(own) = viewer else {
        return line;
    };
    let used = before.len() + if value { 2 } else { 3 } + after.len();
    line.append(Text::literal(format!("{} | ", " ".repeat(SERVER_WIDTH - used))))
        .append(on_off(own.value))
        .append(colored(format!("{}({})", if own.value { "  " } else { " " }, own.source.label()), "gray"))
}

fn on_off(value: bool) -> Text {
    if value { colored("ON", "green") } else { colored("OFF", "red") }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn players_without_op_only_change_their_own_allowed_settings() {
        assert_eq!(edit_kind(true, false, false), Edit::Override);
        assert_eq!(edit_kind(false, true, true), Edit::Preference);
        assert_eq!(edit_kind(false, true, false), Edit::Denied);
        assert_eq!(edit_kind(false, false, true), Edit::Denied);
    }

    #[test]
    fn keys_and_values_ignore_case() {
        assert_eq!(parse_key("MOBXP"), vec![Toggle::MobXp]);
        assert_eq!(parse_key("All").len(), 7);
        assert!(parse_key("nope").is_empty());
        assert_eq!(parse_value("Reset"), Some(None));
        assert_eq!(parse_value("maybe"), None);
    }

    #[test]
    fn typing_offers_what_fits() {
        assert_eq!(suggest("/autopickup global allow_m"), ["allow_master", "allow_mobLoot", "allow_mobXp"]);
        assert_eq!(suggest("autopickup setPlayerConfig @s all r"), ["reset"]);
        assert_eq!(suggest("autopickup setPlayerConfig Sam ").len(), 8);
        assert!(suggest("give global ").is_empty());
    }

    #[test]
    fn the_table_reads_like_the_java_one() {
        let mut s = Settings::default();
        s.global.set("allow_mobLoot", false);
        s.overrides.entry(1).or_default()[Toggle::MobLoot.index()] = Some(true);
        let lines: Vec<String> = status(&s, Some(1)).iter().map(Text::plain).collect();
        assert_eq!(lines[1], "Feature              | Server                       | You");
        assert_eq!(lines[3], "Master Toggle        | CLIENT DECIDE (default: ON)  | ON  (server default)");
        assert_eq!(lines[6], "Mob Loot             | OFF                          | ON  (admin override)");
        let console: Vec<String> = status(&s, None).iter().map(Text::plain).collect();
        assert_eq!(console[1], "Feature              | Server");
        assert_eq!(console[6], "Mob Loot             | OFF");
    }
}
