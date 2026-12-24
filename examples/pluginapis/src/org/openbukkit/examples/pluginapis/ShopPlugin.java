// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.pluginapis;

import java.util.concurrent.ExecutionException;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.plugin.java.JavaPlugin;
import org.openbukkit.apis.ApiOffer;
import org.openbukkit.apis.Data;
import org.openbukkit.apis.PluginApis;

/** Offers functions: asking for a price is open, giving money is restricted. */
public final class ShopPlugin extends JavaPlugin {
    private PluginApis apis;
    /** How often {@code count} ran. */
    private int counted;

    @Override
    public void onEnable() {
        apis = PluginApis.of(this);
        boolean offered = apis.offer("apisshop", 1, 2)
                .open("price", this::price)
                .restricted("give_money", this::giveMoney)
                .open("boom", call -> {
                    throw new IllegalStateException("the till is jammed");
                })
                .open(
                        "world",
                        call -> new Data()
                                .with(
                                        "bedrock",
                                        Bukkit.getWorlds()
                                                        .get(0)
                                                        .getBlockAt(0, -64, 0)
                                                        .getType()
                                                == Material.BEDROCK)
                                .with("main", Bukkit.isPrimaryThread()))
                .open("count", call -> new Data().with("count", ++counted))
                .open("sell", call -> new Data().with("cancelled", apis.publish("apisshop:sold", call.request())))
                .openLater(
                        "slow",
                        (call, answer) -> Bukkit.getScheduler()
                                .runTaskLaterAsynchronously(
                                        this, () -> answer.send(new Data().with("caller", call.caller())), 4))
                .openLater("never", (call, answer) -> {})
                .openAsync("stock", call -> new Data().with("stock", 3).with("main", Bukkit.isPrimaryThread()))
                .restricted("hold", call -> hold())
                .register();
        apis.on("apisshop:sold", event -> getLogger().severe("FAILED: a plugin hears its own event"));
        getLogger().info("offered: " + offered);
    }

    private Data price(ApiOffer.Call call) {
        String item = call.request().text("item");
        return new Data()
                .with("price", item.equals("diamond") ? 12.5 : null)
                .with("caller", call.caller())
                .with("kind", call.callerKind().name());
    }

    private Data giveMoney(ApiOffer.Call call) {
        long amount = call.request().integer("amount");
        return new Data().with("given", amount > 0 && amount <= 1000);
    }

    /** Leaves a thread waiting for an answer that never comes, to be ended when this plugin is disabled. */
    private Data hold() {
        var answer = apis.find("apisclient", 1).callLater("never", new Data());
        Thread waiting = new Thread(() -> {
            try {
                answer.get();
                getLogger().severe("FAILED: an answer nobody gave");
            } catch (ExecutionException e) {
                getLogger().info("ok: the waiting thread of a disabled plugin goes on: " + e.getCause());
            } catch (InterruptedException e) {
                getLogger().severe("FAILED: interrupted");
            }
        });
        waiting.setDaemon(true);
        waiting.start();
        return new Data();
    }
}
