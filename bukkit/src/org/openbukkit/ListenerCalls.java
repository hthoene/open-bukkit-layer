// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassHierarchyResolver;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.CodeElement;
import java.lang.classfile.CodeTransform;
import java.lang.classfile.MethodModel;
import java.lang.classfile.Opcode;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.RegisteredListener;

/**
 * A plugin's own {@code HandlerList.register} and {@code registerAll} calls (listeners added
 * without the plugin manager) go through {@link #register} and {@link #registerAll}: their
 * classes are rewritten when they load, so that a resting native subscription ({@link
 * RestingEvents}) is armed before the new listener may hear its next event. Classes that never
 * name {@code HandlerList} are not touched.
 */
public final class ListenerCalls {
    private ListenerCalls() {}

    private static final String HANDLER_LIST = "org/bukkit/event/HandlerList";
    private static final byte[] NAME = HANDLER_LIST.getBytes(StandardCharsets.ISO_8859_1);
    private static final ClassDesc SELF = ClassDesc.of("org.openbukkit.ListenerCalls");
    private static final ClassDesc CD_HANDLER_LIST = ClassDesc.of("org.bukkit.event.HandlerList");
    private static final MethodTypeDesc REGISTER =
            MethodTypeDesc.of(ConstantDescs.CD_void, ClassDesc.of("org.bukkit.plugin.RegisteredListener"));
    private static final MethodTypeDesc REGISTER_ALL =
            MethodTypeDesc.of(ConstantDescs.CD_void, ClassDesc.of("java.util.Collection"));

    // Called by rewritten plugin classes.

    /** {@code handlers.register(listener)}, then arms what the listener hears. */
    public static void register(HandlerList handlers, RegisteredListener listener) {
        handlers.register(listener);
        RestingEvents.listened();
    }

    /** {@code handlers.registerAll(listeners)}, then arms what the listeners hear. */
    public static void registerAll(HandlerList handlers, Collection<RegisteredListener> listeners) {
        handlers.registerAll(listeners);
        RestingEvents.listened();
    }

    /** The class with its {@code HandlerList.register}/{@code registerAll} calls redirected. */
    static byte[] rewrite(byte[] bytes, VPluginClassLoader plugin) {
        if (LegacyNames.indexOf(bytes, NAME) < 0) {
            return bytes;
        }
        ClassModel model;
        try {
            model = ClassFile.of().parse(bytes);
        } catch (IllegalArgumentException e) {
            return bytes;
        }
        boolean any = false;
        for (MethodModel m : model.methods()) {
            for (CodeElement e : m.code().map(c -> c.elementList()).orElse(List.of())) {
                any |= e instanceof InvokeInstruction ii && redirected(ii) != null;
            }
        }
        if (!any) {
            return bytes;
        }
        CodeTransform code = (b, e) -> {
            if (e instanceof InvokeInstruction ii) {
                MethodTypeDesc to = redirected(ii);
                if (to != null) {
                    // The same operands: the list, then the argument.
                    b.invokestatic(SELF, ii.name().stringValue(), to);
                    return;
                }
            }
            b.with(e);
        };
        ClassHierarchyResolver files = ClassHierarchyResolver.ofResourceParsing(d -> plugin == null
                ? null
                : plugin.classFile(
                        d.descriptorString().substring(1, d.descriptorString().length() - 1)));
        ClassFile cf = ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.defaultResolver()
                .orElse(files)
                .orElse(d -> ClassHierarchyResolver.ClassHierarchyInfo.ofClass(ConstantDescs.CD_Object))));
        try {
            return cf.transformClass(model, ClassTransform.transformingMethodBodies(code));
        } catch (RuntimeException e) {
            return bytes;
        }
    }

    /** The static method a call becomes (its type); null when it stays. */
    private static MethodTypeDesc redirected(InvokeInstruction ii) {
        if (ii.opcode() != Opcode.INVOKEVIRTUAL || !ii.owner().asInternalName().equals(HANDLER_LIST)) {
            return null;
        }
        String name = ii.name().stringValue();
        if (name.equals("register") && ii.typeSymbol().equals(REGISTER)) {
            return MethodTypeDesc.of(ConstantDescs.CD_void, CD_HANDLER_LIST, REGISTER.parameterType(0));
        }
        if (name.equals("registerAll") && ii.typeSymbol().equals(REGISTER_ALL)) {
            return MethodTypeDesc.of(ConstantDescs.CD_void, CD_HANDLER_LIST, REGISTER_ALL.parameterType(0));
        }
        return null;
    }
}
