# Phantom Rework

[![Download on Modrinth](https://img.shields.io/badge/Download_on-Modrinth-00AF5C?style=for-the-badge&logo=modrinth&logoColor=white)](https://modrinth.com/mod/phantom-rework) [![Join Discord](https://img.shields.io/badge/Join-Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.gg/EDyrpjbCv4) [![Star on GitHub](https://img.shields.io/badge/Star_on-GitHub-181717?style=for-the-badge&logo=github&logoColor=white)](https://github.com/aste2d/phantom-rework) [![Support on Ko-fi](https://img.shields.io/badge/Support_on-Ko--fi-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/aste2d)

![A large phantom grabbing a player](docs/media/cover-hq.webp)

Phantoms become neutral hunting packs that feed on rotten flesh. Staying awake still causes them to spawn, but does not make them attack players. Attacking a phantom, interfering with its hunt, or taking its food provokes the pack. Large phantoms can lift and drop their enemies, or carry hostile mobs to them.

**Server-side installation. Vanilla clients supported.** Available for Minecraft Java 26.3 and 26.4 on Fabric.

[Video with sound](docs/media/cover-hq.mp4).

English · [简体中文](README.zh_cn.md)

## Hunting packs

Phantoms retain vanilla natural spawning conditions. Phantoms from the same spawning batch form a pack and share anger with nearby pack members.

A pack becomes hostile when you:

- Attack one of its phantoms.
- Attack a mob the pack is hunting, even without killing it.
- Pick up rotten flesh while a phantom is eating it.

Passing by, watching a hunt, and picking up unguarded rotten flesh do not provoke the pack. Hoppers can collect food without provoking phantoms.

![A phantom eating rotten flesh](docs/media/feeding.webp)

[High-quality video with sound](docs/media/feeding.mp4)

Default prey includes zombies, drowned, husks, zombie villagers, zombified piglins, zombie horses, zoglins, zombie nautiluses, and camel husks. Headgear and overhead shelter prevent ordinary hunting. They do not prevent retaliation after provocation.

## Large phantoms

| Move | Behavior |
| --- | --- |
| Swoop | Flies toward a target and deals contact damage. Available to both sizes. |
| Throw | Grabs a target, flies upward, and releases it to fall. Large phantoms only. |
| Transport | Carries a mob that can attack its enemy and releases it nearby. Large phantoms only. |

Transport checks the carried mob's attack conditions. For example, a phantom can bring a creeper to a hostile player. Flying mobs, passengers, mobs carrying passengers, and sitting tame animals are excluded from transport.

![A large phantom delivering a creeper](docs/media/creeper-transport.webp)

[Video with sound](docs/media/creeper-transport.mp4). Transport weight is set to 100% for this demonstration; the creeper uses vanilla behavior.

Large phantoms have a 15% natural spawn chance on Normal and 25% on Hard. Easy and Passive presets do not naturally spawn large phantoms. Their maximum health is determined at spawning: 36 health plus 0.5 per complete day the corresponding player has gone without rest. It does not keep increasing afterward.

## Responding to throws

A direct phantom hit starts a player's throw meter, including a hit blocked with a shield. Time and successful attacks on phantoms then build the meter. Multiple large phantoms share one meter per player.

At 50 points the blue ring appears and a nearby hostile large phantom roars. Each time a large phantom chooses an attack against an eligible player, the chance to throw equals the current meter percentage. Below 50 points it cannot throw. A failed roll falls back to swooping or transporting. The grab has a 1.5-second windup.

![The blue throw warning ring](docs/media/throw-warning.jpg)

- **Raise a shield:** facing the grab with a shield prevents it and reduces the meter.
- **Take shelter:** remaining under cover progressively increases meter drain. Passive gain still applies, so the meter may not fall immediately.
- **Disengage:** with no hostile phantoms nearby, the meter drains by 10 points per second.
- **Sleep or die:** clears the throw meter.

During a throw, the meter stays at its triggering value until release. A carried entity cannot directly melee its carrier; other attackers and passive retaliation such as Thorns still work. Killing the phantom releases its passenger, with fall distance calculated from the release point.

![A large phantom lifts and drops a player](docs/media/player-throw.webp)

[Video with sound](docs/media/player-throw.mp4). This demonstration uses the Hard preset and 25 days without rest.

### Armor and falling

Large phantoms use the same base attack as normal phantoms. Vanilla armor applies to every slot. A helmet halves direct phantom and carrying collision damage after armor, without affecting falls. Each damaging hit against a helmeted player adds 5 meter points for a normal phantom or 10 for a large one. A fully blocked attack only starts the meter.

For players, the meter percentage at attack selection scales the target height after difficulty adjustments. At 75 points a 19-block throw becomes 14.25 blocks. Hard adjusts for maximum health and fall protection. Terrain, water, Slow Falling and changes after release can affect the result.

## Hearing accessibility

Ground rings work independently of Hearing Accessibility. A player's ring appears at 50 points and disappears while being carried. Non-player throw targets show a ring once selected.

Hearing Accessibility adds up to two unlabeled bars: your own meter and the highest meter among other players within 16 blocks. Zero-progress bars are hidden. Ground rings are dark blue for yourself and light blue for other targets. Bars use vanilla blue and white unless the optional matching resource pack is enabled.

## Settings

Use `/aste settings` to open the mod directory, or `/aste phantom` to open phantom settings directly. Players can change personal cues; operators can change server combat rules.

Settings cover presets, large-phantom chance, throw height, meter growth, shields, attack weights, and transport range. Each built-in prey type has its own switch. Operators can add other mods' mobs by entity ID; players and phantoms cannot be added as hunting targets.

The default preset follows world difficulty. Other presets are Passive, Easy, Normal, and Hard. Passive phantoms move and eat but do not hunt, attack, or retaliate. Peaceful world difficulty prevents natural phantom spawning.

<details>
<summary>Default settings and difficulty</summary>

| Setting | Easy | Normal | Hard |
| --- | --- | --- | --- |
| Large phantom chance | 0% | 15% | 25% |
| Base throw height | 13 blocks | 16 blocks | 19 blocks, adjusted for fall resistance |
| Meter gain per hit | 8 | 12 | 15 |
| Meter reduction on shield block | 100 | 50 | 33 |
| Passive gain per second | 0 | 1 | Complete days without rest minus 3; clamped to 0–100 |
| Insomnia statistic on death | Reset | Halved | Retained |

The meter has a maximum of 100. Clearing it on death is separate from changing the insomnia statistic. Built-in prey and shield blocking are enabled by default. Bat membrane drops are disabled, and the custom prey list starts empty. Switching presets reloads the corresponding parameters; following world difficulty also reloads them when the world difficulty changes.

</details>

<details>
<summary>Installation and compatibility</summary>

Use **0.1.0-alpha.14+26.3** for Minecraft Java 26.3 or **0.1.0-alpha.14+26.4** for 26.4. Both releases require **Java 25**, and **Fabric Loader 0.20.1 or a newer compatible version**. Install the matching JAR in the server's mods folder, or in a Fabric single-player instance. Required Fabric API modules are bundled. Joining players need neither the mod nor a resource pack.

The optional [blue-bar resource pack](resourcepacks/phantom-blue-bars-26.3.zip) changes vanilla blue and white boss-bar textures, including bars used by other mods. Ground-ring colors work without it.

Killer Queen Creeper is optional. When installed together, both mods share the settings directory and Hearing Accessibility preference.

</details>

<details>
<summary>Technical details and limitations</summary>

Menu changes apply immediately and are saved to `config/phantom-rework.json`. Editing this file manually requires a server restart.

Grabs use vanilla passenger synchronization and show a riding pose. Transport checks existing attack targets and vanilla target selectors, but does not yet cover every Brain AI relationship. Complex terrain, large multiplayer populations, and other mods' entities and armor require further testing.

Operators can use `/aste phantom set <key> <value>`, `/aste phantom targets add <entity ID>`, and `/aste phantom targets remove <entity ID>`. `/aste phantom debug` provides test spawning, insomnia-statistic controls, and meter controls.

Operators can choose Throw now or run `/aste phantom debug throw <height> [target]` (1–128 blocks). Your nearest idle large debug phantom within 64 blocks prioritizes your own visible debug zombies within 32 blocks of it, then the nearest eligible mob. Specify a player name or `@s` to test a player. The temporary meter shows requested height divided by full throw height, capped at 100%. The ground ring, roar, 1.5-second warning, shields and actual fall damage apply.

Build with `./gradlew build`; JARs are written to `build/libs/`. Integration tests are built separately with `./gradlew smokeJar`. Run them only in an isolated test instance: they modify the world and stop the server on completion.

</details>

## License

**All Rights Reserved**

**You are free to:**

- Include Phantom Rework in **any modpack**.
- Share the official [Modrinth page](https://modrinth.com/mod/phantom-rework).
- Modify the code for **personal use**.

**Without permission, you may not:**

- Redistribute the project or its files separately from a modpack.
- Reuse the code or assets in another public project.

See [LICENSE](LICENSE) for the full terms.
