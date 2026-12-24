//! Puts items and XP into players' hands, and what won't fit back into the world.

use mod_api::{ENTITY_ITEMS, HostTransaction, ItemResource, ItemStack, PlayerRef, ServerHost};

/// Puts as much of `stack` as fits in the player's inventory and returns how many did not.
pub fn collect(host: &mut dyn ServerHost, player: u128, stack: &ItemStack, count: u32) -> u32 {
    let Some(player) = able_player(host, player) else {
        return count;
    };
    let Some(items) = player.entity().capability(host, &ENTITY_ITEMS, ()) else {
        return count;
    };
    let resource = ItemResource::of(stack);
    let went = host
        .transaction(|host, tx| Ok::<u32, ()>(items.insert_any(host, tx, &resource, count)))
        .unwrap_or(0);
    count.saturating_sub(went)
}

/// Gives a player XP, mending their gear first. What can't be given is dropped where they stand.
pub fn give_xp(host: &mut dyn ServerHost, player: u128, points: u32) {
    let Some(player) = host.player(player) else {
        return;
    };
    if player.give_experience_points(host, points) {
        return;
    }
    let entity = player.entity();
    if let (Some(level), Some([x, y, z])) = (entity.level(host), entity.position(host)) {
        level.award_experience(host, x, y, z, points);
    }
}

/// The player, if they can be handed things right now.
pub fn able_player(host: &dyn ServerHost, player: u128) -> Option<PlayerRef> {
    host.player(player).filter(|p| !p.is_spectator(host).unwrap_or(true))
}
