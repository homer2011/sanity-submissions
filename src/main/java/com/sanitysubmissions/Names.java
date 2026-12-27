package com.sanitysubmissions;

import java.util.Locale;
import net.runelite.client.util.Text;

/**
 * Player names reach the plugin from chat, widgets and client variables, each with its own
 * spacing and tags. Everything is cleaned here so the same player is never counted twice.
 */
final class Names
{
	private Names()
	{
	}

	/** Display form: no tags, plain spaces. */
	static String clean(String name)
	{
		return name == null ? "" : Text.removeTags(name).replace('\u00A0', ' ').trim();
	}

	/** Comparison form: the game treats spaces, underscores and dashes as the same character. */
	static String key(String name)
	{
		return clean(name).replace('_', ' ').replace('-', ' ').toLowerCase(Locale.ROOT);
	}

	static boolean same(String a, String b)
	{
		return key(a).equals(key(b));
	}
}
