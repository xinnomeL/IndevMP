package coop;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Transport framing and message IDs shared by the launcher-independent server and client. */
public final class Wire {
    static final int PORTABLE_CRAFTING = 1;
    static final int NO_MENU_SLOT = 255;
    static final int REVISION = BuildProfile.REWRITE
        ? (BuildProfile.REWRITE_FISHING ? 0x494d5014 : BuildProfile.REWRITE_BOATS ? 0x494d5013
            : BuildProfile.CURRENT.alphaNether() ? 0x494d5012 : 0x494d5011) : 0x494d5010;
    static final int MAX_CHAT_LENGTH = 100;
    static final long TICK_NANOS = 50_000_000L;
    static final String BUILD = BuildProfile.CURRENT.id;
    static final int TERRAIN_ENVIRONMENT_FIELDS = 13;
    static final int MAX_VOLUME = 32 * 1024 * 1024;
    static final int PATCH_SIZE = 8192;
    static final int SNAPSHOT = 1;
    static final int POSITION = 2;
    static final int EDIT = 3;
    static final int PATCH = 4;
    static final int PLAYER_LEFT = 5;
    static final int LOGIN = 6;
    static final int INVENTORY = 7;
    static final int ENTITIES = 8;
    static final int DROP = 9;
    static final int REJECT = 10;
    static final int SWAP = 11;
    static final int MENU_OPEN = 12;
    static final int MENU_STATE = 13;
    static final int MENU_CLICK = 14;
    static final int MENU_CLOSE = 15;
    static final int RESTORE_POSITION = 16;
    static final int ROSTER = 17;
    static final int CHAT = 18;
    static final int PLAYER_HEALTH = 19;
    static final int ARMOR = 20;
    static final int ATTACK = 21;
    static final int RESPAWN = 22;
    static final int PICKUP = 23;
    static final int SOUND = 24;
    static final int HURT = 25;
    static final int USE_ITEM = 26;
    static final int WORLD_TIME = 27;
    static final int REMOTE_DEATH = 28;
    static final int EXPLOSION_PARTICLE = 29;
    static final int USE_ITEM_ON_BLOCK = 30;
    static final int CREATE_LEVEL = 31;
    static final int PLAYER_POSES = 32;
    static final int PLAYER_EXPOSURE = 33;
    static final int SYSTEM_CHAT = 34;
    static final int JOIN_READY = 35;
    static final int JOIN_COMPLETE = 36;
    static final int WORLD_REQUEST = 37;
    static final int WORLD_SWITCH = 38;
    static final int CHUNK_WORLD = 39;
    static final int CHUNK = 40;
    static final int CHUNK_BLOCK = 41;
    static final int CHUNK_INVENTORY = 42;
    static final int CHUNK_HEALTH = 43;
    static final int AUTH_CHALLENGE = 44;
    static final int AUTH_READY = 45;
    static final int STEVE_MOBS = 46;
    static final int STEVE_SPAWN = 47;
    static final int BREAK_PROGRESS = 48;
    static final int CHUNK_APPLIED = 49;
    static final int INTERACT_MINECART = 50;
    static final int CART_MENU_Y = -1;
    static final int ENTITY_ROSTER = 51;
    static final int MAX_PLAYERS = 128;
    static final int ENTITY_CART_VARIANT_SHIFT = 16;
    static final int ENTITY_CART_RIDER_MASK = (1 << ENTITY_CART_VARIANT_SHIFT) - 1;
    static final int MAX_ENTITIES = 512;
    static final int ENTITY_AGE_MASK = 0x0fffffff;
    static final int ENTITY_BURNING = 1 << 28;
    static final int ENTITY_SHEARED = 1 << 29;
    static final int ENTITY_GHAST_CHARGE_SHIFT = 23;
    static final int ENTITY_GHAST_CHARGE_MASK = 31 << ENTITY_GHAST_CHARGE_SHIFT;
    static final int ENTITY_SLIME_SIZE_SHIFT = 29;
    static final int POSITION_SIZE = 33;
    static final int PLAYER_POSITION_SIZE = POSITION_SIZE + 9 * Float.BYTES;

    interface Encode {
        void write(DataOutputStream output) throws IOException;
    }

    static byte[] frame(int id, Encode payload) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(bytes);
        output.writeByte(id);
        payload.write(output);
        return bytes.toByteArray();
    }

    private static final String SESSION = "https://sessionserver.mojang.com/session/minecraft/";

    public static String sessionChallenge() {
        byte[] nonce = new byte[20];
        new java.security.SecureRandom().nextBytes(nonce);
        return new java.math.BigInteger(1, nonce).toString(16);
    }

    public static boolean validChallenge(String challenge) { return challenge.matches("[0-9a-f]{1,40}"); }

    static void proveSession(Peer peer, String nonce) throws IOException {
        if (!validChallenge(nonce)) throw new IOException("Invalid online-mode challenge");
        java.util.concurrent.CompletableFuture.runAsync(() ->
                peer.send(launcherProof(nonce)));
    }

    static byte[] launcherProof(String nonce) {
        return new byte[] {AUTH_READY, launcherProofResult(nonce)};
    }

    public static boolean authorizeLauncher(String nonce) {
        return launcherProofResult(nonce) == 1;
    }

    private static byte launcherProofResult(String nonce) {
        if (!validChallenge(nonce)) return 0;
        try {
            Class<?> fabric = Class.forName("net.fabricmc.loader.api.FabricLoader");
            Object loader = fabric.getMethod("getInstance").invoke(null);
            String[] args = (String[]) fabric.getMethod("getLaunchArguments", boolean.class).invoke(loader, false);
            String[] credentials = launcherCredentials(args);
            if (credentials == null) return 0;
            String token = credentials[0], uuid = credentials[1];
            java.net.HttpURLConnection connection = sessionConnection("join");
            try {
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                String data = String.format("{\"accessToken\":\"%s\",\"selectedProfile\":\"%s\",\"serverId\":\"%s\"}",
                        token, uuid, nonce);
                try (java.io.OutputStream output = connection.getOutputStream()) {
                    output.write(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                int result = connection.getResponseCode();
                if (result == 204) return 1;
                return result == 400 || result == 401 || result == 403 ? (byte) 2 : (byte) 3;
            } finally {
                connection.disconnect();
            }
        } catch (ReflectiveOperationException failure) {
            return 0;
        } catch (IOException failure) {
            return 3;
        }
    }

    static String[] launcherCredentials(String[] args) {
        String token = launchArgument(args, "--accessToken");
        String uuid = launchArgument(args, "--uuid").replace("-", "");
        if (validCredentials(token, uuid)) return new String[]{token, uuid};
        // Legacy launch profiles can pass the session as a named option or positional value.
        String session = launchArgument(args, "--session");
        if (!session.startsWith("token:")) {
            for (String argument : args) {
                if (argument.startsWith("token:")) {
                    session = argument;
                    break;
                }
            }
        }
        String[] parts = session.split(":", -1);
        if (parts.length != 3 || !parts[0].equals("token")) return null;
        uuid = parts[2].replace("-", "");
        return validCredentials(parts[1], uuid) ? new String[]{parts[1], uuid} : null;
    }

    private static boolean validCredentials(String token, String uuid) {
        return token.matches("[A-Za-z0-9._~+/=-]{16,8192}") && uuid.matches("[0-9a-fA-F]{32}")
            && !uuid.equals("00000000000000000000000000000000");
    }

    public static void addOnlineModeDefault(java.nio.file.Path file, java.util.Properties existing) throws IOException {
        if (existing.containsKey("online-mode")) return;
        String contents = new String(java.nio.file.Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8);
        String newline = contents.contains("\r\n") ? "\r\n" : "\n";
        String prefix = contents.isEmpty() ? "" : (contents.endsWith("\n") || contents.endsWith("\r") ? newline : newline + newline);
        java.nio.file.Files.write(file, (prefix + "online-mode=false" + newline).getBytes(java.nio.charset.StandardCharsets.UTF_8),
            java.nio.file.StandardOpenOption.APPEND);
    }

    public static String verifySession(String name, String nonce, String ip) {
        try {
            String query = "hasJoined?username=" + name + "&serverId=" + nonce;
            if (ip != null) query += "&ip=" + java.net.URLEncoder.encode(ip, "UTF-8");
            java.net.HttpURLConnection connection = sessionConnection(query);
            try {
                if (connection.getResponseCode() != 200) return null;
                byte[] response = new byte[16384];
                int length = 0;
                try (java.io.InputStream in = connection.getInputStream()) {
                    while (length < response.length) {
                        int read = in.read(response, length, response.length - length);
                        if (read < 0) break;
                        length += read;
                    }
                }
                String profile = new String(response, 0, length, java.nio.charset.StandardCharsets.UTF_8);
                java.util.regex.Matcher id = java.util.regex.Pattern.compile("\"id\"\\s*:\\s*\"[0-9a-fA-F]{32}\"").matcher(profile);
                java.util.regex.Matcher display = java.util.regex.Pattern.compile("\"name\"\\s*:\\s*\"([A-Za-z0-9_]{1,16})\"").matcher(profile);
                return id.find() && display.find() && name.equalsIgnoreCase(display.group(1)) ? display.group(1) : null;
            } finally {
                connection.disconnect();
            }
        } catch (IOException failure) {
            return null;
        }
    }

    private static java.net.HttpURLConnection sessionConnection(String path) throws IOException {
        java.net.HttpURLConnection connection = (java.net.HttpURLConnection) new java.net.URL(SESSION + path).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        return connection;
    }

    private static String launchArgument(String[] args, String name) {
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals(name) && i + 1 < args.length) return args[i + 1];
            if (args[i].startsWith(name + "=")) return args[i].substring(name.length() + 1);
        }
        return "";
    }

    private Wire() {}

    static String setting(String key, String fallback) {
        return System.getProperty("indevmp." + key, System.getProperty("indevcoop." + key, fallback));
    }
}

