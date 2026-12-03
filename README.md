# CharacterCreator (Android)

Native Kotlin, Jetpack Compose (Material 3), and OpenGL ES 3.0 3D character creator featuring parametric body & face morphing, procedural animations, XPBD cloth & breast physics, a built-in 54-piece 3D wardrobe with 14 curated nightlife, beach, and casual going-out outfit sets, real-time garment tailoring, and glTF 2.0 (`.glb`) export.

## Core Capabilities

- **Body, Face & Chest Morphing**: Male/female base anatomy, bipolar body and face sliders, corrective macro morphs, runtime skin/iris/hair/eyebrow/eyelash tinting, and optional female breast jiggle spring physics (`BreastPhysics`).
- **Procedural Animations & Eye Life**: 12 built-in humanoid animations (idle + 3 variations, walk, walk backward, run, strafe left/right, jump, fall, land) driven by foot-planted IK, automatic blinking, and camera/touch look-at gaze (`EyeLife`).
- **54-Piece Built-In Wardrobe & 14 Going-Out Outfit Sets**: Complete offline `clothing.json` catalog covering 14 male & female curated outfit sets across Nightlife, Beach, and Casual Going-Out occasions, underwear, bras & sports bras, 6 dresses (maxi, sundress, cocktail, satin slip, wrap, colorblock midi), 19 tops (tees, tanks, camisoles, linen camp shirts, polos, oxfords, sweaters, Breton long-sleeves, hoodies), 12 bottoms (jeans, chinos, cargo pants, tailored trousers, leather pants, skirts, sarong wrap skirt, shorts, board shorts), 8 outerwear pieces (midnight blazer, moto/bomber/denim jackets, trench/camel/duster coats), and 5 footwear styles with automatic slot conflict and layered occlusion zone culling.
- **Hair Studio (`HairStyler` & `HairCardBuilder`) — 28 Male, Female & Unisex Styles × 4 Variations Each**: Curated `hair.json` library spanning Type 1–4 textures across Short Cuts & Fades, Medium & Layered Cuts, Long & Flowing Styles (incl. Half-Up Half-Down), Updos & Tied Styles (`Low/High Ponytail`, `Messy Bun`, `Space Buns`, `Claw-Clip Twist`), and Textured, Braided & Loc Styles (`Natural Afro`, `Halo Curls`, `Box Braids`, `Cornrows`, `Dreadlocks & Twists`). Includes 4 tailored variations per style, snap-on Modular Fronts (`Curtain`, `Blunt`, `Wispy`, `Baby Hairs`, `Curly Fringe`), 3-tier layered hair cards (scalp cap + volume/attachments + flyaways), Kajiya-Kay / Marschner dual-lobe anisotropic hair shading, procedural skin scalp fade blend, spring-bone swing physics (`HairSpringPhysics`), shoulder collision (`HairCollider`), and live sculpt sliders (`Length`, `Hairline Height`, `Crown`, `Side Taper`, `Volume`, `Waves`, `Shine`, `Scalp Fade`).
- **Tailor & Cut Studio (`GarmentStyler`) & Curated Looks**: Apply 1-tap curated outfits (`CuratedWardrobeCatalog`) or transform fitted 3D garments non-destructively (`default`, `tank`, `cap_sleeve`, `vneck`, `scoop`, `crop`, `long_sleeve`, `oversized`, `polo`) with sleeve length, hem length, fit ease, neckline depth, and 9 procedural GLSL fabric patterns (`solid`, `stripes`, `breton`, `raglan`, `colorblock`, `ombre`, `chest_band`, `pinstripe`, `hem_trim`).
- **XPBD Cloth Simulation**: Real-time 60 Hz XPBD cloth solver with body/garment capsule collisions, wind force, and multi-layer drape for dresses, skirts, and long coats.
- **glTF 2.0 Export & Presets**: Exports configured characters (baked shape or full morph targets, rest or posed, with optional animations and metadata extras) to `.glb`, plus JSON/share-code settings import/export.

## Architecture

- `app/src/main/java/com/example/core/character/` — `CatalogModels`, `BodyMorphs`, `ClothingRules`, `GarmentStyler`, `HairStyler`, `HairCardBuilder`, `HairMaterials`
- `app/src/main/java/com/example/core/animation/` — `Rig`, `Clips`, `Animator`, `Canonical`, `IdleVary`, `QMath`
- `app/src/main/java/com/example/core/simulation/` — `ClothRuntime`, `ClothSolver`, `ClothColliders`, `BreastPhysics`, `EyeLife`, `HairSpringPhysics`
- `app/src/main/java/com/example/core/gltf/` — `GlbLoader`, `GlbExporter`, `GlbPack`, `SettingsCodec`
- `app/src/main/java/com/example/render/` — `CharacterScene`, `CharacterGlRenderer`, `Shaders` (OpenGL ES 3.0 dual-lobe PBR + chromatic SSS skin & scalp fade blend, Kajiya-Kay anisotropic hair shader, dermal micro-relief & cavity AO, 3-point studio softbox IBL, garment patterns)
- `app/src/main/java/com/example/ui/` — `CharacterViewModel`, `StudioControlsPanel`, `HairStudioSection`, `ClothesTabContent`, `StudioStylistSheet`, Material 3 theme & localization (`EN` / `DA`)
- `app/src/main/assets/` — Bundled CC0 GLB base mesh, animations, clothing, hair, collider, and catalog JSON files

## Build & Test

```bash
gradle assembleDebug
gradle :app:testDebugUnitTest
```

## License

Code in this repository is licensed under **GPL-3.0-or-later** (see `LICENSE` and `LICENSE-NOTES.md`). Bundled MakeHuman character, face, hair, and clothing base assets under `app/src/main/assets/` are CC0-1.0 as documented in `LICENSE-NOTES.md` and `asset_licenses.json`.
