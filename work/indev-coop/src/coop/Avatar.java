package coop;

import org.lwjgl.opengl.GL11;

/** A render-only vanilla player. It never enters the world's entity list. */
final class Avatar {
    private static final float PROTOTYPE_EYE_HEIGHT = 1.62f;
    // Top of the bundled test2.md3 after the native rotation and .02 scale.
    private static final float PROTOTYPE_MODEL_TOP = 2.353f;
    private static final float PROTOTYPE_LABEL_GAP = .2f;
    private final Object player;
    private final Object dispatcher;
    private final Object renderer;
    private final Object world;
    private final Object worldRenderer;
    private long hurtUntil;
    private final EarlySkin earlySkin;

    Avatar(Object world, Object client, String name) {
        this.world = world;
        player = Game.newPlayerModel(world);
        worldRenderer = Game.get(client, "f_48619021");
        dispatcher = Game.dispatcher(world, worldRenderer);
        try {
            if (BuildProfile.CURRENT.usesIndexedInventory()) {
                renderer = dispatcher;
            } else if (BuildProfile.CURRENT.usesEarlyFebruaryEngine()) {
                java.util.Map<?, ?> renderers = (java.util.Map<?, ?>) Game.get(dispatcher, "f_02688189");
                renderer = findRenderer(renderers, player.getClass());
            } else {
                renderer = Game.type(world, "C_34859172").getConstructor().newInstance();
                Game.call(renderer, "m_89209993", dispatcher);
            }
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Creating remote player renderer", exception);
        }
        earlySkin = BuildProfile.CURRENT.usesEarlyFebruaryEngine() && BuildProfile.CURRENT.hasLimbSwing()
            && worldRenderer != null && name.matches("[A-Za-z0-9_]{1,16}")
            ? new EarlySkin(Game.get(worldRenderer, "f_38343582"), name) : null;
        if (!BuildProfile.CURRENT.usesEarlyFebruaryEngine() && worldRenderer != null
                && name.matches("[A-Za-z0-9_]{1,16}")) {
            // Use Indev's own URL and downloader. LegacyFix's proxy handles resolution and conversion.
            Game.put(player, "f_22410523", "http://www.minecraft.net/skin/" + name + ".png");
            Game.call(worldRenderer, "m_39925999", player);
        }
    }

    private static Object findRenderer(java.util.Map<?, ?> renderers, Class<?> playerType) {
        // February 1 and 2 register the humanoid renderer on the player's superclass.
        for (Class<?> type = playerType; type != null; type = type.getSuperclass()) {
            Object renderer = renderers.get(type);
            if (renderer != null) return renderer;
        }
        throw new IllegalStateException("No native player renderer for " + playerType.getName());
    }

    void releaseSkin() {
        if (BuildProfile.CURRENT.usesEarlyFebruaryEngine()) {
            if (earlySkin != null) earlySkin.release();
            return;
        }
        if (worldRenderer != null && Game.get(player, "f_22410523") != null) {
            Game.call(worldRenderer, "m_93054695", player);
            Game.put(player, "f_22410523", null);
        }
    }

    void render(Pose from, Pose to, float delta, String name, Object client, Object cameraPosition, long deathAt) {
        Game.put(player, "f_09368719", from.x);
        Game.put(player, "f_93723721", from.y);
        Game.put(player, "f_84066837", from.z);
        Game.put(player, "f_78826675", to.x);
        Game.put(player, "f_31030949", to.y);
        Game.put(player, "f_97691941", to.z);
        // Convert the camera angles only for the model. The wire and the local camera
        // still use the original build's angles.
        float yawOffset = BuildProfile.CURRENT.avatarYawOffset();
        float headYaw = to.yaw + yawOffset;
        float previousYaw = headYaw - (float) Math.IEEEremainder(to.yaw - from.yaw, 360.0);
        Game.put(player, "f_74900774", previousYaw);
        Game.put(player, "f_80130373", headYaw);
        float bodyYaw = to.bodyYaw + yawOffset;
        float previousBodyYaw = bodyYaw - (float) Math.IEEEremainder(to.bodyYaw - from.bodyYaw, 360.0);
        Game.put(player, "f_14416847", previousBodyYaw);
        Game.put(player, "f_21972499", bodyYaw);
        Game.put(player, "f_45219594", from.pitch);
        Game.put(player, "f_03549461", to.pitch);
        if (BuildProfile.CURRENT.hasLimbSwing()) {
            Game.put(player, "f_47083104", from.stride);
            Game.put(player, "f_18020014", to.stride);
            Game.put(player, Game.limbPhaseField(), to.phase);
        } else {
            Game.put(player, "f_41909716", Game.integer(Game.get(client, Game.PLAYER), "f_41909716"));
        }
        float x = from.x + (to.x - from.x) * delta;
        float y = from.y + (to.y - from.y) * delta;
        float z = from.z + (to.z - from.z) * delta;
        float yaw = previousYaw + (headYaw - previousYaw) * delta;
        // Later player renderers subtract the entity's eye height internally.
        float renderY = BuildProfile.CURRENT.avatarRendererUsesFeet()
            ? y - Game.decimal(player, "f_85480687") : y;
        float light = (Float) Game.call(world, "m_80119644", (int) x, (int) y, (int) z);
        long now = System.nanoTime();
        float deathAge = deathAt == 0 ? 0 : Math.min(20f, 1f + (float) (now - deathAt) / Wire.TICK_NANOS);
        int deathTicks = (int) deathAge;
        Game.put(player, "f_74213954", deathTicks);
        Game.put(player, "f_51635995", now < hurtUntil ? 1 : 0);
        GL11.glColor3f(light, light, light);
        if (earlySkin != null) earlySkin.beginRender();
        try {
            if (BuildProfile.CURRENT.hasCreativePicker()) {
                renderPrototypeModel(worldRenderer, renderer, x, prototypeModelY(y), z, bodyYaw, light);
            } else if (BuildProfile.CURRENT.hasAppletGenerator()) {
                Game.call(renderer, "m_58971924", player, Game.get(worldRenderer, "f_38343582"), x, y, z, light, delta);
            } else if (BuildProfile.CURRENT.usesIndexedInventory()) {
                Game.call(renderer, "m_58971924", player, Game.get(worldRenderer, "f_38343582"), delta);
            } else {
                Game.call(renderer, "m_58971924", player, x, renderY, z, yaw, deathTicks == 0 ? delta : deathAge - deathTicks);
            }
        } finally {
            if (earlySkin != null) EarlySkin.endRender();
        }
        if (!BuildProfile.CURRENT.usesIndexedInventory()) {
            Game.call(renderer, "m_05442216", player, x, renderY, z, delta);
        }
    }

    static void renderName(Object client, Object cameraPosition, String name, float x, float y, float z) {
        Pose camera = Game.readPlayer(Game.get(client, Game.PLAYER));
        if (name != null && camera != null) {
            float labelY = BuildProfile.CURRENT.hasCreativePicker()
                ? prototypeModelY(y) + PROTOTYPE_MODEL_TOP + PROTOTYPE_LABEL_GAP : y + .78f;
            float dx = x - Game.decimal(cameraPosition, "f_96140729");
            float dy = labelY - Game.decimal(cameraPosition, "f_95060918");
            float dz = z - Game.decimal(cameraPosition, "f_88390642");
            float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            Object options = Game.get(client, "f_58088711");
            int viewDistance = Game.integer(options, "f_97289845");
            if (distance <= renderLimit(viewDistance)) {
                nameplate(Game.get(client, "f_21497584"), name, camera, x, labelY, z, labelScale(distance));
            }
        }
    }

    private static float prototypeModelY(float eyeY) {
        return eyeY - PROTOTYPE_EYE_HEIGHT;
    }

    static void renderPrototypeModel(Object worldRenderer, Object renderer, float x, float y, float z,
                                     float yaw, float light) {
        Object textures = Game.get(worldRenderer, "f_38343582");
        int texture = (Integer) Game.call(textures, "m_33729172", "/cube-nes.png");
        Object model = ((Object[]) Game.get(renderer, "f_43523250"))[0];
        if (model == null) return;
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glTranslatef(x, y, z);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glRotatef(-yaw + 180f, 0, 1, 0);
            GL11.glColor3f(light, light, light);
            GL11.glRotatef(-90f, 1, 0, 0);
            GL11.glScalef(.02f, -.02f, .02f);
            GL11.glEnable(GL11.GL_NORMALIZE);
            Game.call(model, "m_56517226", 0, 0, 0f);
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    void hurt(int ticks) {
        hurtUntil = System.nanoTime() + ticks * Wire.TICK_NANOS;
    }

    void armor(StackData[] armor) {
        Game.setArmor(world, player, armor);
    }

    void pickup(Object client, Object item, Pose pose) {
        Game.put(player, "f_09368719", pose.x);
        Game.put(player, "f_93723721", pose.y);
        Game.put(player, "f_84066837", pose.z);
        Game.put(player, "f_78826675", pose.x);
        Game.put(player, "f_31030949", pose.y);
        Game.put(player, "f_97691941", pose.z);
        try {
            Object effect = Game.type(world, "C_82879708").getConstructor(world.getClass(),
                Game.type(world, "C_42232651"), Game.type(world, "C_74425583"), float.class)
                .newInstance(world, item, player, -.5f);
            Game.call(Game.get(client, "f_49464910"), "m_20116138", effect);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Creating native pickup animation", exception);
        }
    }

    static int renderLimit(int viewDistance) {
        return 512 >> (Math.max(0, Math.min(3, viewDistance)) * 2);
    }

    static float labelScale(float distance) {
        // Perspective reduces the apparent size with distance. Scale up beyond the near range.
        return .023f * Math.max(1, distance / 8);
    }

    private static void nameplate(Object font, String name, Pose camera, float x, float y, float z, float scale) {
        int half = (Integer) Game.call(font, "m_09235706", name) / 2;
        // Anchor the prototype tag by the bottom of the glyphs as it scales up.
        int textY = BuildProfile.CURRENT.hasCreativePicker() ? -9 : 0;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(x, y, z);
            // The early camera sees the opposite side of the nameplate quad.
            GL11.glRotatef(-camera.yaw + BuildProfile.CURRENT.avatarYawOffset(), 0, 1, 0);
            GL11.glRotatef(camera.pitch, 1, 0, 0);
            GL11.glScalef(-scale, -scale, scale);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            // Keep the wall's depth so each glyph can cross the edge of a block.
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            Game.call(font, "m_27673420", name, -half, textY, 0x606060);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            Game.call(font, "m_27673420", name, -half, textY, 0xffffff);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
