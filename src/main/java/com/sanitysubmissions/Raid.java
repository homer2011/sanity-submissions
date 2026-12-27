package com.sanitysubmissions;

import java.util.Locale;
import javax.annotation.Nullable;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
enum Raid
{
	COX("Chambers of Xeric"),
	TOB("Theatre of Blood"),
	TOA("Tombs of Amascut"),
	TFA("Fractured Archive");

	private final String gameName;

	/** Finds the raid in any text naming it, such as a loot source or a kill count message. */
	@Nullable
	static Raid in(String text)
	{
		String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
		for (Raid raid : values())
		{
			if (lower.contains(raid.gameName.toLowerCase(Locale.ROOT)))
			{
				return raid;
			}
		}
		return null;
	}
}
