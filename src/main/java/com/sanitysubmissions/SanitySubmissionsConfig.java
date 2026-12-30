package com.sanitysubmissions;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

@ConfigGroup(SanitySubmissionsConfig.GROUP)
public interface SanitySubmissionsConfig extends Config
{
	String GROUP = "sanitysubmissions";

	enum SoloTimes
	{
		OFF,
		NEW_PB,
		ALL
	}

	@ConfigSection(name = "Discord", description = "Where submissions are sent", position = 0)
	String discord = "discord";

	@ConfigSection(name = "Drops", description = "Which drops to offer for submission", position = 1)
	String drops = "drops";

	@ConfigSection(name = "Times", description = "Which times to offer for submission", position = 2)
	String times = "times";

	@ConfigSection(name = "Bingo", description = "What to show during a clan bingo", position = 3)
	String bingo = "bingo";

	@ConfigItem(
		keyName = "webhookUrl",
		name = "Webhook link",
		description = "The Discord webhook link from the clan's pinned message. Do not share it outside the clan.",
		section = discord,
		position = 0,
		secret = true
	)
	default String webhookUrl()
	{
		return "";
	}

	@ConfigItem(
		keyName = "trackDrops",
		name = "Track drops",
		description = "Offer your own drops for submission",
		section = drops,
		position = 0
	)
	default boolean trackDrops()
	{
		return true;
	}

	@ConfigItem(
		keyName = "minimumValue",
		name = "Minimum value (m)",
		description = "Drops worth at least this many million are offered. Decimals are fine. Items on the clan's list are always offered.",
		section = drops,
		position = 1
	)
	default double minimumValue()
	{
		return 2.5;
	}

	@ConfigItem(
		keyName = "teammateDrops",
		name = "Clanmates' raid drops",
		description = "Also offer raid drops that a clanmate on your team received",
		section = drops,
		position = 2
	)
	default boolean teammateDrops()
	{
		return true;
	}

	@ConfigItem(
		keyName = "openPanel",
		name = "Open side panel on drop",
		description = "Open the side panel when you get a drop, so you can check it",
		section = drops,
		position = 3
	)
	default boolean openPanel()
	{
		return true;
	}

	@ConfigItem(
		keyName = "updateList",
		name = "Use the clan website",
		description = "Get the clan's current pinned values, registered alts, points, ranks and bingo from sanityosrs.com when you log in, the bingo every 10 minutes, and the teams with their icons and finished tiles every minute during a bingo. Your player name is sent to it to show whether your submissions were approved, also in the chat. During a bingo, items on the bingo list are offered whatever they are worth. The bingo tab shows the board, with pictures from the OSRS wiki.",
		warning = "This feature submits your IP address and player name to sanityosrs.com, and your IP address to the OSRS Wiki.\n"
			+ "These are 3rd-party servers not controlled or verified by RuneLite developers.",
		section = drops,
		position = 4
	)
	default boolean updateList()
	{
		return false;
	}

	@ConfigItem(
		keyName = "bingoCodeword",
		name = "Bingo codeword",
		description = "Shows this word and the time on the screen, so they are in every screenshot, and ticks Bingo drop for you. Empty it after the bingo.",
		section = bingo,
		position = 0
	)
	default String bingoCodeword()
	{
		return "";
	}

	@ConfigItem(
		keyName = "statusPopUp",
		name = "Drop status pop-up",
		description = "Show a pop-up like the collection log's when a drop or time of yours is approved or denied. It is always told in the chat. Needs \"Use the clan website\".",
		section = drops,
		position = 5
	)
	default boolean statusPopUp()
	{
		return false;
	}

	@ConfigItem(
		keyName = "tilePopUp",
		name = "Tile pop-up",
		description = "Show a pop-up like the collection log's when your team finishes a tile. Needs \"Use the clan website\".",
		section = bingo,
		position = 1
	)
	default boolean tilePopUp()
	{
		return true;
	}

	@ConfigItem(
		keyName = "tileMessages",
		name = "Tiles in chat",
		description = "Tell in the chat when any team finishes a tile. Needs \"Use the clan website\".",
		section = bingo,
		position = 2
	)
	default boolean tileMessages()
	{
		return true;
	}

	@ConfigItem(
		keyName = "teamIcons",
		name = "Team icons",
		description = "Show the icon of someone's team next to their rank in the clan chat and the clan's member list, from an hour before a bingo until it ends. Needs \"Use the clan website\".",
		section = bingo,
		position = 3
	)
	default boolean teamIcons()
	{
		return true;
	}

	@ConfigItem(
		keyName = "headIcons",
		name = "Icons above heads",
		description = "Show the icon of someone's team above their head in the game, from an hour before a bingo until it ends. Needs \"Use the clan website\".",
		section = bingo,
		position = 4
	)
	default boolean headIcons()
	{
		return true;
	}

	@ConfigItem(
		keyName = "teamTimes",
		name = "Team times",
		description = "Offer every raid time where the whole team is in the clan, as it may be a teammate's PB",
		section = times,
		position = 0
	)
	default boolean teamTimes()
	{
		return true;
	}

	@ConfigItem(
		keyName = "soloTimes",
		name = "Solo times",
		description = "Which solo times to offer",
		section = times,
		position = 1
	)
	default SoloTimes soloTimes()
	{
		return SoloTimes.NEW_PB;
	}
}
