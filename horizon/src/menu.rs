//! The `/autopickup gui` menu. It is made of the game's own dialogs, so players don't need the mod to use it.

use crate::settings::{Choices, Global, Settings, Source, format_uuid, parse_uuid};
use crate::toggle::Toggle;
use mod_api::{Compound, Tag};

const WIDTH: i32 = 300;
const NOTHING_TO_CHANGE: &str = "There is nothing here you can change.";

/// A button of the menu, as the player's game names it when it is pressed.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Button {
    Menu,
    Own,
    SaveOwn,
    ResetOwn,
    Server,
    SaveServer,
    Players,
    Player,
    SavePlayer,
}

impl Button {
    const ALL: [(Button, &'static str); 9] = [
        (Button::Menu, "autopickup:menu"),
        (Button::Own, "autopickup:own"),
        (Button::SaveOwn, "autopickup:save_own"),
        (Button::ResetOwn, "autopickup:reset_own"),
        (Button::Server, "autopickup:server"),
        (Button::SaveServer, "autopickup:save_server"),
        (Button::Players, "autopickup:players"),
        (Button::Player, "autopickup:player"),
        (Button::SavePlayer, "autopickup:save_player"),
    ];

    pub fn by_id(id: &str) -> Option<Self> {
        Self::ALL.iter().find(|(_, own)| *own == id).map(|(button, _)| *button)
    }

    fn id(self) -> &'static str {
        Self::ALL[self as usize].1
    }

    /// Whether only operators may press it.
    pub fn needs_op(self) -> bool {
        !matches!(self, Button::Menu | Button::Own | Button::SaveOwn | Button::ResetOwn)
    }
}

/// What the server lets players do with a setting.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
struct Rule {
    id: &'static str,
    label: &'static str,
    color: &'static str,
    value: bool,
    allowed: bool,
}

const RULES: [Rule; 4] = [
    Rule { id: "on", label: "ON", color: "green", value: true, allowed: false },
    Rule { id: "off", label: "OFF", color: "red", value: false, allowed: false },
    Rule { id: "decide_on", label: "CLIENT DECIDE (default: ON)", color: "aqua", value: true, allowed: true },
    Rule { id: "decide_off", label: "CLIENT DECIDE (default: OFF)", color: "aqua", value: false, allowed: true },
];

const OVERRIDES: [(&str, &str, &str, Option<bool>); 3] = [
    ("none", "No override", "gray", None),
    ("on", "ON", "green", Some(true)),
    ("off", "OFF", "red", Some(false)),
];

/// Whether players may change `t` themselves: the server allows it and no admin has set it for them.
fn is_open(settings: &Settings, player: u128, t: Toggle) -> bool {
    settings.global.allowed[t.index()] && settings.resolve(player, t).source != Source::AdminOverride
}

/// The first page, which leads to the others.
pub fn menu(is_op: bool, note: Option<&str>) -> Compound {
    let mut buttons = vec![
        button("My Settings", Button::Own, &[]),
        button("Use Server Defaults", Button::ResetOwn, &[]),
    ];
    if is_op {
        buttons.push(button("Server Settings", Button::Server, &[]));
        buttons.push(button("Player Settings", Button::Players, &[]));
    }
    list("AutoPickup", notes(note), buttons, map([("label", text("Done"))]))
}

/// The player's own settings. Those they may not change are only listed.
pub fn own(settings: &Settings, player: u128) -> Compound {
    let mut body = Vec::new();
    let mut inputs = Vec::new();
    let mut sent = Vec::new();
    for t in Toggle::ALL {
        let now = settings.resolve(player, t);
        if is_open(settings, player, t) {
            inputs.push(map([
                ("type", text("minecraft:boolean")),
                ("key", text(t.key())),
                ("label", text(t.label())),
                ("initial", flag(now.value)),
            ]));
            sent.push((before(t), flag(now.value)));
        } else {
            let why = if now.source == Source::AdminOverride { "admin override" } else { "set by the server" };
            let value = if now.value { "ON" } else { "OFF" };
            body.push(line(&format!("{}: {value} ({why})", t.label()), "gray"));
        }
    }
    if inputs.is_empty() {
        body.insert(0, line(NOTHING_TO_CHANGE, "yellow"));
        return page("AutoPickup: My Settings", body, [
            ("type", text("minecraft:notice")),
            ("action", button("Back", Button::Menu, &[])),
        ]);
    }
    form("AutoPickup: My Settings", body, inputs, button("Save", Button::SaveOwn, &sent), Button::Menu)
}

pub fn server(global: &Global) -> Compound {
    let mut inputs = Vec::new();
    let mut sent = Vec::new();
    for t in Toggle::ALL {
        let i = t.index();
        let now = RULES
            .iter()
            .find(|r| (r.value, r.allowed) == (global.values[i], global.allowed[i]))
            .map_or("", |r| r.id);
        inputs.push(choice(t, now, RULES.iter().map(|r| (r.id, r.label, r.color))));
        sent.push((before(t), text(now)));
    }
    let save = button("Save", Button::SaveServer, &sent);
    form("AutoPickup: Server Settings", Vec::new(), inputs, save, Button::Menu)
}

/// One button for each player online.
pub fn players(online: &[(u128, String)], note: Option<&str>) -> Compound {
    let mut body = notes(note);
    body.push(line("These override the player's own settings.", "gray"));
    let buttons = online
        .iter()
        .map(|(id, name)| button(name, Button::Player, &[("player".to_owned(), text(&format_uuid(*id)))]))
        .collect();
    list("AutoPickup: Player Settings", body, buttons, button("Back", Button::Menu, &[]))
}

pub fn player(choices: &Choices, id: u128, name: &str) -> Compound {
    let mut inputs = Vec::new();
    let mut sent = vec![("player".to_owned(), text(&format_uuid(id)))];
    for t in Toggle::ALL {
        let now = OVERRIDES.iter().find(|o| o.3 == choices[t.index()]).map_or("", |o| o.0);
        inputs.push(choice(t, now, OVERRIDES.iter().map(|o| (o.0, o.1, o.2))));
        sent.push((before(t), text(now)));
    }
    let save = button("Save", Button::SavePlayer, &sent);
    form(&format!("AutoPickup: {name}"), Vec::new(), inputs, save, Button::Players)
}

/// The player a button is about.
pub fn target(sent: Option<&Tag>) -> Option<u128> {
    parse_uuid(&string(sent?.get("player")?)?)
}

/// What a player changed about their own settings, without what they may not change.
pub fn own_changes(settings: &Settings, player: u128, sent: Option<&Tag>) -> Vec<(Toggle, Option<bool>)> {
    changed(sent)
        .filter(|(t, _)| is_open(settings, player, *t))
        .filter_map(|(t, value)| match value {
            Tag::Byte(b) => Some((t, Some(*b != 0))),
            _ => None,
        })
        .collect()
}

/// The settings that go back to the server's value.
pub fn own_reset(settings: &Settings, player: u128) -> Vec<(Toggle, Option<bool>)> {
    Toggle::ALL.into_iter().filter(|t| is_open(settings, player, *t)).map(|t| (t, None)).collect()
}

/// Puts the changes from the server page into `global`. False if there are none.
pub fn change_server(global: &mut Global, sent: Option<&Tag>) -> bool {
    let mut any = false;
    for (t, value) in changed(sent) {
        if let Some(rule) = string(value).and_then(|id| RULES.iter().find(|r| r.id == id)) {
            global.values[t.index()] = rule.value;
            global.allowed[t.index()] = rule.allowed;
            any = true;
        }
    }
    any
}

pub fn override_changes(sent: Option<&Tag>) -> Vec<(Toggle, Option<bool>)> {
    changed(sent)
        .filter_map(|(t, value)| {
            let id = string(value)?;
            OVERRIDES.iter().find(|o| o.0 == id).map(|o| (t, o.3))
        })
        .collect()
}

/// The settings that no longer hold what the page showed, so saving never undoes someone else's change.
fn changed(sent: Option<&Tag>) -> impl Iterator<Item = (Toggle, &Tag)> {
    Toggle::ALL.into_iter().filter_map(move |t| {
        let sent = sent?;
        let now = sent.get(t.key())?;
        (sent.get(&before(t))? != now).then_some((t, now))
    })
}

fn before(t: Toggle) -> String {
    format!("before_{}", t.key())
}

/// A page of settings. Save and Cancel stay in view however long the page is.
fn form(title: &str, body: Vec<Tag>, inputs: Vec<Tag>, save: Tag, back: Button) -> Compound {
    page(title, body, [
        ("type", text("minecraft:confirmation")),
        ("inputs", Tag::List(inputs)),
        ("yes", save),
        ("no", button("Cancel", back, &[])),
    ])
}

/// A page of buttons.
fn list(title: &str, body: Vec<Tag>, buttons: Vec<Tag>, exit: Tag) -> Compound {
    page(title, body, [
        ("type", text("minecraft:multi_action")),
        ("actions", Tag::List(buttons)),
        ("exit_action", exit),
    ])
}

fn page<const N: usize>(title: &str, body: Vec<Tag>, rest: [(&str, Tag); N]) -> Compound {
    let mut all: Compound = rest.into_iter().map(|(key, value)| (key.into(), value)).collect();
    all.insert("title".into(), text(title));
    all.insert("body".into(), Tag::List(body));
    all
}

/// A button that sends its id, the page's values and `sent` to the server.
fn button(label: &str, press: Button, sent: &[(String, Tag)]) -> Tag {
    let action = map([
        ("type", text("minecraft:dynamic/custom")),
        ("id", text(press.id())),
        ("additions", Tag::compound(sent.iter().map(|(key, value)| (key.as_str(), value.clone())))),
    ]);
    map([("label", text(label)), ("action", action)])
}

fn choice<'a>(t: Toggle, now: &str, options: impl Iterator<Item = (&'a str, &'a str, &'a str)>) -> Tag {
    let options = options
        .map(|(id, label, color)| {
            map([("id", text(id)), ("display", colored(label, color)), ("initial", flag(id == now))])
        })
        .collect();
    map([
        ("type", text("minecraft:single_option")),
        ("key", text(t.key())),
        ("label", text(t.label())),
        ("width", Tag::Int(WIDTH)),
        ("options", Tag::List(options)),
    ])
}

fn notes(note: Option<&str>) -> Vec<Tag> {
    note.map(|n| line(n, "green")).into_iter().collect()
}

fn line(content: &str, color: &str) -> Tag {
    map([
        ("type", text("minecraft:plain_message")),
        ("contents", colored(content, color)),
        ("width", Tag::Int(WIDTH)),
    ])
}

fn colored(content: &str, color: &str) -> Tag {
    map([("text", text(content)), ("color", text(color))])
}

fn map<const N: usize>(entries: [(&str, Tag); N]) -> Tag {
    Tag::compound(entries)
}

fn text(value: &str) -> Tag {
    Tag::String(value.into())
}

fn flag(value: bool) -> Tag {
    Tag::Byte(i8::from(value))
}

fn string(tag: &Tag) -> Option<String> {
    match tag {
        Tag::String(s) => Some(s.to_string_lossy()),
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const SAM: u128 = 7;

    /// What the game sends when Save is pressed, with some inputs changed by the player.
    fn save(page: &Compound, changes: &[(&str, Tag)]) -> Tag {
        let button = page.get(&"yes".into()).expect("no Save button");
        let mut sent = button.get("action").and_then(|a| a.get("additions")).cloned().expect("no additions");
        let Tag::Compound(fields) = &mut sent else {
            panic!("additions are not a compound");
        };
        if let Some(Tag::List(inputs)) = page.get(&"inputs".into()) {
            for input in inputs {
                let key = string(input.get("key").unwrap()).unwrap();
                let value = match input.get("options") {
                    Some(Tag::List(options)) => {
                        options.iter().find(|o| o.get("initial") == Some(&flag(true))).unwrap().get("id").cloned()
                    }
                    _ => input.get("initial").cloned(),
                };
                fields.insert(key.as_str().into(), value.unwrap());
            }
        }
        for (key, value) in changes {
            fields.insert((*key).into(), value.clone());
        }
        sent
    }

    #[test]
    fn every_button_has_its_own_id() {
        for (button, id) in Button::ALL {
            assert_eq!(button.id(), id);
            assert_eq!(Button::by_id(id), Some(button));
        }
        assert_eq!(Button::by_id("other:own"), None);
        assert!(Button::Server.needs_op() && Button::SavePlayer.needs_op() && !Button::SaveOwn.needs_op());
    }

    #[test]
    fn saving_own_settings_sends_only_what_changed() {
        let s = Settings::default();
        let page = own(&s, SAM);
        assert_eq!(own_changes(&s, SAM, Some(&save(&page, &[]))), []);
        let sent = save(&page, &[("mobXp", flag(true)), ("blocks", flag(false))]);
        let expected = [(Toggle::Blocks, Some(false)), (Toggle::MobXp, Some(true))];
        assert_eq!(own_changes(&s, SAM, Some(&sent)), expected);
    }

    #[test]
    fn locked_settings_cannot_be_changed_even_by_a_made_up_click() {
        let mut s = Settings::default();
        let sent = save(&own(&s, SAM), &[("mobXp", flag(true)), ("blocks", flag(false))]);
        s.global.set("allow_mobXp", false);
        s.overrides.entry(SAM).or_default()[Toggle::Blocks.index()] = Some(true);
        assert_eq!(own_changes(&s, SAM, Some(&sent)), []);
        assert_eq!(own_reset(&s, SAM).len(), 5);
        assert_eq!(own_changes(&s, SAM, None), []);
    }

    #[test]
    fn a_player_with_everything_locked_still_gets_a_page() {
        let mut s = Settings::default();
        s.global.allowed = [false; 7];
        let page = own(&s, SAM);
        assert_eq!(page.get(&"type".into()), Some(&text("minecraft:notice")));
    }

    #[test]
    fn only_operators_see_the_admin_pages() {
        let labels = |is_op| match menu(is_op, None).get(&"actions".into()) {
            Some(Tag::List(actions)) => actions.len(),
            _ => 0,
        };
        assert_eq!((labels(false), labels(true)), (2, 4));
    }

    #[test]
    fn the_server_page_keeps_what_was_not_touched() {
        let shown = Global::default();
        let page = server(&shown);
        let mut global = shown.clone();
        assert!(!change_server(&mut global, Some(&save(&page, &[]))));
        assert_eq!(global, shown);
        global.set("mobXp", true);
        assert!(change_server(&mut global, Some(&save(&page, &[("blocks", text("off"))]))));
        let i = Toggle::Blocks.index();
        assert_eq!((global.values[i], global.allowed[i]), (false, false));
        assert!(global.values[Toggle::MobXp.index()]);
        assert!(!change_server(&mut global, Some(&save(&page, &[("blocks", text("nonsense"))]))));
    }

    #[test]
    fn overrides_can_be_set_and_cleared() {
        let mut choices = Choices::default();
        choices[Toggle::MobLoot.index()] = Some(true);
        let page = player(&choices, SAM, "Sam");
        let sent = save(&page, &[("mobLoot", text("none")), ("master", text("off"))]);
        assert_eq!(target(Some(&sent)), Some(SAM));
        assert_eq!(override_changes(Some(&sent)), [(Toggle::Master, Some(false)), (Toggle::MobLoot, None)]);
    }
}
