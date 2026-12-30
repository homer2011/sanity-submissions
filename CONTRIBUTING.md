# Working on Sanity Submissions

## How it is built

All network traffic is in two files:

- `DiscordSender`: one POST to the webhook the user pasted in, and only when they submit. Other hosts than Discord are refused.
- `ClanWebsite`: seven GET requests to sanityosrs.com, one of them with the player's name, and the bingo pictures from oldschool.runescape.wiki. Off by default, with a warning on the setting that says what is sent.

The rest, in the order it is easiest to read:

| File | What it does |
| --- | --- |
| `SanitySubmissionsPlugin` | Listens for loot, chat and ticks, and decides what to offer |
| `PartyTracker` | Works out who was on the team |
| `CompletionParser`, `LootMessage` | Read the game's chat messages |
| `SubmissionPanel` | The side panel |
| `HistoryPanel`, `PastSubmission` | What you submitted before, with its status |
| `BingoPanel`, `BingoBoard` | Its bingo tab, and the board as the website sends it |
| `CodewordOverlay` | The bingo codeword on the screen |
| `Submission`, `Teammate`, `Completion`, `Screenshot`, `Raid`, `Names`, `DropCatalog` | Small data classes and helpers |

It adds no dependencies, uses no reflection, writes no files, only remembers in RuneLite's settings which submissions were not reviewed yet, and sends no input to the game. For its pop-ups it opens the game's own notification interface and runs the game's script for it (`PopUps`). `src/test` is not part of the published plugin.

## Running it

`./gradlew run` starts RuneLite with the plugin loaded. `./gradlew test` runs the tests.

### Trying it without raiding

The client started by `./gradlew run` has extra chat commands that fake drops and times. They are test code and not part of the published plugin. Log in on a normal world, then type:

| Command | What happens |
| --- | --- |
| `::simdrop` | You get a Scythe of vitur in ToB. Add an item name for another drop: `::simdrop Twisted bow` |
| `::simmate` | A clanmate gets an Avernic defender hilt. An item name works here too |
| `::simpet` | You get a Lil' zik. A pet name works here too |
| `::simtime tob` | You finish a raid with a new best time. Also `toa`, `cox` and `tfa` |
| `::simbingo` | Puts the whole clan on two pretend teams, and both finish a tile: a pop-up, two chat lines, two pretend lines in the clan chat that only you see, and a flag or a partyhat in the clan chat, in the member list and above heads. Every third time a level is done. `::simbingo off` stops it |
| `::simteam Name one, Name two` | Sets who is on your test team. Without names it goes back to the standard team |

The standard team is you and the first other member on the clan list, plus "Test Rando" from outside the clan for drops. Nothing is sent until you press Submit or type `::submit`, so set a webhook for a private test channel first.
