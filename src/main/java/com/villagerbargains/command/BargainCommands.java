package com.villagerbargains.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.villagerbargains.config.PricingMode;
import com.villagerbargains.config.VillagerBargainsConfig;
import com.villagerbargains.price.TradeRefresh;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The {@code /bargain} command: shows, sets and reloads every config option without a restart,
 * and applies the current demand rule to existing trades.
 *
 * <p>Operators (level 2) may use every subcommand. Each subcommand also has its own permission
 * node ({@code villagerbargains:command/<name>}) that a permissions mod can grant (see {@link NodeCheck}).
 */
public final class BargainCommands {
    /** Every subcommand, which is also the last part of its permission node. */
    static final List<String> NODES = List.of("reload", "price", "books", "gear", "demand", "trader", "refresh");

    private BargainCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("bargain")
                .requires(allowed(NODES))
                .executes(context -> {
                    context.getSource().sendSuccess(() -> Component.literal("Villager Bargains: " + summary()), false);
                    return 1;
                })
                .then(Commands.literal("reload")
                        .requires(allowed(List.of("reload")))
                        .executes(context -> {
                            VillagerBargainsConfig.load();
                            context.getSource().sendSuccess(() -> Component.literal("Villager Bargains: reloaded config, " + summary()), true);
                            return 1;
                        }))
                .then(modeSetting("price", "pricing", VillagerBargainsConfig::pricingMode, VillagerBargainsConfig::setPricingMode))
                .then(modeSetting("books", "bookLevels", VillagerBargainsConfig::bookLevelMode, VillagerBargainsConfig::setBookLevelMode))
                .then(modeSetting("gear", "gearStrength", VillagerBargainsConfig::gearStrengthMode, VillagerBargainsConfig::setGearStrengthMode))
                .then(flagSetting("demand", "vanillaDemand", VillagerBargainsConfig::vanillaDemand, VillagerBargainsConfig::setVanillaDemand))
                .then(flagSetting("trader", "vanillaWanderingTrader", VillagerBargainsConfig::vanillaWanderingTrader, VillagerBargainsConfig::setVanillaWanderingTrader))
                .then(Commands.literal("refresh")
                        .requires(allowed(List.of("refresh")))
                        .executes(context -> refresh(context.getSource(), entity -> true))
                        .then(Commands.literal("villagers").executes(context -> refresh(context.getSource(), entity -> entity instanceof Villager)))
                        .then(Commands.literal("traders").executes(context -> refresh(context.getSource(),
                                entity -> entity.getType() == EntityTypes.WANDERING_TRADER)))
                        .then(Commands.argument("uuid", UuidArgument.uuid()).executes(context -> {
                            UUID uuid = UuidArgument.getUuid(context, "uuid");
                            return refresh(context.getSource(), entity -> entity.getUUID().equals(uuid));
                        }))));
    }

    /**
     * {@code /bargain refresh [villagers|traders|<uuid>]}: applies the current demand rule to the
     * existing offers of the loaded villagers and wandering traders that match {@code filter}.
     */
    private static int refresh(CommandSourceStack source, Predicate<Entity> filter) {
        int refreshed = 0;
        for (ServerLevel level : source.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof AbstractVillager trader && filter.test(entity)) {
                    TradeRefresh.refresh(trader);
                    refreshed++;
                }
            }
        }
        int count = refreshed;
        source.sendSuccess(() -> Component.literal("Villager Bargains: applied the current demand rule to the trades of "
                + count + " villagers and wandering traders"), true);
        return refreshed;
    }

    private static String summary() {
        return "pricing " + VillagerBargainsConfig.pricingMode() + ", bookLevels " + VillagerBargainsConfig.bookLevelMode()
                + ", gearStrength " + VillagerBargainsConfig.gearStrengthMode()
                + ", vanillaDemand " + VillagerBargainsConfig.vanillaDemand()
                + ", vanillaWanderingTrader " + VillagerBargainsConfig.vanillaWanderingTrader();
    }

    /** {@code /bargain <name>} shows the option, {@code /bargain <name> <choice>} sets and saves it. */
    private static LiteralArgumentBuilder<CommandSourceStack> setting(
            String name, String key, Supplier<?> get, Map<String, Runnable> choices) {
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(name)
                .requires(allowed(List.of(name)))
                .executes(context -> {
                    context.getSource().sendSuccess(() -> Component.literal("Villager Bargains: " + key + " is " + get.get()), false);
                    return 1;
                });
        choices.forEach((word, apply) -> node.then(Commands.literal(word).executes(context -> {
            apply.run();
            context.getSource().sendSuccess(() -> Component.literal("Villager Bargains: " + key + " set to "
                    + word.toUpperCase(Locale.ROOT) + " (applies to trades villagers unlock from now on)"), true);
            return 1;
        })));
        return node;
    }

    /** A setting with one choice per {@link PricingMode}: minimum, normal, maximum. */
    private static LiteralArgumentBuilder<CommandSourceStack> modeSetting(
            String name, String key, Supplier<PricingMode> get, Consumer<PricingMode> set) {
        Map<String, Runnable> choices = new LinkedHashMap<>();
        for (PricingMode mode : PricingMode.values()) {
            choices.put(mode.name().toLowerCase(Locale.ROOT), () -> set.accept(mode));
        }
        return setting(name, key, get, choices);
    }

    /** An on/off setting with the choices {@code vanilla} (true) and {@code pinned} (false). */
    private static LiteralArgumentBuilder<CommandSourceStack> flagSetting(
            String name, String key, BooleanSupplier get, Consumer<Boolean> set) {
        Map<String, Runnable> choices = new LinkedHashMap<>();
        choices.put("vanilla", () -> set.accept(true));
        choices.put("pinned", () -> set.accept(false));
        return setting(name, key, () -> get.getAsBoolean() ? "VANILLA" : "PINNED", choices);
    }

    /** {@code /bargain} itself shows for anyone allowed at least one subcommand. */
    private static PermissionProviderCheck<CommandSourceStack> allowed(List<String> nodes) {
        return Commands.hasPermission(new NodeCheck(nodes));
    }
}
