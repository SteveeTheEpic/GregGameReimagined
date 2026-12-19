# Play GregGame on Android

## Install the native app

Copy `build/android/GregGame.apk` to your phone and open it from the file manager. If prompted, allow that file manager to install apps. Open **GregGame Reimagined** from the home screen. The APK requires Android 14 or newer and stores saves in the app's private storage.

Swipe the bottom tab bar to find more screens. The app remembers the bar position and selected tab. Tap resources in **Farming** to gather them. The resource count updates after a successful tap, and farming errors show a message. Tap a recipe to inspect its inputs and craft a batch, or select an owned machine to run a recipe on it. **Process** shows progress and lets you cancel work.

Scroll **Quests** to browse objectives by category, or use **Story Archive** beside the page title to read unlocked records. Tap a quest to see its progress, prerequisites, and rewards. Objective buttons open the relevant recipe or screen when available. Every finished quest offers **Claim chapter**. In multiplayer, chapters are added to the shared world's archive.

Installed machines appear directly under their group headings. Tap **New group** or an editable group heading to name the group and assign machines in one place. Tap a machine to open its details, active jobs, and controls. Swipe down on the handle to close the panel.

For a player-built item line, set a repeat recipe on each production machine, open its details, and turn **Item logistics** on at both ends of a machine-to-machine link. Configure recipe inputs from **Shared inventory** or a producing machine, then route outputs to another machine or back to inventory. Each link moves 1, 4, 16, or 64 items per game tick. Separate input and output buffers are finite; line status and repeat-recipe status identify missing supplies and full buffers. Buffers and links are saved with the world.

The **Steam Age** quests take you from bronze to your first electrical grid. In a Bronze Steam Workshop or ULV Steam Turbine, open **Fluids → Steam pipe** and choose a Boiler. The pipe moves stored steam from that Boiler into the machine's tank. The connection reports when the Boiler is dry or the receiving tank is full. For a steady supply, set the Boiler to repeat **Boiler Steam Generation** and enable its automatic water supply.

Enter a batch amount in any recipe to preview its total inputs and outputs, then tap **Craft amount**. Ingredient cards show the stock on hand and open an available source recipe when tapped. Close that recipe to return to the original batch. **Craft max** starts the largest batch available when you tap it. In multiplayer, the host calculates that amount from the shared inventory and machine state. When **Auto Crafting** is available, use the button beside **Craft** to browse patterns and queue them directly.

Open **Settings** at the end of the tab bar to follow your grid voltage or keep an unlocked theme. Use **Voltage artwork** to preview the illustrations and choose one independently of the theme. Reaching a voltage unlocks its theme and artwork. **Developer Sandbox** offers all artwork and keeps its selection separate.

In **Saves**, tap a world to open it. The app saves your current world before switching. Open **Developer Sandbox** to test the MAX grid, all quests, installed machines, and a stocked inventory.

In single-player, configured automation catches up when you reopen a save or return to the Android app after at least five seconds away. Catch-up covers up to 30 minutes and may cover less in busy worlds so the app opens promptly. The return summary shows how much time was simulated and the largest net gains. Machines still need power, fuel, inputs, and room for their outputs.

## Play multiplayer

On the same Wi-Fi network, open **Multiplayer → Host a game** on Android or start a host on desktop. On the other device, choose **Join a game** and enter the host device's local IP address and port (default **47653**). Use builds from the same project revision. If Android is hosting, keep the app in the foreground so it can process commands and advance the game.

### Build the APK with Gradle

Use JDK 21 or newer and Android SDK Platform 36 with Build Tools 36.0.0. Set `ANDROID_HOME` or pass `-PandroidSdkDir=<path>`. Gradle also detects an SDK installed in `.gradle/android-sdk`. Gradle signs the APK with a local development key stored in `.gradle`. Preserve that key if you want later builds to install as updates.

- `.\gradlew.bat assemble` packages the desktop JAR and also builds the APK when the SDK is available.
- `.\gradlew.bat assembleApk` builds just the APK and requires the SDK.
- `.\gradlew.bat test` verifies the shared game code.

Use `./gradlew` on macOS or Linux. Packaging tasks skip tests. Recipes, materials, progression, machines, and save handling live in `src/main/java`. The Android touch interface lives in `android/src/main/java` and uses the same compiled game code as the desktop JAR.
