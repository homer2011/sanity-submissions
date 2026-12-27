package com.sanitysubmissions;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;

/** A chat message saying that a named player received an item. */
@Value
class LootMessage
{
	private static final Pattern FOUND_SPECIAL = Pattern.compile(
		"^(?<name>.{1,12}?) found something special: (?<item>.+?)\\.?$");
	private static final Pattern COX_SPECIAL = Pattern.compile("^(?<name>.{1,12}?) - (?<item>.+?)\\.?$");
	private static final Pattern CLAN_RAID_LOOT = Pattern.compile(
		"^(?<name>.{1,12}?) received special loot from a raid: (?<item>.+?)\\.?$");
	private static final Pattern CLAN_PET = Pattern.compile(
		"^(?<name>.{1,12}?) (?:has a funny feeling like .+ followed|feels something weird sneaking into .+ backpack"
			+ "|feels like .+ acquired something special): (?<item>.+?)(?: at .+)?\\.?$");

	String player;
	String item;

	/** Messages shown inside the raid itself. */
	static Optional<LootMessage> fromRaid(String message, Raid raid)
	{
		Optional<LootMessage> found = match(FOUND_SPECIAL, message);
		return found.isPresent() || raid != Raid.COX ? found : match(COX_SPECIAL, message);
	}

	/** Broadcasts in the clan channel. */
	static Optional<LootMessage> fromClan(String message)
	{
		Optional<LootMessage> loot = match(CLAN_RAID_LOOT, message);
		return loot.isPresent() ? loot : match(CLAN_PET, message);
	}

	private static Optional<LootMessage> match(Pattern pattern, String message)
	{
		Matcher matcher = pattern.matcher(message);
		return matcher.find()
			? Optional.of(new LootMessage(matcher.group("name").trim(), matcher.group("item").trim()))
			: Optional.empty();
	}
}
