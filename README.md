# Sanity Submissions

A RuneLite plugin for the Sanity clan. It notices drops and raid times, works out who was on the team, and sends them to the clan Discord with a screenshot. The Sanity bot turns each one into a normal submission.

## Using it

1. Paste the clan's webhook link into the plugin settings.
2. **Drops:** when you get a drop on the clan's list, or one worth at least 2.5m, the side panel opens with the item, value and team filled in. Check it and press Submit. You can change the 2.5m in the settings. GE prices are rounded up to whole millions. Tick "Bingo drop" if it counts for the clan bingo.
   With "Use the clan website" on, items on the bingo list are offered whatever they are worth while a bingo is running. Those under your minimum value are ticked as bingo already.
3. **Times:** after a raid with only clan members, a chat line shows the time and team. Type `::submit` to send it, or use the side panel.
4. In Discord, press the green button under the bot's message to finish.

If a clanmate on your raid team gets the drop, it is added to your side panel too, in case they do not submit it. The bot ignores the second one if you both do.

Submissions are kept until you send or dismiss them, up to the last 10. They are gone when RuneLite closes.

**Bingo codeword:** fill it in in the settings, and it is shown on the screen with the time in UTC, so it is in every screenshot. Hold Alt to move it.

With "Use the clan website" on, the side panel also shows your points and what the next rank takes, and a chat line at login tells about a bingo that is running or starts within a week.

## Who counts as on the team

- **Raids:** everyone in the raid party when the raid was completed.
- **Other bosses:** everyone attacking the same boss. In the open world only clan members start ticked. Clanmates who were close but not fighting are listed unticked.
- **RuneLite party:** outside raids, if your party is not the same as the players who were fighting, you can choose "Nearby" or "Party" in the side panel.

Clan members are the players on the in-game clan list. With "Use the clan website" on, alts registered with the Sanity bot count too, even if they are not in the in-game clan.

You can tick, untick and add players before sending. If the picture is not clear, "Retake screenshot" replaces it with what the game shows at that moment.

## What is sent

Nothing is sent until you submit. A submission contains your name, the drop or time, the names of the ticked players and a screenshot of the game window. The screenshot includes your chat box, so look at the preview first.

"Use the clan website" is off by default. When on, the plugin downloads the clan's pinned values, its members with their registered RSNs and points, the ranks, and the bingo items and dates from sanityosrs.com when you log in. It sends nothing about you, but the website sees your IP address.

## For reviewers

All network traffic is in two files:

- `DiscordSender`: one POST to the webhook the user pasted in, and only when they submit. Other hosts than Discord are refused.
- `ClanWebsite`: five GET requests to sanityosrs.com. Off by default, with the IP address warning on the setting.

The rest, in the order it is easiest to read:

| File | What it does |
| --- | --- |
| `SanitySubmissionsPlugin` | Listens for loot, chat and ticks, and decides what to offer |
| `PartyTracker` | Works out who was on the team |
| `CompletionParser`, `LootMessage` | Read the game's chat messages |
| `SubmissionPanel` | The side panel |
| `CodewordOverlay` | The bingo codeword on the screen |
| `Submission`, `Teammate`, `Completion`, `Screenshot`, `Raid`, `Names`, `DropCatalog` | Small data classes and helpers |

It adds no dependencies, uses no reflection, writes no files and sends no input to the game. `src/test` and `tester` are not part of the published plugin.

## Development

`./gradlew run` starts RuneLite with the plugin loaded. `./gradlew test` runs the tests.

### Trying it without raiding

The client started by `./gradlew run` has extra chat commands that fake drops and times. They are test code and not part of the published plugin. Log in on a normal world, then type:

| Command | What happens |
| --- | --- |
| `::simdrop` | You get a Scythe of vitur in ToB. Add an item name for another drop: `::simdrop Twisted bow` |
| `::simmate` | A clanmate gets an Avernic defender hilt. An item name works here too |
| `::simpet` | You get a Lil' zik. A pet name works here too |
| `::simtime tob` | You finish a raid with a new best time. Also `toa`, `cox` and `tfa` |
| `::simteam Name one, Name two` | Sets who is on your test team. Without names it goes back to the standard team |

The standard team is you and the first other member on the clan list, plus "Test Rando" from outside the clan for drops. Nothing is sent until you press Submit or type `::submit`, so set a webhook for a private test channel first.

### Letting others test before it is on the Plugin Hub

For each new version, raise `version` in `runelite-plugin.properties` and run `./gradlew release`. It runs the tests and makes two numbered zips:

- `build/sanity-submissions-tester v1.8.zip` for Windows users with RuneLite installed. It has the plugin without the `::sim` commands, a `start.bat` and instructions.
- `../sanity-submissions v1.8.zip`, a copy of this folder without the build output.

The side panel shows the version. Make a new version after a RuneLite update too.
