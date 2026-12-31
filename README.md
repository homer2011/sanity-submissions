# Sanity Submissions

A RuneLite plugin for the Sanity clan. It notices drops and raid times, works out who was on the team, and sends them to the clan Discord with a screenshot. The Sanity bot turns each one into a normal submission.

## Using it

1. Paste the clan's webhook link into the plugin settings.
2. **Drops:** when you get a drop on the clan's list, or one worth at least 2.5m, the side panel opens with the item, value and team filled in. Check it and press Submit. You can change the 2.5m in the settings. GE prices are rounded up to whole millions. Pieces that cannot be traded, such as a noxious blade or an ultor vestige, get their share of the price of the finished item.
   "Bingo drop" is ticked for you while a bingo is running, or when you filled in a bingo codeword, unless the item is not on the bingo list. Untick it if the drop is not for the bingo. With "Use the clan website" on, items on the bingo list are offered whatever they are worth while a bingo is running.
3. **Times:** after a raid with only clan members, a chat line shows the time and team. Type `::submit` to send it, or use the side panel.
4. In Discord, press the green button under the bot's message to finish.

If a clanmate on your raid team gets the drop, it is added to your side panel too, in case they do not submit it. The bot ignores the second one if you both do.

Submissions are kept until you send or dismiss them, up to the last 10. They are gone when RuneLite closes.

**Is everything on?** At the top of the side panel, four dots show whether your webhook link, RuneLite's Loot Tracker, "Use the clan website" and the RuneProfile plugin are there. Green is fine. Red means that something does not work without it, and yellow that it works but you miss something. Hover over one to see what to do.

**Your submissions:** with "Use the clan website" on, the last 20 drops and times you submitted are listed under the ones that are waiting, also those from Discord commands. The dot shows the status:

- Blue: you still have to press "Looks good" under the bot's message in Discord.
- Yellow: awaiting approval.
- Green: approved.
- Red: denied.

Hover over one to see its number, date and who reviewed it. The list is updated every minute while it is open or something in it is not reviewed yet.

A chat line tells when one is approved or denied. If that happened while RuneLite was closed, it is told when you log in again. "Drop status pop-up" in the settings also shows it in a pop-up like the collection log's.

**Bingo codeword:** fill it in in the settings, and it is shown on the screen with the time in UTC, so it is in every screenshot. Hold Alt to move it. Empty it after the bingo, because it also ticks "Bingo drop".

With "Use the clan website" on, the side panel also shows your points and what the next rank takes, and a chat line at login tells about a bingo that is running or starts within a week.

**Bingo tab:** with "Use the clan website" on, the second tab of the side panel shows the board of the bingo that is running or was last, with your own team first. Finished tiles are green and started ones are yellow. Click a tile to see its items and how many your team has. Hover over an item to see who got it, or click it to list each drop with its number, players and a link to the proof, which opens in your browser. You can choose other teams and older bingos. On a Levels bingo, levels that nobody has reached stay hidden.

**During a bingo,** with "Use the clan website" on:

- A pop-up like the collection log's shows when your team finishes a tile or a level.
- A chat line tells when any team finishes a tile.
- In the clan chat and the clan's member list, everyone on a team has the team's icon next to their rank, from an hour before the start until the end. The icon is chosen on the website. A team without one gets a flag in the color it has there.
- The same icon is drawn above the heads of players on a team, just above the name and rank of RuneLite's Player Indicators plugin.

Each has its own setting. It can take up to a minute and a half before a tile that staff approved is told.

## Who counts as on the team

- **Raids:** everyone in the raid party when the raid was completed.
- **Other bosses:** everyone attacking the same boss. In the open world only clan members start ticked. Clanmates who were close but not fighting are listed unticked.
- **RuneLite party:** outside raids, if your party is not the same as the players who were fighting, you can choose "Nearby" or "Party" in the side panel.

Clan members are the players on the in-game clan list. With "Use the clan website" on, alts registered with the Sanity bot count too, even if they are not in the in-game clan.

You can tick, untick and add players before sending. If the picture is not clear, "Retake screenshot" replaces it with what the game shows at that moment.

## What is sent

Nothing is sent until you submit. A submission contains your name, the drop or time, the names of the ticked players and a screenshot of the game window. A drop also contains the names under "Who was there" that you did not tick, 20 at most, and your kill count when you got the drop yourself. Staff see those next to the submission. Players who are not on that list are never sent. The screenshot includes your chat box, so look at the preview first. It goes to the Discord webhook you pasted in, and Discord sees your IP address.

"Use the clan website" is off by default. When on, the plugin downloads the clan's pinned values, its members with their registered RSNs and points, the ranks, and the bingo items and dates from sanityosrs.com when you log in. The bingo items and dates are checked again every 10 minutes. During a bingo it gets the teams, their icons, their players and their finished tiles every minute. The bingo tab gets the board from there while it is open, and the tile pictures from the OSRS wiki. To list your earlier submissions it sends your player name to sanityosrs.com, and nothing else about you. Those websites also see your IP address.

## Credits

The look of the bingo board is based on the [Nylocas plugin](https://github.com/nikoleinonen/nylocas-runelite-plugin) by nikoleinonen (BSD-2-Clause). The pop-ups, the icons next to the rank and the list of kill counts are based on the [Valiance plugin](https://github.com/Sicryption/ValianceClanPlugin) by Encryptiron, see [its license](src/main/resources/com/sanitysubmissions/valiance-license.txt).
