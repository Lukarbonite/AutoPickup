package com.lukarbonite.autopickup.platform;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.Set;
import java.util.function.Predicate;

public class VersionHelperImpl implements VersionHelper {

    @Override
    public boolean hasMending(ItemStack stack, ServerLevel level) {
        ItemEnchantments enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments == null) return false;
        for (Holder<Enchantment> holder : enchantments.keySet()) {
            if (holder.is(Enchantments.MENDING)) return true;
        }
        return false;
    }

    @Override
    public boolean isArmorOrHandSlot(EquipmentSlot slot) {
        return slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR
                || slot == EquipmentSlot.MAINHAND
                || slot == EquipmentSlot.OFFHAND;
    }

    @Override
    public boolean isOp(ServerPlayer player, net.minecraft.server.MinecraftServer server) {
        return server.getPlayerList().isOp(player.nameAndId());
    }

    @Override
    public Level getLevel(Entity entity) {
        return entity.level();
    }

    @Override
    public Inventory getInventory(Player player) {
        return player.getInventory();
    }

    @Override
    public MutableComponent literal(String text) {
        return Component.literal(text);
    }

    @Override
    public void sendSuccess(CommandSourceStack source, Component message, boolean broadcastToOps) {
        source.sendSuccess(() -> message, broadcastToOps);
    }

    @Override
    public SuggestionProvider<CommandSourceStack> suggest(Iterable<String> values) {
        ServerOnlyCustomSuggestion suggestion = (server, context, builder) -> SuggestionContext.suggest(values, builder);
        return suggestion.toBrigadier();
    }

    @Override
    @SuppressWarnings("unchecked") // Each replacement parses to the same type as the one passed in
    public <T> ArgumentType<T> argument(ArgumentType<T> type) {
        ArgumentType<?> replacement = switch (type) {
            case BoolArgumentType bool -> BooleanArgument.bool();
            case IntegerArgumentType integer -> IntegerArgument.integer(integer.getMinimum(), integer.getMaximum());
            case StringArgumentType string -> switch (string.getType()) {
                case SINGLE_WORD -> StringArgument.word();
                case QUOTABLE_PHRASE -> StringArgument.string();
                case GREEDY_PHRASE -> StringArgument.greedyString();
            };
            default -> type;
        };
        return (ArgumentType<T>) replacement;
    }

    @Override
    public Predicate<CommandSourceStack> operatorOnly(Predicate<CommandSourceStack> check) {
        return Commands.hasPermission(CommandPermissionLevels.LEVEL_MODERATORS);
    }

    @Override
    public Set<String> entityTags(Entity entity) {
        return entity.entityTags();
    }

    @Override
    public boolean hasThrower(ItemEntity item) {
        return item.getOwner() != null;
    }

    @Override
    public void discard(Entity entity) {
        entity.discard();
    }
}
