// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.bukkit.util.CachedServerIcon;

/** A server list icon: a 64×64 PNG as the status response's data URL. */
final class VServerIcon implements CachedServerIcon {
    private final String data;

    VServerIcon(String data) {
        this.data = data;
    }

    static VServerIcon load(File file) throws Exception {
        return load(ImageIO.read(file));
    }

    static VServerIcon load(BufferedImage image) throws Exception {
        if (image == null) {
            throw new IllegalArgumentException("not an image");
        }
        if (image.getWidth() != 64 || image.getHeight() != 64) {
            throw new IllegalArgumentException("a server icon must be 64x64 pixels");
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", png);
        return new VServerIcon("data:image/png;base64," + Base64.getEncoder().encodeToString(png.toByteArray()));
    }

    @Override
    public String getData() {
        return data;
    }

    @Override
    public boolean isEmpty() {
        return data == null;
    }
}
