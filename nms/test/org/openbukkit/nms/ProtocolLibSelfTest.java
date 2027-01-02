// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.VecDelta;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;
import org.bukkit.util.Vector;

/**
 * What the layer's ProtocolLib has since its version 5.5: the movement wrappers, Mojang's values
 * in packets through converters, packet classes, and field access to any object. The layer's
 * classes are in a loader of their own, so they are called by name.
 */
final class ProtocolLibSelfTest {
    private ProtocolLibSelfTest() {}

    private static final String ROOT = "com.comphenix.protocol.";

    static void run() throws Exception {
        movement();
        converters();
        types();
        fields();
        dataWatcher();
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(ROOT + name);
    }

    /** Calls the method of a name that takes these arguments, a static one on a class. */
    private static Object call(Object on, String name, Object... arguments) throws Exception {
        Class<?> owner = on instanceof Class<?> c ? c : on.getClass();
        for (Method m : owner.getMethods()) {
            if (m.getName().equals(name)
                    && Modifier.isStatic(m.getModifiers()) == on instanceof Class<?>
                    && !m.isBridge()
                    && takes(m.getParameterTypes(), arguments)) {
                try {
                    return m.invoke(on instanceof Class<?> ? null : on, arguments);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    throw e.getCause() instanceof Exception cause ? cause : e;
                }
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name + Arrays.toString(arguments));
    }

    private static boolean takes(Class<?>[] types, Object[] arguments) {
        if (types.length != arguments.length) {
            return false;
        }
        for (int i = 0; i < types.length; i++) {
            Class<?> boxed =
                    java.lang.invoke.MethodType.methodType(types[i]).wrap().returnType();
            if (arguments[i] != null && !boxed.isInstance(arguments[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean fails(Class<? extends Exception> with, java.util.concurrent.Callable<?> action) {
        try {
            action.call();
            return false;
        } catch (Exception e) {
            return with.isInstance(e);
        }
    }

    /** The layer's container of a packet; its type gets the id the server would give. */
    private static Object container(Packet<?> packet) throws Exception {
        Object container = call(type("events.PacketContainer"), "fromPacket", packet);
        Object type = call(container, "getType");
        var id = type.getClass().getDeclaredField("id");
        id.setAccessible(true);
        id.set(type, (int) Nms.encode(packet)[0]);
        return container;
    }

    private static boolean encodes(Object container, Packet<?> packet) throws Exception {
        return Arrays.equals((byte[]) call(container, "encode"), Nms.encode(packet));
    }

    private static Object read(Object modifier) throws Exception {
        return call(modifier, "read", 0);
    }

    private static void movement() throws Exception {
        VecDelta delta = new VecDelta.Linear((short) 1, (short) -2, (short) 3);
        Object move = container(new ClientboundMoveEntityPacket.Pos(7, delta, true));
        Object deltas = call(move, "getVecDeltas");
        Object wrapped = read(deltas);
        SelfTest.check(
                call(wrapped, "getDeltaY").equals((short) -2)
                        && call(wrapped, "getHandle").equals(delta)
                        && fails(IllegalStateException.class, () -> call(wrapped, "getSteps"))
                        && read(call(call(move, "getModifier"), "withType", VecDelta.class))
                                .equals(delta)
                        && call(call(move, "getModifier"), "read", 1).equals(delta),
                "REL_ENTITY_MOVE has its delta as wrapper and as Mojang's");
        VecDelta steps = new VecDelta.Stepped(
                List.of(
                        new VecDelta.Stepped.DeltaStep((short) 1, (short) 2, (short) 3, 2),
                        new VecDelta.Stepped.DeltaStep((short) 4, (short) 5, (short) 6, 1)),
                true);
        Object stepped = call(type("wrappers.WrappedVecDelta"), "fromHandle", steps);
        call(deltas, "write", 0, stepped);
        SelfTest.check(
                encodes(move, new ClientboundMoveEntityPacket.Pos(7, steps, true))
                        && ((List<?>) call(stepped, "getSteps")).size() == 2
                        && fails(IllegalStateException.class, () -> call(stepped, "getDeltaX")),
                "REL_ENTITY_MOVE takes a stepped delta");

        var at = new PositionMoveRotation(new Vec3(1, 2, 3), new Vec3(0, .5, 0), 90, 45);
        Object position = container(new ClientboundPlayerPositionPacket(4, at, Set.of()));
        Object positions = call(position, "getPositionMoveRotation");
        Object moved = read(positions);
        call(moved, "setPosition", new Vector(5, 6, 7));
        boolean copied = encodes(position, new ClientboundPlayerPositionPacket(4, at, Set.of()));
        call(positions, "write", 0, moved);
        SelfTest.check(
                copied
                        && encodes(
                                position,
                                new ClientboundPlayerPositionPacket(
                                        4,
                                        new PositionMoveRotation(new Vec3(5, 6, 7), new Vec3(0, .5, 0), 90, 45),
                                        Set.of())),
                "POSITION takes a changed position once it is written");

        PositionPath path = PositionPath.of(new Vec3(1, 2, 3));
        Object sync = container(new ClientboundEntityPositionSyncPacket(7, path, 1, 2, 3, true));
        Object paths = call(sync, "getPositionPaths");
        Object linear = read(paths);
        call(paths, "write", 0, call(type("wrappers.WrappedPositionPath"), "linear", new Vector(4, 5, 6)));
        SelfTest.check(
                call(linear, "getEndPosition").equals(new Vector(1, 2, 3))
                        && encodes(
                                sync,
                                new ClientboundEntityPositionSyncPacket(
                                        7, PositionPath.of(new Vec3(4, 5, 6)), 1, 2, 3, true)),
                "ENTITY_POSITION_SYNC has its path");
    }

    private static void converters() throws Exception {
        var types = Nms.registries().lookupOrThrow(Registries.DAMAGE_TYPE);
        var packet = new ClientboundDamageEventPacket(
                7, types.getOrThrow(DamageTypes.CACTUS), 1, 2, Optional.of(new Vec3(1, 2, 3)));
        Object damage = container(packet);
        Class<?> bukkit = type("wrappers.BukkitConverters");
        Object from = call(damage, "getOptionals", call(bukkit, "getVectorConverter"));
        SelfTest.check(
                read(from).equals(Optional.of(new Vector(1, 2, 3))),
                "getOptionals reads Mojang's values through a converter");
        call(from, "write", 0, Optional.empty());
        var identity = call(type("wrappers.Converters"), "passthrough", DamageType.class);
        Object holders = call(damage, "getHolders", DamageType.class, identity);
        boolean held = read(holders) == types.getOrThrow(DamageTypes.CACTUS).value();
        call(holders, "write", 0, types.getOrThrow(DamageTypes.LAVA).value());
        SelfTest.check(
                held
                        && encodes(
                                damage,
                                new ClientboundDamageEventPacket(
                                        7, types.getOrThrow(DamageTypes.LAVA), 1, 2, Optional.empty())),
                "a packet takes optionals and holders written through converters");

        Object input =
                container(new ServerboundPlayerInputPacket(new Input(true, false, false, false, true, false, false)));
        Object wrapper = call(type("wrappers.AutoWrapper"), "wrap", Keys.class, Input.class);
        Object value = read(call(call(input, "getModifier"), "withType", Input.class));
        Keys keys = (Keys) call(wrapper, "wrap", value);
        SelfTest.check(
                keys.forward
                        && !keys.backward
                        && keys.jump
                        && call(wrapper, "unwrap", keys).equals(value),
                "AutoWrapper copies an object's fields both ways (NoCheatPlus)");
    }

    /** The fields of {@link Input}, in its order. */
    public static final class Keys {
        public boolean forward;
        public boolean backward;
        public boolean left;
        public boolean right;
        public boolean jump;
        public boolean shift;
        public boolean sprint;
    }

    private static void types() throws Exception {
        Class<?> types = type("PacketType");
        Object motion =
                type("PacketType$Play$Server").getField("ADD_ENTITY_MOTION").get(null);
        Object play = type("PacketType$Protocol").getField("PLAY").get(null);
        Object server = type("PacketType$Sender").getField("SERVER").get(null);
        SelfTest.check(
                call(types, "fromClass", ClientboundAddEntityMotionPacket.class) == motion
                        && call(motion, "getPacketClass") == ClientboundAddEntityMotionPacket.class
                        && call(types, "findCurrent", play, server, "AddEntityMotion") == motion
                        && fails(IllegalArgumentException.class, () -> call(types, "fromClass", String.class)),
                "packet types have Mojang's classes");

        Object swap = container(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND,
                net.minecraft.core.BlockPos.ZERO,
                net.minecraft.core.Direction.DOWN));
        Object digs = call(swap, "getPlayerDigTypes");
        Object dig = read(digs);
        byte[] before = (byte[]) call(swap, "encode");
        call(digs, "write", 0, dig);
        SelfTest.check(
                dig.toString().equals("SWAP_HELD_ITEMS") && Arrays.equals(before, (byte[]) call(swap, "encode")),
                "enum constants with another name in Minecraft go both ways");

        StringBuilder missing = new StringBuilder();
        for (Method m : type("utility.MinecraftReflection").getMethods()) {
            if (Modifier.isStatic(m.getModifiers())
                    && m.getParameterCount() == 0
                    && (m.getReturnType() == Class.class || m.getReturnType() == Optional.class)) {
                try {
                    if (m.invoke(null) instanceof Optional<?> o && o.isEmpty()) {
                        missing.append(' ').append(m.getName());
                    }
                } catch (java.lang.reflect.InvocationTargetException e) {
                    missing.append(' ').append(m.getName());
                }
            }
        }
        SelfTest.check(missing.isEmpty(), "MinecraftReflection finds its classes" + missing);
    }

    private static class Base {
        private final String name = new String("a");
    }

    private static final class Sub extends Base {
        static int shared;
        private int number = 1;
        private Integer boxed = 2;
    }

    private static void fields() throws Exception {
        Object all = call(type("reflect.StructureModifier"), "forClass", Sub.class);
        Sub target = new Sub();
        Object on = call(all, "withTarget", target);
        call(call(on, "withType", int.class), "write", 0, 5);
        SelfTest.check(
                call(on, "getValues").equals(List.of(5, 2, "a"))
                        && call(call(on, "withType", Integer.class), "size").equals(1)
                        && target.number == 5
                        && call(on, "readSafely", 9) == null
                        && fails(IllegalStateException.class, () -> read(all)),
                "StructureModifier reads and writes the fields of any object");
    }

    private static void dataWatcher() throws Exception {
        Object watcher = type("wrappers.WrappedDataWatcher").getConstructor().newInstance();
        call(watcher, "setByte", 0, (byte) 0x20, false);
        call(watcher, "setObject", 0, (byte) 0x40);
        Object values = call(watcher, "toDataValueCollection");
        Object value = ((List<?>) values).getFirst();
        SelfTest.check(
                call(watcher, "getByte", 0).equals((byte) 0x40)
                        && call(watcher, "size").equals(1)
                        && call(value, "getValue").equals((byte) 0x40)
                        && fails(IllegalArgumentException.class, () -> call(watcher, "setObject", 1, (byte) 1)),
                "WrappedDataWatcher holds metadata values");
    }
}
