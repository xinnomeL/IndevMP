package coop;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLConnection;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import org.lwjgl.opengl.GL11;

/** Adapts the skin URL to builds whose entity renderer only loads bundled textures. */
public final class EarlySkin {
    private static int activeTexture;
    private static final Map<String, BufferedImage> RECENT_SKINS =
            new java.util.LinkedHashMap<String, BufferedImage>(32, .75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
                    return size() > 128;
                }
            };

    private final Object textures;
    private final CompletableFuture<BufferedImage> download;
    private int texture;

    EarlySkin(Object textures, String name) {
        this.textures = textures;
        String key = name.toLowerCase(java.util.Locale.ROOT);
        BufferedImage cached;
        synchronized (RECENT_SKINS) {
            cached = RECENT_SKINS.get(key);
        }
        download = cached != null ? CompletableFuture.completedFuture(cached)
                : CompletableFuture.supplyAsync(() -> {
                    BufferedImage image = fetch(name);
                    if (image != null) {
                        synchronized (RECENT_SKINS) {
                            RECENT_SKINS.put(key, image);
                        }
                    }
                    return image;
                });
    }

    private static BufferedImage fetch(String name) {
        try {
            URL url = new URL("http://www.minecraft.net/skin/" + name + ".png");
            URLConnection request = openSkin(url);
            request.setConnectTimeout(5000);
            request.setReadTimeout(5000);
            request.connect();
            try (InputStream input = request.getInputStream()) {
                if (input == null) return null;
                BufferedImage image = ImageIO.read(input);
                if (image == null || image.getHeight() < image.getWidth() / 2) return null;
                BufferedImage skin = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = skin.createGraphics();
                try {
                    graphics.drawImage(image, 0, 0, 64, 32, 0, 0, image.getWidth(), image.getWidth() / 2, null);
                } finally {
                    graphics.dispose();
                }
                return skin;
            }
        } catch (IOException | RuntimeException exception) {
            return null;
        }
    }

    private static URLConnection openSkin(URL url) throws IOException {
        // Use LegacyFix's own route even when the launcher has already installed HTTP handlers.
        Method match = LegacyFixRoute.MATCH;
        if (match != null) {
            try {
                URLConnection request = (URLConnection) match.invoke(null, url);
                if (request != null) return request;
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // Older LegacyFix versions can still handle the ordinary URL.
            }
        }
        return url.openConnection();
    }

    private static final class LegacyFixRoute {
        private static final Method MATCH = find();

        private static Method find() {
            try {
                Class<?> handlers = Class.forName("uk.betacraft.legacyfix.proxy.URLHandlers",
                        false, EarlySkin.class.getClassLoader());
                return handlers.getMethod("matchHandler", URL.class);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return null;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, BufferedImage> loadedImages() {
        return (Map<Integer, BufferedImage>) Game.get(textures, "f_13058868");
    }

    void beginRender() {
        BufferedImage image = download.getNow(null);
        if (texture == 0 && image != null) {
            try {
                Method upload = textures.getClass().getDeclaredMethod("m_34657781", BufferedImage.class, int.class);
                upload.setAccessible(true);
                texture = GL11.glGenTextures();
                upload.invoke(textures, image, texture);
                loadedImages().put(texture, image);
            } catch (ReflectiveOperationException exception) {
                release();
                throw new IllegalStateException("Uploading early Indev skin", exception);
            }
        }
        activeTexture = texture;
    }

    static void endRender() {
        activeTexture = 0;
    }

    public static boolean bind(String resource) {
        if (activeTexture == 0 || !("/char.png".equals(resource) || "/mob/char.png".equals(resource))) return false;
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, activeTexture);
        return true;
    }

    void release() {
        if (texture != 0) {
            loadedImages().remove(texture);
            GL11.glDeleteTextures(texture);
            texture = 0;
        }
    }
}
