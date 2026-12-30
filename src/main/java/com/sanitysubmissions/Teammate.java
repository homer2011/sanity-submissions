package com.sanitysubmissions;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
class Teammate
{
	/** How the plugin knows about this player. The names go to the bot in lower case. */
	enum Seen
	{
		/** In the raid when it was completed */
		RAID,
		/** Attacked the same boss */
		FIGHT,
		/** A clanmate who was close, but not seen fighting */
		NEARBY,
		/** In the RuneLite party, wherever they were */
		PARTY,
		/** Typed in by the user */
		ADDED
	}

	private final String name;
	private final boolean clan;
	private final Seen seen;
	/** Whether this player counts towards the split or the team. The user can change it. */
	private boolean included;
}
