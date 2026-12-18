# Minefair

Run an in-game convention on a Paper server: exhibitor booths, a live schedule, a visitor stamp passport, **Craftcoins** and a cosmetics shop (hats and emotes).

**Requires:** Paper 1.21+ and Java 21.

## Build & install
```
mvn package
```
Copy `target/Minefair-1.1.0.jar` into your server's `plugins/` folder and restart. To target a different Paper version, change the `paper-api` version in `pom.xml` (emote particles use `Particle.valueOf`, which assumes an API where `Particle` is still an enum, as in 1.21.4).

**Upgrading from 1.0.0:** delete `plugins/Minefair/config.yml` once (or copy the new `economy`, `cosmetics`, `hats`, `emotes` sections into it) so the new defaults appear. The old diamond reward is replaced by `passport.reward-coins`.

## Quick start
1. Make a world for the fair and add its name to `protected-worlds` in `plugins/Minefair/config.yml`.
2. Mark a booth: stand on one corner, `/fair pos1`; stand on the opposite corner, `/fair pos2`; then stand where visitors should arrive and run `/fair booth create cafe`.
3. Exhibitors stand in a vacant booth and run `/fair booth claim`, then `/fair booth setdesc Best pixel art in town`.
4. Schedule events: `/fair event add keynote 18:30 45 Opening Keynote` (id, start time, minutes, title). You become the event's teleport point.
5. Visitors use `/fair schedule` and `/fair passport`, earn Craftcoins by visiting booths, and spend them in `/fair shop`.

## Features
- **Booths** – protected regions with an owner, trusted builders, a description and a teleport point. In protected worlds nobody can build outside booths they're allowed in.
- **Schedule** – events with reminders (default 10/5/1 min), a "NOW LIVE" title + sound, a bossbar countdown, and click-to-teleport links in chat.
- **Passport** – walking into someone else's booth collects a stamp. Collect `passport.stamps-required` stamps to trigger the reward commands from the config.

- **Craftcoins** – visitors earn coins the first time they enter a booth (default 10), a small amount for returning to a booth (default 1, once per 30 min per booth), and a bonus for completing their passport (default 50). Your own booth never pays you. Balances are saved to `balances.yml`.
- **Cosmetics** – `/fair shop` opens a Craftcoin Shop GUI. **Hats** are worn in the helmet slot and can't be dragged out, dropped or lost on death; they come off on logout and return when you rejoin. **Emotes** broadcast a message to nearby players with an animation (arm swings, spin, jump), particles and a sound. Free items cost 0; everything is configured under `hats:` and `emotes:` in `config.yml`.

## Commands
| Command | Who | What |
|---|---|---|
| `/fair schedule` | everyone | upcoming & live events |
| `/fair passport` | everyone | your stamps |
| `/fair booth list / info / tp` | everyone | browse booths |
| `/coins` (or `/fair coins`) | everyone | your balance |
| `/coins pay <player> <amount>` | everyone | send Craftcoins to someone |
| `/coins top` | everyone | richest visitors |
| `/fair shop` | everyone | buy and wear hats, buy and play emotes |
| `/fair hat [id\|off]` | everyone | wear a hat you own / take it off |
| `/fair emote [id]` | everyone | play an emote you own |
| `/fair booth claim / release` | exhibitors | take or give up a booth |
| `/fair booth setdesc / setspawn / trust / untrust` | owner | manage your booth |
| `/fair pos1`, `/fair pos2`, `/fair booth create / delete / assign` | admin | build the fair |
| `/fair event add / remove / tp` | admin (tp: everyone) | manage the schedule |
| `/coins give / take / set <player> <amount>` | admin | adjust balances |
| `/fair reload` | admin | reload config, hats and emotes |

Aliases: `/minefair`, `/mfair`; `/craftcoins` for `/coins`.

## Permissions
- `minefair.use` (default: everyone)
- `minefair.exhibit` (default: everyone) – claim booths
- `minefair.admin` (default: op) – create booths/events, give/take Craftcoins, bypass protection

## Notes
- Armor hats (leather, golden, turtle) still give normal armor points. Use heads or blocks for purely cosmetic hats.
- The shop shows the first 18 hats and first 18 emotes.
- Default emotes: Wave, Clap, Love, Cheer, Dance, Dab and Gangnam Style. Dab briefly tilts your head down, so you can't look up for about a second and a half.
- If you already have a `config.yml`, copy the `dab` and `gangnam-style` entries (and the new `GALLOP` / `DAB` animations) from the new default into your `emotes:` section.
- Custom hat models (resource pack) and Vault support are not included yet.
