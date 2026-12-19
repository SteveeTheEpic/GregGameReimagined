# GregGameReimagined – UI / Process / Debug Overhaul

## Recipe-chain fidelity
- Added a powered Steel EBF Batch that consumes coke and turns two Steel Dust into two ingots; the primitive furnace recipe remains available for the LV bootstrap. The EBF itself can be assembled from ULV casings and primitive parts.
- Cable insulation now consumes Rubber Sheets, connecting rubber finishing to copper and higher-tier cable production.
- Kept the aluminium Bayer digestion → alumina precipitation → Hall-Heroult reduction chain as an alternate chemical route alongside basic ore processing.
- The MV component quest now requires gathering Aluminium Ore, crushing and smelting it, and forming plates before casing/circuit assembly. It also checks the actual Macerator → EBF dust transfer and EBF → Bender ingot transfer, making a formed, LV-powered aluminium production line the first required automation milestone.

## Crafting and autosave overhaul
- Production machines now have separate finite input and output buffers. Repeat recipes consume and produce locally; players configure item links between machine buffers and shared inventory or other machines, set each link to 1, 4, 16, or 64 items/t, and inspect missing-source, disabled-line, and full-buffer diagnostics. Buffers, links, and machine logistics settings persist in saves and synchronize in multiplayer.
- Recipe costs now use duration and tier-based EU/t: ULV recipes are free, LV starts at 32 EU/t (2^5), and each higher tier is 4x (2^(3 + 2 × zero-based tier ordinal)).
- Recipe rows now show only their existing bracketed availability label and recipe name; green indicates that the shared recipe plan is currently craftable, while unavailable recipes remain uncolored. The selected recipe panel shows the current plan, inputs, outputs, tool requirements, tier, energy, and duration.
- Craft information wraps to terminal width and pages through every detail line. Page Up/Down scrolls the information panel while Craft is active and retains action-log scrolling in other sections.
- Tool tiers now use `ProgressionTier` as structured state, with a separate Omnitool inventory stack for each tier. Upgrade recipes consume the previous-tier tool and produce the next-tier tool; independent lower-tier crafting cannot downgrade a higher-tier tool. Downgrade attempts fail before reserving resources.
- The Wooden OmniTool now produces a tiered LV tool, which unlocks the tier-1 harvesting capability needed to obtain early stone resources. The former ULV Steel recipe now outputs the LV stack, and higher tool upgrades advance through distinct tier stacks. Failed or invalid tool crafts stop before reserving inputs; version 5 and older saves migrate extra legacy ULV tool quantity into the wooden/LV tier.
- Save format version 3 persists tier-specific tool stacks. Version 1 saves load with the legacy ULV tool, and version 2 saves migrate their singleton Omnitool quantity to its saved tier. State snapshots are guarded by a shared game-state lock; autosaves defer while processes are active, and manual/shutdown saves refuse active work without canceling or advancing gameplay.
- Startup loads the newest valid committed save generation and recovers from earlier valid generations. If existing saves are all invalid, they remain untouched and the game does not initialize an automatic autosave; a new slot must be explicitly created.
- Autosaving defaults to a configurable 30 seconds (`-Dgreggame.autosaveIntervalSeconds=...`), runs once after startup restoration, reports failures without success-message spam, and is awaited during shutdown. The Save Slots header shows the active autosave slot and last successful save time.

## Latest fixes
- Completed processes now remove themselves from both the scheduler/update list and the visible process list.
- Process completion is authoritative: the completion callback marks the process complete and cancels its updater, including when the craft callback throws.
- Added `de.stevee.greggame.application.DebugKeybinds` as one central place for temporary test controls.
- Debug bindings are configurable by changing constants in `DebugKeybinds.java`.
- Added debug controls for energy and machine modifiers.
- Increased the test machine to 4 module slots so the modifier debug controls can actually be tested together.
- Machine details now have a bordered box, colored sections, individual modifier lines, and effective modifier statistics.
- Craft information now lists every installed machine modifier on its own line instead of hiding them inside one aggregate line.
- Added colored headers/values throughout the machine and craft information panels while retaining the black background.
- Removed a duplicate `DefaultPanel#getList()` declaration.

## Debug keys
- Disabled by default; start with `-Dgreggame.debug=true` to enable development-only bindings.
- `1` — add 1,000 EU
- `2` — fill energy buffer
- `3` — clear energy buffer
- `4` — add Speed modifier to Test machine
- `5` — add Energy modifier to Test machine
- `6` — add Input modifier to Test machine
- `7` — refresh UI
- `8` — clear Test machine modifiers

Debug-only controls can inject or clear energy and should remain disabled for normal gameplay.

## Gameplay and progression systems
- Added an extensible logical multiblock assembly model with part-count, ability, tier, and diagnostic validation.
- Added an Industrial Assembler example with UI controls to build, inspect, validate, and invalidate its assembly.
- Added a centralized ULV-to-MAX voltage ladder using long-valued EU packet sizes; each tier exposes a four-amp network limit. Machines and recipes declare compatible tiers, and processes enforce packet voltage separately from total recipe EU.
- The ordinary crafting list is limited to the available network tier plus the immediate next tier for progression discovery. `A` toggles the full registered recipe view; both modes keep craftability separate from execution validation and use the selected machine's capability when one is assigned.
- Added fuel-burning generators and tiered energy buffers. Generator fuel is consumed on burn start; output is deposited into a finite shared EU buffer, whose capacity and supported tier derive from owned storage units. No spatial cables are simulated; the common bus enforces voltage and transfer limits without pretending to model wiring.
- Recipe total EU is distributed over process duration in 50 ms updates. Parallel operations share both the recipe packet limit and the network's per-tick transfer budget.
- Craft starts reserve all inputs and output capacity; total recipe EU is drawn proportionally as processing advances. Processes stall without consuming EU or advancing when voltage, transfer capacity, stored energy, or machine structure is unavailable, then resume when conditions recover. Cancellation releases reservations and refunds only EU already drawn.
- Replaced timer-only process rows with a central lifecycle model for running, stalled, completed, failed, and cancelled processes, including diagnostics and process history.
- The process panel shows selected-process details and supports cancellation; completed history is bounded to the latest 100 processes.
- The action log remains visible on every section, the search field correctly receives text and Backspace, and the information panel is clamped to small terminals.

## Content, saves, tutorial, and packaging
- Added 459 registered recipes across basic processing, machine construction, chemical processing, electronics, components, tools, alloys, ore processing, material forming, tier casing/circuit progression, and Auto Crafting. The sets are grouped into focused registrars and checked at startup for unresolved items, empty recipes, duplicate IDs, missing tool-result tiers, and insufficient machine voltage.
- Centralized ULV-to-MAX casing, circuit-family, voltage, and parallel definitions. The casing chain begins Steel → Aluminium → Stainless Steel → Titanium and continues through Tungstensteel, HSS-G, Osmiridium, Naquadah Alloy, Neutronium, Cosmic Neutronium, Infinity, Hypogen, SpaceTime, Transcendent Metal, Eternity Alloy, and Maximum Alloy. Early voltage values follow the familiar 4x EU ladder; UXV/OpV/MAX extend the project progression with long values and are deliberate standalone-game extensions rather than exact upstream recipes.
- Added constructible material, alloy, electronics, chemical, assembly, and late-game machines; late tiers include the Shielded Lagrangian Annihilation Matrix (SLAM). The Industrial Assembler requires four Stainless Steel Casings and its declared abilities.
- Added named save slots under `%APPDATA%\GregGameReimagined\saves` (or `-Dgreggame.saveDir=...`), UTF-8 XML snapshots with versioned formats, stable item/machine identifiers, EU state, active generator burn ticks, inventory quantities and pins, tier-specific tool stacks, assemblies, modules/modifiers, crafting patterns, production requests, and modal tutorial progress. Save format v6 adds safe defaults for newly introduced chromium ore intermediates and migrates legacy OmniTool quantities; pins and generator burn state remain persisted from v5. Version 9 adds a snapshot sequence. Immutable, checksummed generation files are forced and independently decoded before immutable commit records are created; the newest three valid generations are retained, while legacy `.sav`/`.bak` files are never rewritten during recovery. Older formats and legacy files are migrated into new generations without modifying their source.
- Processes and callback closures are not restored. Manual saves, autosaves, and shutdown saves do not mutate active processes: manual/shutdown save attempts fail safely and autosaves defer until processes finish. The 30-second autosave uses the same generation pipeline; loading a slot and deleting it both require confirmation.
- Added pattern-based Auto Crafting with individually identified, named pattern items, validated dependency-chain planning, and production requests using registered recipes and real machine processes. The interface is available at every tier; pattern configuration and use require possessing the reusable Titanium Pattern Matrix, crafted from Titanium Plates and an Advanced Electronic Component in the MV Circuit Assembler. The matrix is persisted as inventory, so it must remain in the inventory after loading. This is a physical, reusable item requirement, not a permanent unlock or an EV gate.
- Inventory now has normal and pinned-item panels, side-by-side on wide terminals and stacked on narrow terminals. `Tab` cycles search, inventory, and pins; `P` toggles a pin; Enter on a pinned row jumps to its matching inventory entry. Pins preserve stable item IDs and ordering, display live quantities (including zero), and never hold duplicate stacks.
- Material metadata now distinguishes chemical elements, alloys, speculative materials, and manufacturing forms. `Chrome` remains the save/recipe identity but is displayed as Chromium with symbol Cr and atomic number 24. Titanium, tungsten, and manganese are elements rather than alloys. Chromium has a representative ore → crushed ore → concentrate → reduced dust → ingot route; steel, bronze, brass, stainless steel, and other alloys use constituent metal inputs.
- Replaced the tutorial dashboard with a nine-step sequential modal tutorial. While active, it captures gameplay input; Enter/Space advances and Left/Backspace returns. The current step and completion state are saved with the slot.
- The application uses Gradle 9.1.0 so its wrapper can run on the configured JDK 25. `run` forwards terminal input, the JAR is executable and includes runtime dependencies, and Java compilation/resource processing use UTF-8. The TUI uses Lanterna's Swing terminal, so console code-page settings do not control its rendering; its font chain uses monospaced Consolas and Java's Monospaced logical font. A headless content-check mode validates the recipe catalog, font configuration, and packaged UTF-8 text; actual glyph appearance still depends on the Swing display.

## Verification
- `.\gradlew.bat clean test jar` — passed on OpenJDK 25.0.2 with Gradle 9.1.0, including tests for tiered energy, stalled/resumed processes, save migrations, dedicated pins, energy-filtered recipes, material classifications and Chromium processing, Wooden OmniTool progression, and the late-game workstation chain.
- `.\gradlew.bat run --args=--verify-content` and direct-JAR `--verify-content` — passed with `Loaded 459 recipes. Unicode: Ω — ⚙`.
- `git -c core.whitespace=cr-at-eol diff --check` — passed.
- The interactive Swing terminal was not exercised manually in this environment. Actual glyph appearance can vary with installed font/display support.
