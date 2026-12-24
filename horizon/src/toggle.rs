//! The per-player settings, in the same order and with the same names as the Java mod.

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Toggle {
    Master,
    Blocks,
    BlockXp,
    MobLoot,
    MobXp,
    SplitMobLoot,
    SplitMobXp,
}

pub const COUNT: usize = 7;

struct Info {
    key: &'static str,
    label: &'static str,
    config_key: &'static str,
    allow_key: &'static str,
    override_key: &'static str,
    default: bool,
}

const INFO: [Info; COUNT] = [
    Info {
        key: "master",
        label: "Master Toggle",
        config_key: "autoPickup",
        allow_key: "allowMaster",
        override_key: "overrideMaster",
        default: true,
    },
    Info {
        key: "blocks",
        label: "Blocks",
        config_key: "autoPickupBlocks",
        allow_key: "allowBlocks",
        override_key: "overrideBlocks",
        default: true,
    },
    Info {
        key: "blockXp",
        label: "Block XP",
        config_key: "autoPickupBlockXp",
        allow_key: "allowBlockXp",
        override_key: "overrideBlockXp",
        default: true,
    },
    Info {
        key: "mobLoot",
        label: "Mob Loot",
        config_key: "autoPickupMobLoot",
        allow_key: "allowMobLoot",
        override_key: "overrideMobLoot",
        default: false,
    },
    Info {
        key: "mobXp",
        label: "Mob XP",
        config_key: "autoPickupMobXp",
        allow_key: "allowMobXp",
        override_key: "overrideMobXp",
        default: false,
    },
    Info {
        key: "splitMobLoot",
        label: "Split Mob Loot",
        config_key: "autoPickupSplitMobLoot",
        allow_key: "allowSplitMobLoot",
        override_key: "overrideSplitMobLoot",
        default: false,
    },
    Info {
        key: "splitMobXp",
        label: "Split Mob XP",
        config_key: "autoPickupSplitMobXp",
        allow_key: "allowSplitMobXp",
        override_key: "overrideSplitMobXp",
        default: false,
    },
];

impl Toggle {
    pub const ALL: [Toggle; COUNT] = [
        Toggle::Master,
        Toggle::Blocks,
        Toggle::BlockXp,
        Toggle::MobLoot,
        Toggle::MobXp,
        Toggle::SplitMobLoot,
        Toggle::SplitMobXp,
    ];

    pub fn index(self) -> usize {
        self as usize
    }

    /// The name used in commands and preference files.
    pub fn key(self) -> &'static str {
        INFO[self.index()].key
    }

    pub fn label(self) -> &'static str {
        INFO[self.index()].label
    }

    pub fn config_key(self) -> &'static str {
        INFO[self.index()].config_key
    }

    pub fn allow_key(self) -> &'static str {
        INFO[self.index()].allow_key
    }

    pub fn override_key(self) -> &'static str {
        INFO[self.index()].override_key
    }

    pub fn default_value(self) -> bool {
        INFO[self.index()].default
    }

    /// Settings page keys have to be lower case.
    pub fn page_key(self) -> String {
        self.key().to_ascii_lowercase()
    }

    /// The setting with this command key, ignoring case.
    pub fn by_key(key: &str) -> Option<Toggle> {
        Toggle::ALL.into_iter().find(|t| t.key().eq_ignore_ascii_case(key))
    }
}
