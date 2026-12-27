package com.sanitysubmissions;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
class Teammate
{
	private final String name;
	private final boolean clan;
	/** Whether this player counts towards the split or the team. The user can change it. */
	private boolean included;
}
