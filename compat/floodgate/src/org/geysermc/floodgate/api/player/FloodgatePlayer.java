// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api.player;

import java.util.UUID;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.util.FormBuilder;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.util.DeviceOs;
import org.geysermc.floodgate.util.InputMode;
import org.geysermc.floodgate.util.LinkedPlayer;
import org.geysermc.floodgate.util.UiProfile;

/** A Bedrock player. */
public interface FloodgatePlayer {
    String getJavaUsername();

    UUID getJavaUniqueId();

    UUID getCorrectUniqueId();

    String getCorrectUsername();

    String getVersion();

    String getUsername();

    String getXuid();

    DeviceOs getDeviceOs();

    String getLanguageCode();

    UiProfile getUiProfile();

    InputMode getInputMode();

    boolean isFromProxy();

    LinkedPlayer getLinkedPlayer();

    boolean isLinked();

    default boolean sendForm(Form form) {
        return FloodgateApi.getInstance().sendForm(getCorrectUniqueId(), form);
    }

    default boolean sendForm(FormBuilder<?, ?, ?> formBuilder) {
        return FloodgateApi.getInstance().sendForm(getCorrectUniqueId(), formBuilder);
    }

    @Deprecated
    default boolean sendForm(org.geysermc.cumulus.Form<?> form) {
        return FloodgateApi.getInstance().sendForm(getCorrectUniqueId(), form);
    }

    @Deprecated
    default boolean sendForm(org.geysermc.cumulus.util.FormBuilder<?, ?> formBuilder) {
        return FloodgateApi.getInstance().sendForm(getCorrectUniqueId(), formBuilder);
    }

    default boolean transfer(String address, int port) {
        return FloodgateApi.getInstance().transferPlayer(getCorrectUniqueId(), address, port);
    }

    boolean hasProperty(PropertyKey key);

    boolean hasProperty(String key);

    <T> T getProperty(PropertyKey key);

    <T> T getProperty(String key);

    <T> T removeProperty(PropertyKey key);

    <T> T removeProperty(String key);

    <T> T addProperty(PropertyKey key, Object value);

    <T> T addProperty(String key, Object value);

    default <T extends FloodgatePlayer> T as(Class<T> type) {
        return type.cast(this);
    }
}
