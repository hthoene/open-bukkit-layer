// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit.compat.floodgate;

import dev.vanillite.jvm.Native;
import dev.vanillite.jvm.abi.Abi;
import dev.vanillite.jvm.abi.Host;
import java.lang.foreign.MemorySegment;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Forms sent through the Bedrock frontend ({@code bedrock_send_form}) and their answers
 * ({@code BEDROCK_FORM_RESPONSE}, on the global owner): the answer, {@code "null"} when the
 * player closed the form, goes to the form's handler.
 */
final class Forms {
    private Forms() {}

    /** Takes the answer of a form (its JSON, or {@code "null"}). */
    interface Answer {
        void accept(String data) throws Exception;
    }

    private record Pending(UUID player, Answer answer) {}

    /** Sent forms by id; guarded by the class (an answer may come before {@code send} stored it). */
    private static final Map<Integer, Pending> PENDING = new HashMap<>();

    static synchronized boolean send(UUID player, String json, Answer answer) {
        if (!VanilliteFloodgateApi.SUPPORTED || player == null || json == null) {
            return false;
        }
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        if (Host.bedrock_send_form(Native.plugin, s.uuid(player), s.str(json), out) != Abi.status.OK) {
            return false;
        }
        PENDING.put(out.get(JAVA_INT, 0), new Pending(player, answer));
        return true;
    }

    static void answer(MemorySegment header) {
        MemorySegment e = header.reinterpret(Abi.BedrockFormEvent.SIZE);
        int id = e.get(JAVA_INT, Abi.BedrockFormEvent.form);
        UUID player = Native.uuid(e.asSlice(Abi.BedrockFormEvent.player, Abi.Uuid.SIZE));
        Pending pending;
        synchronized (Forms.class) {
            pending = PENDING.get(id);
            if (pending == null || !pending.player.equals(player)) {
                return;
            }
            PENDING.remove(id);
        }
        String data = e.get(JAVA_INT, Abi.BedrockFormEvent.closed) != 0 ? "null"
                : Native.string(e.asSlice(Abi.BedrockFormEvent.data, Abi.Str.SIZE));
        try {
            pending.answer.accept(data);
        } catch (Throwable t) {
            Native.log(Abi.log_level.ERROR, "[floodgate] A form handler failed: " + Native.trace(t));
        }
    }

    static synchronized void forget(UUID player) {
        PENDING.values().removeIf(p -> p.player.equals(player));
    }
}
