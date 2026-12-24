//! AutoPickup for Horizon: what your own actions drop goes straight to your inventory.

mod command;
mod files;
mod java_client;
mod menu;
mod owners;
mod pickup;
mod settings;
mod share;
mod toggle;
mod xp;

use command::Edit;
use java_client::Request;
use menu::Button;
use mod_api::{
    AttackEntityEvent, BlockDropsEvent, BreakBlockEvent, Config, ConfigKind, ConfigLoadingEvent, ConfigReloadingEvent,
    CommandArgumentValue, CommandSource, Compound, CustomClickActionEvent,
    EntityJoinLevelEvent, EntityLeaveLevelEvent, Flow, Hooks, HostSide, ItemStack,
    LevelDimension, LevelHost, LevelRandomHost, LivingDamagePostEvent, LivingDropsEvent, LivingExperienceDropEvent, LootDropsEvent,
    PlayerDestroyedBlockEvent, PlayerCommandEvent, PlayerCommandsSentEvent, PlayerLeavingEvent, PlayerLoggedInEvent, PlayerRef, RegisterCommandsEvent, RegisterConfigsEvent, Registrar,
    RegistrationContext, RightClickBlockEvent, RunModCommandEvent, ServerAboutToStartEvent, ServerHost,
    ServerStoppingEvent, ServerTickEvent, ServerTickPhase, SettingSpec, Suggestion, TabCompleteEvent, Tag, Text, VehicleDestroyEvent,
};
use owners::{ActionKind, Owners};
use pickup::{able_player, collect, give_xp};
use settings::{Global, Settings};
use share::Attackers;
use std::collections::{HashMap, HashSet};
use std::sync::{Mutex, MutexGuard, PoisonError};
use toggle::Toggle;
use xp::XpCache;

/// How often the single player owner's choices are read from the mod's settings page, in ticks.
const PAGE_TICKS: u64 = 20;
/// The pickup delay of the fake items the game shows for `/give`, which nobody can pick up.
const NEVER_PICKED_UP: i32 = 32767;

#[derive(Default)]
struct State {
    settings: Settings,
    owners: Owners<String>,
    attackers: Attackers,
    /// Hits whose attacker is still only an entity id: the mob, then the attacker.
    hits: Vec<(u32, u32)>,
    xp: XpCache,
    /// Who is online, by name.
    names: HashMap<u128, String>,
    /// The players whose client has the Java mod.
    java_clients: HashSet<u128>,
    ticks: u64,
}

#[derive(Default)]
pub struct Mod(Mutex<State>);

#[mod_api::horizon_mod]
impl Hooks for Mod {
    fn register(&self, registrar: &mut dyn Registrar, _: &RegistrationContext) {
        for t in Toggle::ALL {
            let label = format!("autopickup.setting.{}", t.page_key());
            let mut spec = SettingSpec::toggle(t.page_key(), label.clone(), t.default_value());
            spec.tooltip = Some(format!("{label}.tooltip"));
            if let Err(e) = registrar.register_setting(spec) {
                log::warn!("AutoPickup: no settings page entry for {}: {e:?}", t.key());
            }
        }
    }

    fn register_configs(&self, _: HostSide<'_>, event: &mut RegisterConfigsEvent<'_>) {
        event.configs.push(Config::new(files::MOD_ID, ConfigKind::Common, &files::default_global()).file(files::GLOBAL));
    }

    fn config_loading(&self, _: HostSide<'_>, event: &mut ConfigLoadingEvent<'_>) {
        self.read_global(&event.config.mod_id, &event.config.file, &event.config.text);
    }

    fn config_reloading(&self, _: HostSide<'_>, event: &mut ConfigReloadingEvent<'_>) {
        self.read_global(&event.config.mod_id, &event.config.file, &event.config.text);
    }

    fn server_about_to_start(&self, host: &mut dyn ServerHost, _: &mut ServerAboutToStartEvent) {
        let overrides = files::load_overrides(host.config_files()).unwrap_or_default();
        let mut state = self.state();
        let global = state.settings.global.clone();
        *state = State::default();
        state.settings.global = global;
        state.settings.overrides = overrides;
    }

    fn server_stopping(&self, host: &mut dyn ServerHost, _: &mut ServerStoppingEvent) {
        let owed = self.state().xp.take_all();
        for (player, points) in owed {
            give_xp(host, player, points);
        }
    }

    fn player_logged_in(&self, host: &mut dyn ServerHost, event: &mut PlayerLoggedInEvent<'_>) {
        let saved = files::load_preferences(host.world_data_files(), event.player);
        let page = page_choices(host, event.player);
        if let Some(choices) = page.or(saved) {
            self.state().settings.preferences.insert(event.player, choices);
        }
        self.state().names.insert(event.player, event.name.to_owned());
        // The client is only known now, so anyone who can't use the Java mod's command gets a list without it.
        if let Some(player) = host.player(event.player)
            && !self.could_have_java_mod(host, player)
            && let Err(e) = host.player_resend_command_tree(player)
        {
            log::warn!("AutoPickup: could not hide the Java mod's command: {e:?}");
        }
    }

    fn player_leaving(&self, host: &mut dyn ServerHost, event: &mut PlayerLeavingEvent<'_>) {
        let player = event.player;
        let owed = self.state().xp.take(player);
        if let Some(points) = owed {
            give_xp(host, player, points);
        }
        let mut state = self.state();
        state.settings.preferences.remove(&player);
        state.names.remove(&player);
        state.java_clients.remove(&player);
    }

    // Last, because tree mods fell the rest of a tree at the end of the tick.
    #[listener(priority = -100)]
    fn server_tick(&self, host: &mut dyn ServerHost, event: &mut ServerTickEvent<'_>) {
        if !matches!(event.phase, ServerTickPhase::ServerTickEnd { .. }) {
            return;
        }
        let (ready, read_page) = {
            let mut state = self.state();
            state.owners.end_tick();
            state.ticks += 1;
            (state.xp.tick(), state.ticks % PAGE_TICKS == 0)
        };
        self.name_attackers(host);
        for (player, points) in ready {
            give_xp(host, player, points);
        }
        if read_page {
            for player in host.players().server_players() {
                if let Some(choices) = page_choices(host, player.uuid()) {
                    self.state().settings.preferences.insert(player.uuid(), choices);
                }
            }
        }
    }

    // Late, so a mod that protects the block has already had its say.
    #[listener(priority = -100)]
    fn break_block(&self, host: &mut dyn ServerHost, event: &mut BreakBlockEvent<'_>) -> Flow {
        self.begin(host, event.pos, ActionKind::Break);
        Flow::Continue
    }

    fn player_destroyed_block(&self, host: &mut dyn ServerHost, event: &mut PlayerDestroyedBlockEvent) {
        let Some(player) = host.players().acting_player() else {
            return;
        };
        if let Some(dimension) = player.dimension(host) {
            self.state().owners.block_removed(player.uuid(), &dimension.to_string(), event.pos);
        }
    }

    // First, because harvest mods drop the crop from here and then cancel the click.
    #[listener(priority = 100)]
    fn right_click_block(&self, host: HostSide<'_>, event: &mut RightClickBlockEvent<'_>) -> Flow {
        if let HostSide::Server(host) = host {
            self.begin(host, event.click.pos, ActionKind::Use);
        }
        Flow::Continue
    }

    #[listener(priority = -100)]
    fn attack_entity(&self, host: &mut dyn ServerHost, event: &mut AttackEntityEvent<'_>) -> Flow {
        if let Some(player) = host.players().acting_player() {
            self.state().owners.attacked_vehicle(player.uuid(), event.dimension, event.pos);
        }
        Flow::Continue
    }

    fn vehicle_destroy(&self, _: &mut dyn ServerHost, event: &mut VehicleDestroyEvent<'_>) {
        self.state().owners.vehicle_destroyed(event.pos);
    }

    // Last, so the drops are what every other mod left. They can't be given from here, only noted.
    #[listener(priority = -100)]
    fn block_drops(&self, level: &dyn LevelHost, event: &mut BlockDropsEvent<'_>) -> Flow {
        let dimension = dimension_id(&event.dimension);
        let pos = [event.pos.x, event.pos.y, event.pos.z];
        let block = level.state_block(event.state).unwrap_or_default().to_owned();
        let mut state = self.state();
        let by_a_mob = event.breaker.is_none() && event.breaker_entity.is_some();
        let owner = event.breaker.or_else(|| {
            if by_a_mob {
                return None;
            }
            state.owners.breaking(dimension).or_else(|| state.owners.column_owner(dimension, pos, &block))
        });
        for drop in event.drops.iter() {
            state.owners.announce(owner, dimension, drop.position);
        }
        let Some(owner) = owner else {
            return Flow::Continue;
        };
        state.owners.remember_broken(owner, dimension, pos, block);
        if state.settings.is_on(owner, Toggle::BlockXp) {
            state.xp.add(owner, event.experience);
            event.experience = 0;
        }
        Flow::Continue
    }

    #[listener(priority = -100)]
    fn entity_join_level(&self, host: &mut dyn ServerHost, event: &mut EntityJoinLevelEvent<'_>) -> Flow {
        if event.loaded_from_disk {
            return Flow::Continue;
        }
        match event.kind {
            "minecraft:item" => self.item_joins(host, event),
            "minecraft:experience_orb" => self.orb_joins(host, event),
            _ => Flow::Continue,
        }
    }

    /// Shearing, brushing, item frames, picked berries and leads.
    #[listener(priority = -100)]
    fn loot_drops(&self, host: &mut dyn ServerHost, event: &mut LootDropsEvent<'_>) {
        let context = event.context;
        let Some(player) = context.player else {
            return;
        };
        if context.used {
            if self.state().settings.is_on(player, Toggle::Blocks) {
                event.drops.retain_mut(|stack| keep_rest(stack, collect(host, player, stack, stack.count())));
            }
            return;
        }
        // A leashed mob's lead comes on its own, after the mob's other drops.
        if let (None, None, Some((mob, kind))) = (context.block, &context.damage_source, context.entity)
            && kind != "minecraft:player"
        {
            let sharing = self.sharing(host, player, mob, Toggle::MobLoot, Toggle::SplitMobLoot);
            event.drops.retain_mut(|stack| hand_out(host, &sharing, stack));
        }
    }

    fn living_damage_post(&self, _: &mut dyn LevelRandomHost, event: &mut LivingDamagePostEvent<'_>) {
        if let (Ok(mob), Ok(attacker)) = (u32::try_from(event.entity), u32::try_from(event.source.causing))
            && attacker != 0
            && event.kind != "minecraft:player"
        {
            self.state().hits.push((mob, attacker));
        }
    }

    #[listener(priority = -100)]
    fn living_drops(&self, host: &mut dyn ServerHost, event: &mut LivingDropsEvent<'_>) -> Flow {
        let killer = player_with_id(host, event.source.causing).filter(|_| event.player.is_none());
        if let Some(killer) = killer {
            let sharing = self.sharing(host, killer, event.entity, Toggle::MobLoot, Toggle::SplitMobLoot);
            event.drops.retain_mut(|drop| hand_out(host, &sharing, &mut drop.stack));
        }
        // What is left was dropped by a death, so nobody breaking blocks on that spot gets it.
        if let Some((dimension, _)) = whereabouts(host, event.entity) {
            let mut state = self.state();
            for drop in event.drops.iter() {
                state.owners.announce(None, dimension, drop.position);
            }
        }
        Flow::Continue
    }

    #[listener(priority = -100)]
    fn living_experience_drop(&self, host: &mut dyn ServerHost, event: &mut LivingExperienceDropEvent<'_>) -> Flow {
        let points = u32::try_from(event.amount).unwrap_or(0);
        if points == 0 {
            return Flow::Continue;
        }
        let sharing = match event.attacking_player {
            Some(killer) if event.kind != "minecraft:player" => {
                self.sharing(host, killer, event.entity, Toggle::MobXp, Toggle::SplitMobXp)
            }
            _ => Vec::new(),
        };
        let place = whereabouts(host, event.entity);
        let mut state = self.state();
        if sharing.is_empty() {
            if let Some((dimension, at)) = place {
                state.owners.announce(None, dimension, at);
            }
            return Flow::Continue;
        }
        for (player, points) in sharing.iter().zip(share::shares(points, sharing.len())) {
            state.xp.add(*player, points);
        }
        event.amount = 0;
        Flow::Continue
    }

    fn entity_leave_level(&self, _: &mut dyn ServerHost, event: &mut EntityLeaveLevelEvent<'_>) {
        self.state().attackers.forget(event.entity);
    }

    fn register_commands(&self, _: &mut dyn ServerHost, event: &mut RegisterCommandsEvent<'_>) {
        event.commands.extend(command::usages());
    }

    fn run_mod_command(&self, host: &mut dyn ServerHost, event: &mut RunModCommandEvent<'_>) -> Flow {
        match event.command.literals.first().map(String::as_str) {
            Some(command::ROOT) => self.run_command(host, event),
            // Players' ones are answered in `player_command`; the console has no settings to sync.
            Some(java_client::SYNC) => {}
            _ => return Flow::Continue,
        }
        Flow::Cancel
    }

    // Answered here so the Java mod's commands are never listed and only the sender gets the reply.
    fn player_command(&self, host: &mut dyn ServerHost, event: &mut PlayerCommandEvent<'_>) -> Flow {
        let Some(request) = java_client::parse(event.command) else {
            return Flow::Continue;
        };
        match self.answer_java(host, event.player, request) {
            Some(replies) => {
                event.replies.extend(replies);
                Flow::Cancel
            }
            None => Flow::Continue,
        }
    }

    fn player_commands_sent(&self, host: &mut dyn ServerHost, event: &mut PlayerCommandsSentEvent<'_>) {
        if let Some(player) = host.player(event.player)
            && !self.could_have_java_mod(host, player)
        {
            event.names.retain(|name| name != java_client::SYNC);
        }
    }

    fn custom_click_action(&self, host: &mut dyn ServerHost, event: &mut CustomClickActionEvent<'_>) -> Flow {
        let Some(button) = Button::by_id(event.id) else {
            return Flow::Continue;
        };
        if let Some(player) = host.player(event.player) {
            self.press(host, player, button, event.payload);
        }
        Flow::Cancel
    }

    fn tab_complete(&self, _: &mut dyn ServerHost, event: &mut TabCompleteEvent<'_>) {
        let known: Vec<String> = event.suggestions.iter().map(|s| s.text.clone()).collect();
        let range = (event.range[0], event.range[1]);
        for text in command::suggest(event.command).into_iter().filter(|t| !known.contains(t)) {
            event.suggestions.push(Suggestion::new(range, text));
        }
    }
}

impl Mod {
    fn state(&self) -> MutexGuard<'_, State> {
        self.0.lock().unwrap_or_else(PoisonError::into_inner)
    }

    fn read_global(&self, mod_id: &str, file: &str, text: &str) {
        if mod_id != files::MOD_ID || file != files::GLOBAL {
            return;
        }
        match Global::parse(text) {
            Some(global) => self.state().settings.global = global,
            None => log::warn!("AutoPickup: {file} is not valid JSON, so its last good settings stay"),
        }
    }

    fn begin(&self, host: &dyn ServerHost, pos: [i32; 3], kind: ActionKind) {
        let Some(player) = host.players().acting_player() else {
            return;
        };
        if let Some(dimension) = player.dimension(host) {
            self.state().owners.begin_block(player.uuid(), &dimension.to_string(), pos, kind);
        }
    }

    fn item_joins(&self, host: &mut dyn ServerHost, event: &EntityJoinLevelEvent<'_>) -> Flow {
        let Some(item) = host.entity(event.entity).and_then(|e| host.item_entity(e)) else {
            return Flow::Continue;
        };
        // Thrown items, and the ones the game shows for /give, were never a block's drop.
        if item.owner(host).is_some()
            || item.target(host).is_some()
            || item.pickup_delay(host).is_none_or(|delay| delay == NEVER_PICKED_UP)
        {
            return Flow::Continue;
        }
        let owner = {
            let state = self.state();
            let owner = state.owners.owner_of_item(event.dimension, event.pos);
            owner.filter(|p| state.settings.is_on(*p, Toggle::Blocks))
        };
        let (Some(owner), Some(mut stack)) = (owner, item.stack(host)) else {
            return Flow::Continue;
        };
        let count = stack.count();
        let left = collect(host, owner, &stack, count);
        if left == count {
            return Flow::Continue;
        }
        if !keep_rest(&mut stack, left) {
            return Flow::Cancel;
        }
        if let Err(e) = item.set_stack(host, stack) {
            log::error!("AutoPickup: could not shrink a dropped stack: {e:?}");
        }
        Flow::Continue
    }

    fn orb_joins(&self, host: &mut dyn ServerHost, event: &EntityJoinLevelEvent<'_>) -> Flow {
        let owner = {
            let state = self.state();
            let owner = state.owners.owner_of_orb(event.dimension, event.pos);
            owner.filter(|p| state.settings.is_on(*p, Toggle::BlockXp))
        };
        let Some(owner) = owner else {
            return Flow::Continue;
        };
        let (min, max) = (event.pos.map(|c| c - 1.0), event.pos.map(|c| c + 1.0));
        let orbs = host.experience_orbs(event.dimension, min, max);
        let Some(orb) = orbs.iter().find(|orb| orb.id == event.entity) else {
            return Flow::Continue;
        };
        self.state().xp.add(owner, u32::try_from(orb.value).unwrap_or(0).saturating_mul(orb.count));
        Flow::Cancel
    }

    /// Turns noted hits into the players behind them.
    fn name_attackers(&self, host: &dyn ServerHost) {
        let hits = std::mem::take(&mut self.state().hits);
        if hits.is_empty() {
            return;
        }
        let players = host.players().server_players();
        let mut state = self.state();
        for (mob, attacker) in hits {
            if let Some(player) = players.iter().find(|p| p.entity().id() == attacker) {
                state.attackers.hit(mob, player.uuid());
            }
        }
    }

    /// Who gets a mob's drops, killer first. Empty if the killer has this turned off.
    fn sharing(&self, host: &dyn ServerHost, killer: u128, mob: u32, pickup: Toggle, split: Toggle) -> Vec<u128> {
        self.name_attackers(host);
        let here = able_player(host, killer).and_then(|p| p.dimension(host));
        let state = self.state();
        if here.is_none() || !state.settings.is_on(killer, pickup) {
            return Vec::new();
        }
        share::participants(&state.settings, killer, &state.attackers.of(mob), pickup, split, |p| {
            able_player(host, p).is_some_and(|p| p.dimension(host) == here)
        })
    }

    fn run_command(&self, host: &mut dyn ServerHost, event: &RunModCommandEvent<'_>) {
        let command = event.command;
        let word = |name: &str| match command.argument(name) {
            Some(CommandArgumentValue::String(text)) => text.clone(),
            _ => String::new(),
        };
        let silent = command.literals.last().is_some_and(|l| l == "silent");
        match command.literals.get(1).map(String::as_str) {
            Some("global") => {
                let Some(CommandArgumentValue::Boolean(value)) = command.argument("value") else {
                    return;
                };
                self.set_global(host, &word("key"), *value, silent);
            }
            Some("setPlayerConfig") => {
                let Some(CommandArgumentValue::Players(targets)) = command.argument("target") else {
                    return;
                };
                self.set_players(host, &event.source, targets, &word("key"), &word("value"), silent);
            }
            Some("gui") => match source_player(&event.source) {
                Some(player) => self.press(host, player, Button::Menu, None),
                None => fail(host, "Only players can open the menu.".to_owned()),
            },
            _ => {
                let viewer = source_player(&event.source).map(|p| p.uuid());
                let lines = command::status(&self.state().settings, viewer);
                for line in lines {
                    say(host, line);
                }
            }
        }
    }

    /// Also true while a player is still joining, when their client isn't known yet.
    fn could_have_java_mod(&self, host: &dyn ServerHost, player: PlayerRef) -> bool {
        player.client_brand(host).is_none_or(|brand| java_client::could_have_java_mod(&brand))
    }

    /// The answer to the Java mod's client, which syncs before it asks anything. `None` leaves the command to the game.
    fn answer_java(&self, host: &mut dyn ServerHost, id: u128, request: Request) -> Option<Vec<Text>> {
        let is_op = host.operator_level(id).is_some_and(|level| level >= command::OP_LEVEL);
        if !matches!(request, Request::Sync(_)) && !self.state().java_clients.contains(&id) {
            return None;
        }
        let line = match request {
            Request::Sync(new) => {
                let old = {
                    let mut state = self.state();
                    state.java_clients.insert(id);
                    state.settings.preferences.insert(id, new)
                };
                if old != Some(new)
                    && let Err(e) = files::save_preferences(host.world_data_files(), id, &new)
                {
                    log::error!("AutoPickup: could not save a player's settings: {e:?}");
                }
                let replaced = java_client::replaces(old.as_ref(), &new);
                return Some(replaced.then(|| command::colored(java_client::REPLACED, "yellow")).into_iter().collect());
            }
            Request::Permission => java_client::permission_reply(is_op),
            Request::Global => java_client::global_reply(&self.state().settings.global),
            Request::Player(_) if !is_op => return None,
            Request::Player(name) => {
                let state = self.state();
                let Some((target, _)) = state.names.iter().find(|(_, n)| n.eq_ignore_ascii_case(&name)) else {
                    let line = format!("Player '{name}' not found or is offline.");
                    return Some(vec![command::colored(line, "red")]);
                };
                java_client::player_reply(&name, &state.settings.overrides.get(target).copied().unwrap_or_default())
            }
            Request::Screen => java_client::OPEN_SCREEN.to_owned(),
        };
        Some(vec![Text::literal(line)])
    }

    /// Does what a menu button asks and shows the page that follows.
    fn press(&self, host: &mut dyn ServerHost, player: PlayerRef, button: Button, sent: Option<&Tag>) {
        let id = player.uuid();
        let is_op = player.permission_level(host).is_some_and(|level| level >= command::OP_LEVEL);
        if button.needs_op() && !is_op {
            return;
        }
        let saved = Some("Saved.");
        let page = match button {
            Button::Menu => menu::menu(is_op, None),
            Button::Own => menu::own(&self.state().settings, id),
            Button::SaveOwn | Button::ResetOwn => {
                let reset = button == Button::ResetOwn;
                let changes = {
                    let settings = &self.state().settings;
                    if reset { menu::own_reset(settings, id) } else { menu::own_changes(settings, id, sent) }
                };
                let own_page = player.is_singleplayer_owner(host);
                for (t, value) in changes {
                    self.apply(host, id, t, value, Edit::Preference, own_page);
                }
                menu::menu(is_op, if reset { Some("Your settings are back to the server's defaults.") } else { saved })
            }
            Button::Server => menu::server(&self.state().settings.global),
            Button::SaveServer => {
                let mut global = self.state().settings.global.clone();
                if menu::change_server(&mut global, sent) {
                    self.state().settings.global = global.clone();
                    save_global(host, &global);
                }
                menu::menu(is_op, saved)
            }
            Button::Players => online_page(host, None),
            Button::Player => match menu::target(sent).and_then(|target| host.player(target)) {
                Some(target) => {
                    let name = target.name(host).unwrap_or_default();
                    let choices = self.state().settings.overrides.get(&target.uuid()).copied().unwrap_or_default();
                    menu::player(&choices, target.uuid(), &name)
                }
                None => online_page(host, None),
            },
            Button::SavePlayer => {
                if let Some(target) = menu::target(sent) {
                    for (t, value) in menu::override_changes(sent) {
                        self.apply(host, target, t, value, Edit::Override, false);
                    }
                }
                online_page(host, saved)
            }
        };
        show(host, player, &page);
    }

    fn set_global(&self, host: &mut dyn ServerHost, key: &str, value: bool, silent: bool) {
        let changed = {
            let mut state = self.state();
            state.settings.global.set(key, value).then(|| state.settings.global.clone())
        };
        let Some(global) = changed else {
            let keys = command::global_keys().join(", ");
            fail(host, format!("Unknown setting: {key}. Valid keys: {keys}"));
            return;
        };
        save_global(host, &global);
        if !silent {
            say(host, command::colored(format!("Global [{key}] set to {value}"), "green"));
        }
    }

    fn set_players(
        &self,
        host: &mut dyn ServerHost,
        source: &CommandSource,
        targets: &[PlayerRef],
        key: &str,
        value: &str,
        silent: bool,
    ) {
        let Some(value) = command::parse_value(value) else {
            fail(host, format!("Invalid value: {value}. Use true, false or reset."));
            return;
        };
        let toggles = command::parse_key(key);
        if toggles.is_empty() {
            if !silent {
                fail(host, format!("Unknown setting: {key}"));
            }
            return;
        }
        let sender = source_player(source).map(|p| p.uuid());
        let is_op = sender.is_none() || source.permission().level() >= command::OP_LEVEL;
        for target in targets {
            let id = target.uuid();
            let is_self = sender == Some(id);
            // The world's owner has a settings page, so their own changes go there.
            let own_page = is_self && target.is_singleplayer_owner(host);
            for t in &toggles {
                let allowed = self.state().settings.global.allowed[t.index()];
                let edit = command::edit_kind(is_op && !own_page, is_self, allowed);
                let kind = match edit {
                    Edit::Override => "override",
                    Edit::Preference => "preference",
                    Edit::Denied => {
                        if !silent {
                            fail(host, format!("Permission denied for setting: {}", t.key()));
                        }
                        continue;
                    }
                };
                self.apply(host, id, *t, value, edit, own_page);
                if !silent {
                    let name = target.name(host).unwrap_or_default();
                    let line = Text::literal(format!("Set {kind} for {name} [{}] to ", t.key()));
                    say(host, line.append(command::value_text(value)));
                }
            }
        }
    }

    fn apply(&self, host: &mut dyn ServerHost, id: u128, t: Toggle, value: Option<bool>, edit: Edit, own_page: bool) {
        let saved = if edit == Edit::Override {
            let overrides = {
                let mut state = self.state();
                if !command::choose(state.settings.overrides.entry(id).or_default(), t, value) {
                    state.settings.overrides.remove(&id);
                }
                state.settings.overrides.clone()
            };
            files::save_overrides(host.config_files(), &overrides)
        } else {
            let choices = {
                let mut state = self.state();
                let value = if own_page { value.or(Some(state.settings.global.values[t.index()])) } else { value };
                let choices = state.settings.preferences.entry(id).or_default();
                command::choose(choices, t, value);
                *choices
            };
            if own_page && let Some(value) = choices[t.index()] {
                host.set_setting(files::MOD_ID, &t.page_key(), if value { "true" } else { "false" });
            }
            files::save_preferences(host.world_data_files(), id, &choices)
        };
        if let Err(e) = saved {
            log::error!("AutoPickup: could not save a player's settings: {e:?}");
        }
    }
}

fn dimension_id(dimension: &LevelDimension) -> &str {
    match dimension {
        LevelDimension::Overworld => "minecraft:overworld",
        LevelDimension::Nether => "minecraft:the_nether",
        LevelDimension::End => "minecraft:the_end",
        LevelDimension::Custom(key) => key.id(),
    }
}

/// Leaves `left` in the stack, or says to drop the stack from its list when nothing is left.
fn keep_rest(stack: &mut ItemStack, left: u32) -> bool {
    left > 0 && stack.set_count(left).is_ok()
}

/// Splits a stack between players. What doesn't fit stays in it; false when nothing does.
fn hand_out(host: &mut dyn ServerHost, players: &[u128], stack: &mut ItemStack) -> bool {
    if players.is_empty() {
        return true;
    }
    let shares = share::shares(stack.count(), players.len());
    let left = players
        .iter()
        .zip(shares)
        .filter(|(_, share)| *share > 0)
        .map(|(player, share)| collect(host, *player, stack, share))
        .sum();
    keep_rest(stack, left)
}

fn player_with_id(host: &dyn ServerHost, entity: i32) -> Option<u128> {
    let entity = u32::try_from(entity).ok()?;
    host.players().server_players().into_iter().find(|p| p.entity().id() == entity).map(|p| p.uuid())
}

fn whereabouts(host: &dyn ServerHost, entity: u32) -> Option<(&'static str, [f64; 3])> {
    let entity = host.entity(entity)?;
    Some((entity.level(host)?.dimension_id(), entity.position(host)?))
}

/// The mod's settings page, which only the owner of a single player world has.
fn page_choices(host: &dyn ServerHost, player: u128) -> Option<settings::Choices> {
    if !host.player(player)?.is_singleplayer_owner(host) {
        return None;
    }
    Some(Toggle::ALL.map(|t| host.setting(files::MOD_ID, &t.page_key()).map(|v| v == "true")))
}

fn online_page(host: &dyn ServerHost, note: Option<&str>) -> Compound {
    let mut online: Vec<(u128, String)> = host
        .players()
        .server_players()
        .into_iter()
        .map(|p| (p.uuid(), p.name(host).unwrap_or_default()))
        .collect();
    online.sort_by_key(|(_, name)| name.to_lowercase());
    menu::players(&online, note)
}

fn show(host: &mut dyn ServerHost, player: PlayerRef, page: &Compound) {
    if !player.show_dialog(host, page) {
        log::warn!("AutoPickup: the menu could not be shown");
    }
}

fn save_global(host: &mut dyn ServerHost, global: &Global) {
    if let Err(e) = files::save_global(host.config_files(), global) {
        log::error!("AutoPickup: could not save {}: {e:?}", files::GLOBAL);
    }
}

fn source_player(source: &CommandSource) -> Option<PlayerRef> {
    match source {
        CommandSource::Player { player, .. } => Some(*player),
        _ => None,
    }
}

fn say(host: &mut dyn ServerHost, line: Text) {
    if let Err(e) = host.commands().feedback(line) {
        log::warn!("AutoPickup: a command reply was refused: {e:?}");
    }
}

fn fail(host: &mut dyn ServerHost, line: String) {
    if let Err(e) = host.commands().failure(Text::literal(line)) {
        log::warn!("AutoPickup: a command reply was refused: {e:?}");
    }
}
