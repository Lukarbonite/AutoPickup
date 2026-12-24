//! Loads and saves the config files, which have the same names and contents as the Java mod's.

use crate::settings::{self, Choices, Global};
use mod_api::{ConfigFileError, ConfigFiles, ConfigPath};
use std::collections::HashMap;

pub const MOD_ID: &str = "autopickup";
pub const GLOBAL: &str = "autopickup/global_config.json";
const OVERRIDES: &str = "autopickup/player_overrides.json";

pub fn default_global() -> String {
    Global::default().to_json()
}

pub fn save_global(files: &dyn ConfigFiles, global: &Global) -> Result<(), ConfigFileError> {
    write(files, GLOBAL, &global.to_json())
}

/// The saved admin overrides, or `None` if the file is missing or can't be read.
pub fn load_overrides(files: &dyn ConfigFiles) -> Option<HashMap<u128, Choices>> {
    settings::parse_overrides(&read(files, OVERRIDES)?)
}

pub fn save_overrides(files: &dyn ConfigFiles, all: &HashMap<u128, Choices>) -> Result<(), ConfigFileError> {
    write(files, OVERRIDES, &settings::overrides_to_json(all))
}

/// Players' own choices are kept inside the world, one file each.
pub fn load_preferences(files: &dyn ConfigFiles, player: u128) -> Option<Choices> {
    settings::parse_choices(&read(files, &preferences_file(player))?)
}

pub fn save_preferences(files: &dyn ConfigFiles, player: u128, choices: &Choices) -> Result<(), ConfigFileError> {
    write(files, &preferences_file(player), &settings::choices_to_json(choices))
}

fn preferences_file(player: u128) -> String {
    format!("preferences/{}.json", settings::format_uuid(player))
}

fn read(files: &dyn ConfigFiles, file: &str) -> Option<String> {
    let path = ConfigPath::new(file).ok()?;
    files.stat(&path).ok()??;
    String::from_utf8(files.read(&path).ok()?).ok()
}

fn write(files: &dyn ConfigFiles, file: &str, text: &str) -> Result<(), ConfigFileError> {
    files.write(&ConfigPath::new(file)?, text.as_bytes())
}
