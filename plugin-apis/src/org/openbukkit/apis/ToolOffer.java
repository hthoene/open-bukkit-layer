// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.apis;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.openbukkit.apis.PluginApis.PluginKind;

/**
 * Functions you offer to AI agents ({@link PluginApis#offerTools}). A server's owner may let an AI agent
 * help on the server. A plugin that connects AI agents finds the functions {@code <your id>:tools} of every
 * other plugin, reads what they are for, and calls them. The description, and whether a function is open or
 * restricted, follow from {@link Tool}. When nobody reads them, nothing happens.
 *
 * <pre>{@code
 * PluginApis.of(this).offerTools()
 *         .tool(Tool.read("get_price", "Tells what an item costs in the shop.").input(schema), call -> {
 *             Double price = prices.get(call.request().text("item"));
 *             return price != null
 *                     ? Reply.done(new Data().with("price", price))
 *                     : Reply.refused("not-found", "The shop does not sell this item.");
 *         })
 *         .register();
 * }</pre>
 *
 * Every plugin can call a tool, not only one that connects agents, and nobody checks the request against
 * {@link Tool#input} for you: read and check everything first, then change something.
 */
public final class ToolOffer {
    /** The version of the agreement that is kept here, which is the version of the functions. */
    private static final int[] VERSION = {1, 1};
    /** The field of a request that says who asks. */
    private static final String BY = "_by";

    /** A tool that answers at once, on the main thread. */
    @FunctionalInterface
    public interface Now {
        /** Answers the call. */
        Reply run(Call call) throws Exception;
    }

    /** A tool that answers later. What it throws is its answer. */
    @FunctionalInterface
    public interface Later {
        /** Takes the call, on the main thread; {@code answer} may be sent from any thread. */
        void run(Call call, Answer answer) throws Exception;
    }

    /** Tells how far an order is. */
    @FunctionalInterface
    public interface Orders {
        /** Answers how far the order is, on the main thread. */
        OrderState run(Follow follow) throws Exception;
    }

    /**
     * A call of a tool.
     *
     * @param request what it asks
     * @param caller the id of the plugin that calls. The server says it, so nobody can lie about it
     * @param callerKind what kind of plugin that is
     * @param agent the name of the agent that asks, as the plugin that calls says. Null when it says nothing,
     *     or is in a sandbox and the tool is open: then nobody vouches for it
     * @param confirmed whether <b>a person has agreed to exactly this request</b>. The plugin that calls says
     *     so; it is false for one in a sandbox when the tool is open
     * @param preview whether to <b>say only what would happen</b>, and change nothing. Never set for a tool
     *     without {@link Tool#preview}
     */
    public record Call(
            Data request, String caller, PluginKind callerKind, String agent, boolean confirmed, boolean preview) {
        static Call read(ApiOffer.Call call, boolean open) {
            Data request = new Data();
            request.fields().putAll(call.request().fields());
            Data by = request.fields().remove(BY) instanceof Data data ? data : new Data();
            // Every plugin in a sandbox may call what is open, so nobody has allowed this one to speak for an
            // agent or a person.
            boolean believed = !open || call.callerKind() != PluginKind.SANDBOXED;
            String agent = by.get("agent") == null ? null : by.text("agent");
            boolean confirmed = by.get("confirmed") != null && by.bool("confirmed");
            boolean preview = by.get("preview") != null && by.bool("preview");
            return new Call(
                    request, call.caller(), call.callerKind(), believed ? agent : null, believed && confirmed, preview);
        }
    }

    /**
     * Somebody asks how far an order is.
     *
     * @param id the id, as {@link Reply#order} gave it
     * @param cancel the order shall stop. It may do so later and be {@link OrderState#running} until then
     * @param call who asks
     */
    public record Follow(String id, boolean cancel, Call call) {}

    /** How far an order is. */
    public static final class OrderState {
        private final Data data;

        private OrderState(Data data) {
            this.data = data;
        }

        /** There is no such order. */
        public static OrderState unknown() {
            return new OrderState(
                    Reply.refused("not-found", "There is no such order.").data(false));
        }

        /**
         * It goes on. {@code share} is what is done of it, from 0 to 1, or null; {@code text} what it is doing,
         * in a few words, or null.
         */
        public static OrderState running(Double share, String text) {
            Double known = share == null || share.isNaN() ? null : Double.valueOf(Math.clamp(share, 0.0, 1.0));
            return new OrderState(new Data().with("share", known).with("text", text));
        }

        /** It is done: the answer the tool gives, as in {@link Reply#done}. */
        public static OrderState done(Data answer) {
            return new OrderState(new Data().with("end", "done").with("answer", Reply.fields(answer)));
        }

        /** It has not worked or was stopped, and a part may have happened. */
        public static OrderState failed(String why) {
            return new OrderState(new Data().with("end", "failed").with("text", why));
        }
    }

    /** The answer a tool still owes. Send it within 30 seconds. */
    public static final class Answer {
        private final ApiOffer.Answer answer;
        private final boolean orders;

        private Answer(ApiOffer.Answer answer, boolean orders) {
            this.answer = answer;
            this.orders = orders;
        }

        /** Answers the call, from any thread; whether the caller still waited for it. */
        public boolean send(Reply reply) {
            return answer.send(reply.data(orders));
        }

        /** Answers with a failure; the caller gets the text. */
        public boolean fail(String why) {
            return answer.fail(why);
        }
    }

    private final ApiOffer offer;
    private final List<Tool> tools = new ArrayList<>();
    private String guide;
    private boolean orders;
    private volatile Data description;

    ToolOffer(PluginApis apis) {
        offer = apis.offer(apis.id() + ":tools", VERSION[0], VERSION[1]).open(Tool.DESCRIBE, call -> description);
    }

    /** Says how the tools work together, in at most 4000 letters. */
    public ToolOffer guide(String text) {
        guide = text;
        return this;
    }

    /** Adds a tool that answers at once. Whether it is open or restricted follows from its class. */
    public ToolOffer tool(Tool tool, Now run) {
        Objects.requireNonNull(run, "run");
        boolean open = tool.isOpen();
        ApiOffer.Now now = raw -> {
            Call call = Call.read(raw, open);
            return (refuses(tool, call) ? noPreview() : run.run(call)).data(tool.orders);
        };
        if (open) {
            offer.open(tool.name, now);
        } else {
            offer.restricted(tool.name, now);
        }
        tools.add(tool);
        return this;
    }

    /** Adds a tool that answers later, for example after asking a database. */
    public ToolOffer toolLater(Tool tool, Later run) {
        Objects.requireNonNull(run, "run");
        tool.later = true;
        boolean open = tool.isOpen();
        ApiOffer.Later later = (raw, sender) -> {
            Answer answer = new Answer(sender, tool.orders);
            Call call = Call.read(raw, open);
            if (refuses(tool, call)) {
                answer.send(noPreview());
            } else {
                run.run(call, answer);
            }
        };
        if (open) {
            offer.openLater(tool.name, later);
        } else {
            offer.restrictedLater(tool.name, later);
        }
        tools.add(tool);
        return this;
    }

    private static boolean refuses(Tool tool, Call call) {
        return call.preview() && !tool.preview;
    }

    private static Reply noPreview() {
        return Reply.refused(
                "no-preview", "This function cannot say beforehand what it would do. Nothing has changed.");
    }

    /**
     * Tells how far the orders are that tools gave with {@link Reply#order}, and stops one when {@link
     * Follow#cancel} is set. It is asked about once a second until the order has ended, so keep the end for
     * some minutes. It is restricted.
     */
    public ToolOffer orders(Orders run) {
        Objects.requireNonNull(run, "run");
        offer.restricted(Tool.ORDER, raw -> {
            Call call = Call.read(raw, false);
            Data request = call.request();
            boolean cancel = request.get("cancel") != null && request.bool("cancel");
            return run.run(new Follow(request.text(Tool.ORDER), cancel, call)).data;
        });
        orders = true;
        return this;
    }

    /**
     * Offers the tools, in place of those you offered before. False where that is not possible, as {@link
     * ApiOffer#register}.
     *
     * @throws PluginCallException for a description agents cannot read, also on Paper; the text names the
     *     tool, the field and what is wrong
     */
    public boolean register() {
        description = Tool.description(tools, guide, orders);
        return offer.register();
    }

    /** Takes the tools back before your plugin is disabled, which does it too. */
    public void withdraw() {
        offer.withdraw();
    }
}
