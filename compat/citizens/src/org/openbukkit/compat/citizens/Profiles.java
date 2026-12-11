// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.citizens;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.GameProfileRepository;
import com.mojang.authlib.ProfileLookupCallback;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Mojang's public profile services for Citizens' skins (Paper answers them with the server's own
 * services): names to UUIDs and a profile's signed {@code textures}. Called from Citizens' fetch
 * thread, never from a tick.
 */
final class Profiles implements GameProfileRepository {
    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final String BY_NAME = "https://api.mojang.com/users/profiles/minecraft/";
    private static final String SESSION = "https://sessionserver.mojang.com/session/minecraft/profile/";

    static final Profiles INSTANCE = new Profiles();

    private Profiles() {}

    private static JsonElement get(String url) throws IOException, InterruptedException {
        HttpResponse<String> r = HTTP.send(
                HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(10))
                        .header("Accept", "application/json")
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() == 204 || r.statusCode() == 404) {
            return null;
        }
        if (r.statusCode() != 200) {
            throw new IOException("HTTP " + r.statusCode() + " from " + url);
        }
        return JsonParser.parseString(r.body());
    }

    private static UUID uuid(String compact) {
        String s = compact.replace("-", "");
        return new UUID(Long.parseUnsignedLong(s.substring(0, 16), 16), Long.parseUnsignedLong(s.substring(16), 16));
    }

    @Override
    public void findProfilesByNames(String[] names, ProfileLookupCallback callback) {
        for (String name : names) {
            try {
                Optional<com.mojang.authlib.services.response.NameAndId> found = findProfileByName(name);
                if (found.isPresent()) {
                    callback.onProfileLookupSucceeded(
                            found.get().name(), found.get().id());
                } else {
                    callback.onProfileLookupFailed(name, new IOException("no such profile: " + name));
                }
            } catch (RuntimeException e) {
                callback.onProfileLookupFailed(name, e);
            }
        }
    }

    @Override
    public Optional<com.mojang.authlib.services.response.NameAndId> findProfileByName(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_]{1,16}")) {
            return Optional.empty();
        }
        try {
            JsonElement e = get(BY_NAME + name);
            if (e == null || !e.isJsonObject()) {
                return Optional.empty();
            }
            JsonObject o = e.getAsJsonObject();
            return Optional.of(new com.mojang.authlib.services.response.NameAndId(
                    uuid(o.get("id").getAsString()), o.get("name").getAsString()));
        } catch (IOException e) {
            throw new IllegalStateException(e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    /** A profile with its signed properties from Mojang's session server; the profile itself when it has none. */
    static GameProfile fill(GameProfile profile) throws IOException, InterruptedException {
        if (profile.id() == null) {
            return profile;
        }
        JsonElement e = get(SESSION + profile.id().toString().replace("-", "") + "?unsigned=false");
        if (e == null || !e.isJsonObject()) {
            return profile;
        }
        JsonObject o = e.getAsJsonObject();
        com.google.common.collect.Multimap<String, Property> map =
                com.google.common.collect.LinkedHashMultimap.create();
        JsonArray props = o.has("properties") ? o.getAsJsonArray("properties") : new JsonArray();
        for (JsonElement p : props) {
            JsonObject q = p.getAsJsonObject();
            String n = q.get("name").getAsString();
            map.put(
                    n,
                    new Property(
                            n,
                            q.get("value").getAsString(),
                            q.has("signature") ? q.get("signature").getAsString() : null));
        }
        String name = o.has("name") ? o.get("name").getAsString() : profile.name();
        return new GameProfile(profile.id(), name, new PropertyMap(map));
    }
}
