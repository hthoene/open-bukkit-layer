// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.awt.Color;
import java.awt.Image;
import java.util.Arrays;
import org.bukkit.craftbukkit.map.CraftMapCanvas;
import org.bukkit.map.MapCursorCollection;
import org.bukkit.map.MapFont;
import org.bukkit.map.MapPalette;
import org.bukkit.map.MapView;

/**
 * One renderer's drawing on a map: 128 by 128 map colour ids, {@link #UNSET} where it draws
 * nothing (what the renderers before it drew shows through). It keeps its pixels between renders.
 */
final class VMapCanvas extends CraftMapCanvas {
    static final int SIZE = 128;
    /** A pixel the renderer left alone. */
    private static final byte UNSET = -1;

    private final VMapView view;
    private final byte[] pixels = new byte[SIZE * SIZE];
    /** What the renderers before this one drew in the current render. */
    byte[] base = new byte[SIZE * SIZE];

    private MapCursorCollection cursors = new MapCursorCollection();

    VMapCanvas(VMapView view) {
        this.view = view;
        Arrays.fill(pixels, UNSET);
    }

    @Override
    public byte[] getBuffer() {
        if (NmsMode.running()) {
            view.mirrorBuffer(pixels);
        }
        return pixels;
    }

    /** All pixels from {@code colors} (the world renderer). */
    void fill(byte[] colors) {
        System.arraycopy(colors, 0, pixels, 0, Math.min(colors.length, pixels.length));
    }

    /** Draws the pixels this canvas set over {@code image}. */
    void drawOnto(byte[] image) {
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] != UNSET) {
                image[i] = pixels[i];
            }
        }
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < SIZE && y < SIZE;
    }

    @Override
    public MapView getMapView() {
        return view;
    }

    /** The cursors a plugin keeps on the canvas; the markers clients see are the server's. */
    @Override
    public MapCursorCollection getCursors() {
        return cursors;
    }

    @Override
    public void setCursors(MapCursorCollection cursors) {
        this.cursors = cursors;
    }

    @Override
    public void setPixel(int x, int y, byte color) {
        if (inside(x, y)) {
            pixels[y * SIZE + x] = color;
        }
    }

    @Override
    public byte getPixel(int x, int y) {
        return inside(x, y) ? pixels[y * SIZE + x] : 0;
    }

    @Override
    public byte getBasePixel(int x, int y) {
        return inside(x, y) ? base[y * SIZE + x] : 0;
    }

    @SuppressWarnings("deprecation")
    @Override
    public void setPixelColor(int x, int y, Color color) {
        setPixel(x, y, color == null ? UNSET : MapPalette.matchColor(color));
    }

    @SuppressWarnings("deprecation")
    @Override
    public Color getPixelColor(int x, int y) {
        byte p = getPixel(x, y);
        return p == UNSET ? null : MapPalette.getColor(p);
    }

    @SuppressWarnings("deprecation")
    @Override
    public Color getBasePixelColor(int x, int y) {
        return MapPalette.getColor(getBasePixel(x, y));
    }

    @SuppressWarnings("deprecation")
    @Override
    public void drawImage(int x, int y, Image image) {
        byte[] bytes = MapPalette.imageToBytes(image);
        int width = image.getWidth(null);
        int height = image.getHeight(null);
        for (int dx = 0; dx < width; dx++) {
            for (int dy = 0; dy < height; dy++) {
                setPixel(x + dx, y + dy, bytes[dy * width + dx]);
            }
        }
    }

    /**
     * Text in a map font from {@code (x, y)}, dark grey; {@code §<colour id>;} switches the colour,
     * a line break starts a new line.
     */
    @Override
    public void drawText(int x, int y, MapFont font, String text) {
        int left = x;
        byte color = MapPalette.DARK_GRAY;
        if (!font.isValid(text)) {
            throw new IllegalArgumentException("text contains invalid characters");
        }
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\n') {
                x = left;
                y += font.getHeight() + 1;
                continue;
            }
            if (ch == '§') {
                int end = text.indexOf(';', i);
                if (end < 0) {
                    throw new IllegalArgumentException("text has a colour code without ';'");
                }
                try {
                    color = Byte.parseByte(text.substring(i + 1, end));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("text has an invalid colour code", e);
                }
                i = end;
                continue;
            }
            MapFont.CharacterSprite sprite = font.getChar(ch);
            for (int r = 0; r < font.getHeight(); r++) {
                for (int c = 0; c < sprite.getWidth(); c++) {
                    if (sprite.get(r, c)) {
                        setPixel(x + c, y + r, color);
                    }
                }
            }
            x += sprite.getWidth() + 1;
        }
    }
}
