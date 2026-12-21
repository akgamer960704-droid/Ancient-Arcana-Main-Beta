# Ancient Arcana (Beta 4 — `0.4.0-beta`)

Endgame addon for **Iron's Spells 'n Spellbooks** on **Minecraft Forge `1.20.1`** (`47.4.0+`).

## Required Dependencies
- **Minecraft Forge:** `1.20.1` (`47.4.0+`)
- **Iron's Spells 'n Spellbooks:** `1.20.1-3.16.0+` (built against `1.20.1-3.16.4`, open upper bound)
- **Curios API:** `5.14.1+1.20.1+`
- **GeckoLib 4:** `4.4+` (tested with `4.8.2`)
- **PlayerAnimator:** `1.0.2-rc1+1.20+`
- **JEI (Optional):** `15.2.0.27+` (enables the *Ancient Cauldron Infusion* JEI recipe tab)

## Included Content (Beta 4)
- **Ancient School & Mythic Rarity:** `ancient_arcana:ancient` school, Mythic rarity formatting, dual-icon Grimoire sketches vs. HUD icons, real-world clock cooldowns, unstoppable chanted rituals, opt-in F1 cinematic camera, `/ancientvoice male|female`, and Creative `/ancient reset`.
- **Overdraw Passive System:** Triggers above 20,000 Mana cast (paused during Sovereign Contract trial arenas, resuming upon return), with uncurable debuffs and random item-destruction penalty on death.
- **Alchemist Cauldron Progression & Relics:** Mythic Ink (2-min brew), Ancient Orb (3-charge Scroll Forge focus), Ancient Spellbook (12 slots, `+20%` all-school Spell Power, uncapped up to `999,999` Max Mana), Ancient Mana Upgrade Orb (`+1,000`), Cursed Mana Orb (`+10,000`), Cursed Key, and Ancient Shears (3D GeckoLib + two-handed PlayerAnimator snip).
- **3D Interactive Grimoires & Eldritch Manuscript Overhaul:** Placeable 3D Ancient Grimoire, Veilbreaker-transformed Cursed Ancient Grimoire with 3D Demon Head Keyhole unlock, and 3D chained Eldritch Manuscript overhaul.
- **Cursed Wizard Mini-Boss:** Disguised villagers revealed by Veilbreaker; unbreakable Starry Black Domain Expansion duel dropping the Cursed Key.
- **Ancient & Cursed Spells:**
  - *Ancient Grimoire:* **Disintegration**, **Veilbreaker**, **Aegis Seal**, **Sovereign Contract** (Starry Void Trial Dimension, auto-scaling `contract_circle`, Rage-empowered duel, Legendary Contract Summon Scrolls with dynamic mob portrait icons & Forgemaster fusion support).
  - *Cursed Ancient Grimoire:* **Divine Judgement**, **Another World** (100×100 permanent sanctuary + Another World Gate & shared Superflat dimension), and **Ancient Forgemaster** (HD Altar GUI + Mythic Fused Spell engine).

## Building via GitHub Actions
1. Extract the contents of this archive directly into your GitHub repository root (ensuring `.github/workflows/build.yml`, `build.gradle`, `gradle.properties`, `settings.gradle`, `gradle/`, and `src/` are at the repo root) and push to `main` or `master`.
2. GitHub Actions (`Build Ancient Arcana Beta 4`) runs `gradle build --no-daemon --stacktrace` on JDK 17 + Gradle 8.8 and uploads the compiled JAR artifact (`ancient-arcana-1.20.1-beta4-jar`).
3. Optional offline fallback: place `irons_spellbooks-1.20.1-3.16.4.jar` inside a `libs/` directory in the repository root if Iron's Maven is unreachable.
