package com.sanitysubmissions;

import javax.annotation.Nullable;
import lombok.Value;

/** One finished boss or raid, using the boss name from the clan's own list. */
@Value
class Completion
{
	String boss;
	/** Null for bosses that are not raids. */
	@Nullable
	Raid raid;
	/** mm:ss.cc, the format the Sanity bot stores. */
	String time;
	/** Team size as stated by the game, or 0 when the message does not say. */
	int teamSize;
	boolean newPersonalBest;
}
