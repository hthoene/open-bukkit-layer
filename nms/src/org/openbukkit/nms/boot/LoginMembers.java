// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms.boot;

import java.lang.classfile.ClassFile;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;

/** Paper's members of a login ({@code ServerLoginPacketListenerImpl}) that Mojang's class has not. */
final class LoginMembers {
    private LoginMembers() {}

    /** Paper's {@code disconnect(String)} of a login: Mojang's {@code disconnect(Component.literal(reason))}. */
    static MojangLoader.Member disconnect() {
        ClassDesc component = ClassDesc.ofInternalName("net/minecraft/network/chat/Component");
        MethodTypeDesc literal = MethodTypeDesc.of(
                ClassDesc.ofInternalName("net/minecraft/network/chat/MutableComponent"), ConstantDescs.CD_String);
        return new MojangLoader.Member(
                "disconnect",
                "(Ljava/lang/String;)V",
                ClassFile.ACC_PUBLIC,
                code -> code.aload(0)
                        .aload(1)
                        .invokestatic(component, "literal", literal, true)
                        .invokevirtual(
                                ClassDesc.ofInternalName(MojangLoader.LOGIN_LISTENER),
                                "disconnect",
                                MethodTypeDesc.of(ConstantDescs.CD_void, component))
                        .return_());
    }

    /**
     * Paper's {@code startClientVerification(GameProfile)} of a login before Minecraft 26.4
     * (Floodgate gives a Bedrock player's login its profile with it): Mojang's
     * {@code startOfflineClientVerification}, which took its place.
     */
    static MojangLoader.Member startClientVerification() {
        MethodTypeDesc type = MethodTypeDesc.ofDescriptor("(Lcom/mojang/authlib/GameProfile;)V");
        return new MojangLoader.Member(
                "startClientVerification",
                type.descriptorString(),
                ClassFile.ACC_PUBLIC,
                code -> code.aload(0)
                        .aload(1)
                        .invokespecial(
                                ClassDesc.ofInternalName(MojangLoader.LOGIN_LISTENER),
                                "startOfflineClientVerification",
                                type)
                        .return_());
    }
}
