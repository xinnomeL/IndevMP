# IndevMP 0.19.0


## Multiworld hosting in 0.31.0

Update the server JAR and client mods for your Indev build. Put additional compatible level files in the server's `worlds` folder. The default save is `worlds/world.mclevel` or `worlds/world.dat`, depending on the build. The server imports an existing root-level save when the destination is missing and keeps the original file. An explicit directory in `level-name` is honored.

- `/world` lists the available worlds.
- `/world world3` opens `worlds/world3.dat` or `worlds/world3.mclevel`. If both exist, the server opens the .mclevel file.
- `/world world` returns to the default world.
- Chat and console `/say` are global. Blocks, entities, and player positions belong to each world. Since 0.31.1, inventory, armor, and health follow the player.
- Secondary worlds load when first entered and pause their simulation when empty. The server warns when it finds more than four worlds, including the default.
- Newer Indev servers can import the four early IndevMP .dat formats on first entry. The converter carries terrain into a .mclevel and keeps the original .dat. Other formats, including pre-Classic, need a compatible importer.


## IndevMP 0.30.0

Install the client mod and server JAR for the same Indev build. Keep your original game JAR and LegacyFix setup. Existing server settings continue to select their current save.

- New servers use `world.mclevel`, or `world.dat` on the four earliest builds.
- To convert an early IndevMP `.dat`, place it in the working directory of a server newer than 20100110 with no active save. Start the server to write `world.mclevel`. The source file keeps its player records. For a folder with multiple candidates, set `level-import` to the file you want.
- Chat and Direct Connect accept Shift+Arrow selection and Ctrl or Command+A/C/X/V. Home and End move the caret.
- Live server output is recorded in `logs/latest.log`. Previous logs are kept on restart. Fatal exceptions write a stack trace to `crash-reports`.

## Install 20091223-1459

1. Import the matching Prism ZIP and add LegacyFix.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20091223-1459.jar) beside the server JAR. Run `java -jar indevmp-server-0.29.0-20091223-1459.jar` with Java 17 or newer.
3. Right-click the click-to-start screen to enter an IP and optional port. Use `127.0.0.1` for a local server. Left-click starts singleplayer.
4. The first player picks the world size in the original menu. The server saves to `indev-world-in-20091223-1459.dat`.

The native creative block picker keeps unlimited access to its original palette. The server uses the original terrain generator and synchronizes block edits. Remote entities use the native test MD3 model.

## Install 20091231-2255

1. Import the matching Prism ZIP and add LegacyFix.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20091231-2255.jar) beside the IndevMP server JAR. Run `java -jar indevmp-server-0.28.0-20091231-2255.jar` with Java 17 or newer.
3. Right-click the click-to-start screen to enter the server address. Left-click starts singleplayer. For a local server use `127.0.0.1`.
4. The first player chooses a world size in the original menu. The server saves to `indev-world-in-20091231-2255.dat`.

The server runs the original applet terrain generator. The port preserves the prototype items and select-and-swap inventory.

## Install 20100104-2258

1. Import the Prism ZIP and add LegacyFix. For a matching Ornithe Gen 2 instance, install the standalone client JAR in Mods.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100104-2258.jar) beside the server JAR. Run `java -jar indevmp-server-0.27.2-20100104-2258.jar` with Java 17 or newer.
3. Right-click the click-to-start screen to enter the server IP and optional port. Use `127.0.0.1` for a local server. Left-click starts singleplayer. The pause menu also offers **Multi player**.
4. The first player selects Small, Normal, or Huge in the original world menu. IndevMP saves terrain and player data in `indev-world-in-20100104-2258.dat`.

The port retains the original block stacks, prototype item icons, starting inventory, and test MD3 renderer. The Prism profile carries the Mac launch workaround.

## Install 20100110

1. Import the Prism ZIP and add LegacyFix. For a matching Ornithe Gen 2 instance, install the standalone client JAR in Mods.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100110.jar) beside the server JAR. Run `java -jar indevmp-server-0.26.2-20100110.jar` with Java 17 or newer.
3. Right-click the click-to-start screen to enter the server IP and optional port. Use `127.0.0.1` for a local server. Left-click starts singleplayer. The pause menu also offers **Multi player**.
4. The first player can create the world through the original menu. The server saves terrain and player data in its own `indev-world-in-20100110.dat` format because this build predates the later native .mclevel format.

The port retains the original starting items, select-and-swap inventory, hit damage, block drops, and test MD3 renderer. This build predates chests and crafting. The Prism profile carries the Mac launch workaround.

## Install 20100125

1. Import the matching Prism ZIP and add LegacyFix. In an existing matching Ornithe Gen 2 instance, add the standalone client JAR to Mods.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100125.jar) beside the server JAR. Run `java -jar indevmp-server-0.24.1-20100125.jar` with Java 17 or newer.
3. Right-click the click-to-start screen and enter an IP and optional port. Enter `127.0.0.1` for local testing. Left-click starts singleplayer, and the pause menu also offers **Multi player**.
4. The first player can create the world through Indev's original menu. The default save is `indev-world-in-20100125.mclevel`.

The inventory and chest screens retain their original select-and-swap controls. This build predates crafting and uses its original test MD3 model and textures. The Prism profile carries the Mac launch workaround.

## Install 20100124-2310

1. Import the matching Prism ZIP and add LegacyFix. In an existing matching Ornithe Gen 2 instance, add the standalone client JAR to Mods.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100124-2310.jar) beside the server JAR. Run `java -jar indevmp-server-0.25.1-20100124-2310.jar` with Java 17 or newer.
3. Right-click the click-to-start screen and enter an IP and optional port. Enter `127.0.0.1` for local testing. Left-click starts singleplayer, and the pause menu also offers **Multi player**.
4. The first player can create the world through Indev's original menu. The default save is `indev-world-in-20100124-2310.mclevel`.

The inventory and chest screens retain their original select-and-swap controls. This build predates crafting and uses its original test MD3 model and textures. The Prism profile carries the Mac launch workaround.

## Install 20100129-1452

1. Import the matching Prism ZIP and add LegacyFix. In an existing matching Ornithe Gen 2 instance, install the standalone client JAR in Mods.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100129-1452.jar) beside the server JAR. Run `java -jar indevmp-server-0.22.0-20100129-1452.jar` with Java 17 or newer.
3. Right-click the click-to-start screen and enter the server address. Enter `127.0.0.1` for local testing. A left-click starts singleplayer, and the pause menu also offers **Multi player**.
4. The first player can create the world through Indev's original menu. The default save is `indev-world-in-20100129-1452.mclevel`.

Press B to open the original 3Ã—3 crafting screen. This build has its native recipe list, and remote players use its original MD3 humanoid model and textures. The Prism profile carries the Mac launch workaround.

## Install 20100128-2304

1. Import the matching Prism ZIP and add LegacyFix. In an existing matching Ornithe Gen 2 instance, install the standalone client JAR in Mods.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100128-2304.jar) beside the server JAR. Run `java -jar indevmp-server-0.23.0-20100128-2304.jar` with Java 17 or newer.
3. Right-click the click-to-start screen and enter the server address. Enter `127.0.0.1` for local testing. A left-click starts singleplayer, and the pause menu also offers **Multi player**.
4. The first player can create the world through Indev's original menu. The default save is `indev-world-in-20100128-2304.mclevel`.

Press B to open the original 3Ã—3 crafting screen. This build has its single prototype recipe, which clears the grid when the result is taken. Remote players use the original test MD3 model and texture. The Prism profile carries the Mac launch workaround.

## Install 20100130

1. Import the matching Prism ZIP and add LegacyFix. For an existing Ornithe Gen 2 instance for 20100130, add the standalone client JAR in Mods.
2. Put the [original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100130.jar) beside the server JAR and run `java -jar indevmp-server-0.21.0-20100130.jar` with Java 17 or newer.
3. On the click-to-start screen, right-click to enter the server address. Use `127.0.0.1` for local testing or enter the host's IP and port. Left-click starts the original singleplayer game. **Multi player** is also available in the pause menu.
4. The first player can create the world using the original Indev menu. The server stores it in `indev-world-in-20100130.mclevel` by default.

This snapshot uses animated MD3 humanoids with their original textures and item stacks without durability. The Prism profile includes the same Mac launch settings as the other IndevMP ports.

## Install 20100201-0025

1. Import the Prism ZIP and add LegacyFix. For a matching Ornithe Gen 2 installation, put the standalone client JAR in Mods.
2. Put the original game JAR beside the server JAR. Run `java -jar indevmp-server-0.19.0-20100201-0025.jar` with Java 17 or newer. [Original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100201-0025.jar)
3. Open **Multi player**. Connect to `127.0.0.1` for local testing. The first player can create the world using the original menu. The server saves to `indev-world-in-20100201-0025.mclevel`.

The server runs this snapshot's native terrain generation, 38 recipes, block hardness, and wandering humanoids. Stone and cobblestone are softer than in the later February 1 build. The port includes the original humanoid renderer, LegacyFix skins, the join and respawn fixes, and the Mac launch change.

## Install 20100201-2227

1. Import the matching Prism ZIP and add LegacyFix. With an existing Ornithe Gen 2 instance for this exact snapshot, place the standalone client mod in Mods.
2. Place the original game JAR beside the server JAR. From that folder run `java -jar indevmp-server-0.18.0-20100201-2227.jar` with Java 17 or newer. [Original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100201-2227.jar)
3. Open **Multi player** and use `127.0.0.1` from the host PC. In a fresh server folder, the first player gets the original world creation menu. Worlds save to `indev-world-in-20100201-2227.mclevel`.

The port uses the original generator, 38 recipes, fixed sky lighting, wandering humanoid mobs, and terrain-only arrow collision. Item collection still uses the native rules. This snapshot predates the later pickup animation.

Remote players use the snapshot's original humanoid renderer with corrected facing, height, and name tags. LegacyFix supplies remote skins. The respawn fixes cover stale position packets and safely unloading the world from the death screen. The Prism profile omits the macOS first-thread flag.

## Install 20100202-2330

1. Import the matching Prism ZIP and add LegacyFix. An existing Ornithe Gen 2 instance for this exact snapshot can use the standalone client mod in its mods folder.
2. Put the server JAR and the original `in-20100202-2330.jar` in a fresh server folder. Run `java -jar indevmp-server-0.17.0-20100202-2330.jar` with Java 17 or newer. [Original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100202-2330.jar)
3. Open **Multi player** and use `127.0.0.1` from the host PC. The first player gets the native world creation menu when there is no existing save or import. The server saves to `indev-world-in-20100202-2330.mclevel`.

The port preserves the 38 native recipes, fixed daylight, darker Hell lighting, wandering mob AI, and arrows that collide with terrain only. This snapshot predates farming and furnaces.

It carries forward corrected avatar facing and height, distance-scaled name tags with grey occlusion, and LegacyFix skin downloads. The respawn fixes handle stale invalid poses and safely unload the world when Disconnect is confirmed. The Prism profile omits the macOS first-thread flag.

## Install 20100206-2103

1. Import `IndevMP-Prism-0.16.0-20100206-2103.zip` in Prism and add LegacyFix. For an existing matching Ornithe Gen 2 instance, install `indevmp-client-0.16.0-20100206-2103.jar` in Mods.
2. Put `indevmp-server-0.16.0-20100206-2103.jar` and the original `in-20100206-2103.jar` in a fresh server folder. Run `java -jar indevmp-server-0.16.0-20100206-2103.jar` there with Java 17 or newer. [Original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100206-2103.jar)
3. Select **Multi player** and connect to `127.0.0.1` for local testing. The first player gets the native world creation screen when the server has no saved world or import. The server saves to `indev-world-in-20100206-2103.mclevel`.

The port uses the February 6 engine for liquid flow, lighting, fire, farmland, crop growth, and its 44 recipes. It retains fixed daylight and the native Normal and Hell themes.

The client uses the corrected avatar facing and height, distance-scaled name tags with grey occlusion, and LegacyFix skin retrieval. The respawn-screen fixes guard against invalid positions and allow a safe world unload from the Disconnect confirmation. The Prism ZIP omits the macOS first-thread flag.

## Install 20100207-1101

1. Import `IndevMP-Prism-0.15.1-20100207-1101.zip` in Prism and add LegacyFix. For an existing instance with matching Ornithe Gen 2 components, install `indevmp-client-0.15.1-20100207-1101.jar` in Mods.
2. Put `indevmp-server-0.15.1-20100207-1101.jar` and the original `in-20100207-1101.jar` in a fresh server folder. In that folder, run `java -jar indevmp-server-0.15.1-20100207-1101.jar` with Java 17 or newer. [Original 1101 game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100207-1101.jar)
3. In the client choose **Multi player**. Use `127.0.0.1` on the server PC. The first player sees the original world menu if the server has no save or import. The server saves to `indev-world-in-20100207-1101.mclevel`.

The build keeps its own liquid and fire simulation, fixed daylight, Normal and Hell themes, 44 recipes, farming, and fire smelting. It carries over the avatar facing and height fixes, grey name-tag occlusion, and LegacyFix skins. Both Prism packages omit the macOS first-thread flag.

## Upgrade 20100207-1703

Replace the client mod and server JAR with the matching 0.15.1 files. Launch the new server JAR from the existing server folder so it uses your world and settings.

Both snapshots guard against non-finite knockback during overlapping hits and ignore invalid stale poses during the respawn transition. Confirming Disconnect from the death screen skips the native liquid texture lookup when the world is being unloaded.

## Indev 20100207-1703

1. Import `IndevMP-Prism-0.15.1-20100207-1703.zip` and add LegacyFix. With an existing matching Ornithe Gen 2 profile, put `indevmp-client-0.15.1-20100207-1703.jar` in the mods folder.
2. Put `indevmp-server-0.15.1-20100207-1703.jar` and the original `in-20100207-1703.jar` in a fresh server folder. Run `java -jar indevmp-server-0.15.1-20100207-1703.jar` there with Java 17 or newer. [Original game JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100207-1703.jar)
3. Open **Multi player** and connect to `127.0.0.1` for a local test. With no existing save or import, the first player gets the native world creation screen. The server saves to `indev-world-in-20100207-1703.mclevel`.

This build uses its original fixed sky brightness, Normal and Hell themes, 44 recipes, crop growth, plank drops from logs, and fire smelting. Sheep use the original unsheared model, and passive mobs retain this build's native sound behavior. The native humanoid renderer uses the corrected avatar facing and feet position, with the same distance-scaled name tags and grey occlusion pass as the February 12 port. LegacyFix handles skin retrieval for the client-side texture adapter. The Prism ZIP omits the macOS first-thread flag.

Headless checks covered avatar orientation, name tags and LegacyFix skin download. Server tests covered two-player edits, a shared chest, the original Hell generator and brightness, farming, bows, mob damage, respawn and .mclevel restart. A graphical Apple Silicon session remains unverified.

## Indev 20100212 setup

A dedicated server and Ornithe Gen 2 client mod for Minecraft Indev `20100212-1622` and `20100212-1210`. It uses the original Indev generator and world simulation from the checksum-verified game JAR.

The 0.14.2 client fixes remote player facing, model height, and mirrored name tags in both 20100212 snapshots, 20100213, and 20100214. Replace the client mod JAR in your existing instance. The matching server you already use accepts the updated client.

## Start the server

Match the client, server, and original game JAR to the same snapshot. Keep each server in its own folder with its own `server.properties` and world save. The examples below use `20100212-1622`. Substitute `20100212-1210` in the filenames for the earlier snapshot.

With Java 17, run this in the folder where you want the world saved. Include the JAR filename when launching from a terminal.

```powershell
java -jar indevmp-server-0.14.0-20100212-1622.jar
```

Put the matching original game JAR beside the server. The server also checks the working folder and the standard Windows Prism cache. To use another location, set `game-jar=F:/path/to/in-20100212-1622.jar` in `server.properties`. The server checks the game's checksum. [Original 16:22 JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100212-1622.jar) Â· [Original 12:10 JAR](https://vault.omniarchive.uk/archive/java/client-indev/in-20100212-1210.jar)

On first start the server writes `server.properties` in the working folder. Edit it and restart to apply changes.

| Setting | Default | Effect |
| --- | --- | --- |
| `server-ip` | blank | Listens on all interfaces. Set a specific address to limit the bind. |
| `server-port` | `25565` | Listening TCP port, 1 to 65535. |
| `max-players` | `16` | Connection cap, 1 to 128. |
| `pvp` | `true` | Set to `false` to block melee and arrow damage between players. Environmental damage and explosions still apply. |
| `spawn-monsters` | `true` | Set to `false` to remove hostile mobs when the world opens and prevent new hostile spawns. Passive mobs remain. |
| `difficulty` | `2` | `0` Peaceful, `1` Easy, `2` Normal, `3` Hard. |
| `game-jar` | blank | Optional path to the original game JAR. Use forward slashes on Windows. |
| `level-name` | `indev-world-in-20100212-1622.mclevel` | Server save path relative to the working folder. |
| `level-import` | blank | Optional path to an Indev `.mclevel` for the first import. Use forward slashes on Windows. |

The server still accepts earlier positional arguments and JVM overrides when supplied. For regular use, launch the JAR without arguments and keep your settings in the file.

## Join from outside your network

1. Allow inbound TCP on the server's chosen port in the host firewall.
2. For typical home IPv4, forward that TCP port on your router to the server PC's LAN IPv4 and listening port. Give friends your **public** IPv4 or hostname and the external port, for example `play.example.net:25570`. Use the PC's LAN address for people already on your network.
3. With publicly routed IPv6, allow the TCP port in the router and host firewall and share a global address in bracket notation, for example `[2001:db8::1234]:25570` with your actual address. An unbracketed IPv6 literal uses the default port.
4. Try the public address from a separate network. If your ISP uses carrier-grade NAT and you lack inbound access, use a private VPN, a TCP relay, or a publicly reachable server.

The protocol has no account authentication or encryption. For invited players, a private VPN keeps the listener off the public internet.

## World saves

The default server save is `indev-world-in-20100212-1622.mclevel`. The matching vanilla Indev build can open the world directly. IndevMP stores multiplayer inventories, positions, health, and other player state in an extra tag. Vanilla and editors may discard that tag when they re-save the world, so use a copy for singleplayer or editing and keep the server original.

For the existing 20100214, 20100218-0016, 20100219, and 20100223 servers, replace the server JAR with the matching 0.13.0 JAR. Keep the same folder and properties. On startup the server writes a sibling `.mclevel` if it finds the old `.dat` and no new save. It leaves the old file in place and uses the `.mclevel` on future starts.

With no existing server save, put a single matching Indev `.mclevel` in the server's working folder to import its world. If the folder has several levels, set `level-import=C:/path/to/world.mclevel` in `server.properties`. The server saves separately and leaves the source file untouched. Players join with their own server inventories.

With no save or import, the first player to log in gets Indev's original **Generate new level** menu. Type, shape, size and theme all use the original choices. Other players wait until creation finishes and then joins the same world. To start over, launch with a different server save filename. The optional legacy `-Dindevmp.terrain=island` or `inland` setting still starts generation immediately if neither save nor import exists.

## Console commands

Enter commands in the terminal running the server.

| Command | Action |
| --- | --- |
| `/give <player> <item-id> [count] [damage]` | Gives the online player an item using its numeric Indev ID. Defaults to one item with zero damage. Reports how many fit. |
| `/list` | Lists players in the world. |
| `/say <message>` | Sends a message from the server. |
| `/save-all` | Saves the world and player state immediately. |
| `/stop` | Closes the server and saves. |
| `/help` | Lists console commands. |

For item testing, useful IDs are apple `260`, bowl of stew `282`, wooden hoe `290`, seeds `295`, flint and steel `259`, and bow `261`. For example, `/give Tester2 262 16` gives sixteen arrows.

## Join and test

1. Replace the client JAR for each player with `indevmp-client-0.14.2-20100212-1622.jar` in the matching Ornithe Gen 2 setup, or import the Prism ZIP for the snapshot you chose. Add LegacyFix to the imported instance or keep it in your existing profile. Remote skins use the connected username and Indev's native skin downloader, which LegacyFix can redirect. Use Java 17 or a compatible newer Java. The bundled Prism profiles omit the macOS first-thread flag that stalled the 20100219 instance.
2. Open **Multi player**, enter the host's address, and click **Connect**. For a same-PC test, use `127.0.0.1`. Each client needs a distinct username. If both Prism instances use the same account, add `-Dindevmp.player=Tester2` to the second instance's Java arguments.
3. Have one player mine dirt while standing far enough away to leave the drop on the ground. Both should see it. Have the second player walk over it, select it in the hotbar, and place it. The drop should disappear for both and appear in only the collector's inventory.
4. Use the inventory key for your 2Ãƒâ€”2 grid or right-click a crafting table or chest. Left-click to move a whole stack, right-click to split a stack or place one item. Collect crafted output from its result slot. Closing a crafting screen returns ingredients and the cursor stack to your inventory. Overflow is dropped into the shared world.

Crafting uses the original Indev recipes. Chests use native block entities and are shared live with anyone viewing the same chest. The world file keeps chest contents. Temporary crafting ingredients and the cursor stack are recorded for recovery if the server restarts with a menu open.

## Multiplayer controls

- Press **T** for chat, **Enter** to send, and **Esc** to cancel. Other players have plain white, shadowed nameplates above their heads. The text scales with distance and shows through terrain until your current render distance. The parts of each letter behind a wall appear grey. Chat uses `<Name> message` formatting. Join and leave announcements appear in yellow.
- **Esc** opens the multiplayer menu while physics and networking continue. Items use original Indev collision queries, inventory handling, and drop-specific cooldowns. The server tells each client who picked up an item, and each client plays Indev's pickup particle and pop.
- Use left-click for melee. The server checks reach and block occlusion, applies native damage and knockback, and owns death drops. Hurt events also drive IndevÃ¢â‚¬â„¢s original camera tilt and remote hit flash. The four side slots in the personal inventory are ordinary storage in this build. Armor items exist, but the player has no armor protection or armor rendering. Use **Respawn** on the game-over screen. **Disconnect** asks for confirmation, and **Cancel** or Esc returns to the respawn options.
- Food uses the original instant healing and item replacement. Hoes, seeds, flint and steel use Indev's native context and durability rules. 
- Right-click with a bow selected and arrows in your inventory. The server runs Indev's instant shot and native projectile physics. Shooters can recover their own embedded arrows using the original pickup rules.
- After a lost connection, the client returns to the title screen. Rejoining restores the last position the server recorded.

The server runs the original recurring mob spawner and shares its day/night clock and sunlight levels. It applies the original 32-block spawn exclusion to every living player. Mobs use the nearest living player when acquiring a target and retain the original pursuit behavior. Set the difficulty in `server.properties`.

Indev supplies the sound names. Pigs and sheep have ambient and hit calls, with a separate pig death sound. This build uses the shared hurt sound for hostile mobs and gives creepers their own fuse hiss. Each client applies the original sound range at its own position. Mob death timers and creeper swelling use the native renderers, and the observing player sees the remote player's death animation until respawn.

Sand uses its original gravel break sound. Breaking it now works with the game's package-private sound class.

## Environmental damage

The server uses Indev's native damage, immunity, breath and fire routines. Lava applies its original ten-point hit and sets the burn timer. Peaceful heals one health point per 20 player ticks. Fall distance comes from player movement samples and the server resolves landing against native collision boxes. Suffocation is an IndevMP addition using solid collision at head height and the same damage cooldown. Air, fire, and pending fall distance are saved with the player profile.

## Build and porting

On Windows run `powershell -ExecutionPolicy Bypass -File .\build.ps1` with a JDK 17 or newer on PATH. It produces the client and server JARs. The original game JAR is a runtime input for the server and is not bundled.

`NativeIndev` and `IndevWorld` adapt the original engine, generator, and save codec. The Ornithe Mixins, renderer mappings, and client inventory UI are also build-specific. The transport, player poses, entity kinds, and item-stack encoding are shared. The build script accepts `-GameVersion 20100201-2227`, `-GameVersion 20100202-2330`, `-GameVersion 20100206-2103`, `-GameVersion 20100207-1101`, `-GameVersion 20100207-1703`, `-GameVersion 20100212-1622`, `-GameVersion 20100212-1210`, `-GameVersion 20100213`, `-GameVersion 20100214`, `-GameVersion 20100218-0016`, `-GameVersion 20100219`, or `-GameVersion 20100223`. The files produced are bound to that exact build.

### Porting another build

`BuildProfile` identifies the original JAR by checksum, selects the feature flags, and isolates each build's co-op save. `NativeProjection` uses a compact table generated by `tools/project-mappings.py` from matching Calamus Gen 2 IDs. It translates class and member names at server load time, so the reflection adapter can still call that build's own methods. It skips Calamus matches with different descriptors and handles occupied member names and shadowed fields. Older builds can use their own inventory layout and world initializer without changing the wire format. Original JARs remain external inputs. `tools/pack-prism.py` retargets an Ornithe template using the game's published metadata.

For the next build, generate the mapping table and check the tick hooks, client Mixin signatures, world format, and available features. Keep differences such as recipes and block drops in the native game. Add build-specific adapters where the corresponding engine behavior has changed. [Calamus mappings](https://github.com/OrnitheMC/calamus)

### 20100212 survival differences

Indev uses one 40-slot player inventory. The four side slots accept ordinary stacks. IndevMP synchronizes them alongside the main 36 and saves their contents with the player profile.

Logs drop three to five planks. Iron ore drops when broken by hand and smelts when dropped into fire. The native crafting tables and recipes are used. Furnaces and paintings came later. Zombies and skeletons use the February 12 native AI, before their later sunlight ignition behavior. The two snapshots keep their own original default player textures and world rendering. [Ornithe metadata for 16:22](https://github.com/OrnitheMC/mc-versions/blob/gen2/data/version/in-20100212-1622.json) Â· [Ornithe metadata for 12:10](https://github.com/OrnitheMC/mc-versions/blob/gen2/data/version/in-20100212-1210.json)

## Porting menus

The packets carry a menu kind, a per-open token, logical slot indices, cursor state, and progress. `MenuTransfer` handles stack moves without Minecraft classes. `IndevMenu` adapts the original recipe lookup, chest inventory, and furnace block entity. `ContainerUi` adapts the original client screens. An Infdev or Alpha port can reuse the protocol and transfer rules while replacing the native menu adapter and slot layout.

Block placement and hurt sounds come from the original simulation. Breaking uses the original interaction managerÃ¢â‚¬â„¢s sound, volume, and pitch. Remote player movement uses elapsed-time interpolation that continues between uneven packet arrivals.

## Verification

Two local clients exercised fresh world creation, block edits, chests, chat, and the extra storage slots. Native tests covered the old drops, fire smelting, crafting, bows, mobs, and environmental damage. Two clients also verified death, disconnect, reconnect, and respawn with an old death-sized pose still queued. The LegacyFix check verified native texture registration, cleanup, and skin URL routing under Ornithe. Both original game versions opened the server saves with their unmodified readers, and the server restored inventory and position on restart. Live skin rendering and graphical multiplayer on macOS still need a play-through.

## More than two players

The protocol now uses a separate identity per player for poses, names, armor, damage, death, pickup, and disconnects. The client keeps a separate avatar and interpolation state for each identity. The server coalesces poses together each tick so a slow connection can skip old movement without losing an entire player's updates. This build was tested with two clients. Larger groups still need load testing.

Four test clients received distinct poses over IPv4 and IPv6 on a custom port. Tests also exercised the configured cap, armor, damage, death, respawn, pickups, disconnect and reconnect, and an explicit IPv6 bind. Public access requires verifying the host router and firewall from a separate network.

Version 0.9.2 native tests covered landing, suffocation, drowning, fire and lava, extinguishing, and Peaceful healing. Disconnect prompt layout still needs an in-game visual check.

## Slow connections

The server waits for the client to load the world before sending its live player state and announcing its arrival. It batches changes made during the download and sends their current block state before the join completes. Established connections also receive queued terrain changes in batches. The server skips transient sound and explosion particle effects for clients with backed-up queues.

A loopback receiver with a small TCP buffer stayed connected through 320 concurrent chat broadcasts and received a block changed during its download. Four clients also verified the normal join, leave, reconnect, combat, and pickup flows.

The 0.9.4 client fixes Indev's chunk comparators when two chunks are the same distance away. It preserves their draw and rebuild priorities. Both transformed comparators passed a headless test sorting 4096 entries with ties.

Chat messages can contain up to 100 characters. The input field sits above the hotbar and scrolls horizontally as needed. Chat history wraps to the available width. The death-screen Disconnect button opens a separate confirmation screen. A connection ending between complete packets is logged as a normal departure.
