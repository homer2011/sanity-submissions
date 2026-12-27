package com.sanitysubmissions;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/**
 * Starts RuneLite with the plugin loaded: ./gradlew run. The ::sim commands are only added when asked
 * for, so that people testing with the zip from ./gradlew testerZip cannot send fake drops.
 */
public class SanitySubmissionsPluginTest
{
	public static void main(String[] args) throws Exception
	{
		if (Boolean.getBoolean("sanity.simulator"))
		{
			ExternalPluginManager.loadBuiltin(SanitySubmissionsPlugin.class, SimulatorPlugin.class);
		}
		else
		{
			ExternalPluginManager.loadBuiltin(SanitySubmissionsPlugin.class);
		}
		RuneLite.main(args);
	}
}
