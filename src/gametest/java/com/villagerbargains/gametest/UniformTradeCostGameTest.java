package com.villagerbargains.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.villagerbargains.config.PricingMode;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.trading.TradeCost;
import net.minecraft.world.level.storage.loot.LootContext;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Trade costs that use a random {@code minecraft:uniform} count, like the Trade Rebalance
 * experiment's level 5 librarian books ({@code 11 + uniform(0, 35)}).
 * The costs are built from JSON with vanilla's own codec.
 */
public final class UniformTradeCostGameTest {
    private static final int SAMPLES = 200;
    private static final String UNIFORM_0_35 = "{\"type\": \"minecraft:uniform\", \"min\": 0, \"max\": 35}";

    /** The rebalance book price, {@code 11 + uniform(0, 35)}: integers, so 11..46. */
    private static final String REBALANCE_BOOK_PRICE = "{\"type\": \"minecraft:add\", \"inputs\": [11, " + UNIFORM_0_35 + "]}";

    @GameTest
    public void tradeCostRangesArePinned(GameTestHelper helper) {
        Villager trader = TradeTestSupport.spawnTrader(helper);
        TradeCost cost = parseCost(helper, REBALANCE_BOOK_PRICE).orElseThrow();
        assertAllCosts(helper, trader, cost, PricingMode.MINIMUM, 11);
        assertAllCosts(helper, trader, cost, PricingMode.MAXIMUM, 46);
        helper.succeed();
    }

    @GameTest
    public void plainUniformCostIsPinned(GameTestHelper helper) {
        Villager trader = TradeTestSupport.spawnTrader(helper);
        TradeCost cost = parseCost(helper, UNIFORM_0_35).orElseThrow();
        assertAllCosts(helper, trader, cost, PricingMode.MINIMUM, 0);
        assertAllCosts(helper, trader, cost, PricingMode.MAXIMUM, 35);
        helper.succeed();
    }

    @GameTest
    public void rollsOutsideTradeCostsAreUntouched(GameTestHelper helper) {
        Villager trader = TradeTestSupport.spawnTrader(helper);
        TradeCost cost = parseCost(helper, UNIFORM_0_35).orElseThrow();
        Set<Integer> values = TradeTestSupport.withMode(PricingMode.MINIMUM, () -> {
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < SAMPLES; i++) {
                seen.add(rollCountDirectly(cost, TradeTestSupport.tradeContext(helper, trader, TradeTestSupport.seed(i))));
            }
            return seen;
        });
        helper.assertTrue(values.size() > 10, "Uniform rolls outside a trade cost must stay random, got " + values);
        helper.succeed();
    }

    private static void assertAllCosts(GameTestHelper helper, Villager trader, TradeCost cost, PricingMode mode, int expected) {
        TradeTestSupport.withMode(mode, () -> {
            for (int i = 0; i < SAMPLES; i++) {
                LootContext context = TradeTestSupport.tradeContext(helper, trader, TradeTestSupport.seed(i));
                helper.assertValueEqual(cost.toItemCost(context, 0).count(), expected, mode + " trade cost for sample " + i);
            }
            return null;
        });
    }

    /** Parses {@code {"id": "minecraft:emerald", "count": <countJson>}}; empty if this version rejects it. */
    private static Optional<TradeCost> parseCost(GameTestHelper helper, String countJson) {
        JsonElement json = JsonParser.parseString("{\"id\": \"minecraft:emerald\", \"count\": " + countJson + "}");
        return TradeCost.CODEC
                .parse(helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE), json)
                .result();
    }

    /** Evaluates the cost's count provider without going through {@code TradeCost#toItemCost}. */
    private static int rollCountDirectly(TradeCost cost, LootContext context) {
        return cost.count().value().getInt(context);
    }
}
