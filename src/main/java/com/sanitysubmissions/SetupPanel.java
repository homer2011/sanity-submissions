package com.sanitysubmissions;

import java.awt.Color;
import java.awt.GridLayout;
import java.util.function.Predicate;
import javax.swing.JLabel;
import javax.swing.JPanel;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.loottracker.LootTrackerPlugin;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * At the top of the side panel: whether what the plugin needs is there. Green is fine, red does not
 * work without it, and yellow works but misses something. Hover over one to see what to do.
 */
class SetupPanel extends JPanel
{
	private final PluginManager plugins;
	private final SanitySubmissionsConfig config;

	SetupPanel(PluginManager plugins, SanitySubmissionsConfig config)
	{
		this.plugins = plugins;
		this.config = config;
		setLayout(new GridLayout(0, 2, 4, 2));
		setOpaque(false);
	}

	void update()
	{
		removeAll();
		show("Webhook", " missing", DiscordSender.webhook(config.webhookUrl()) != null, true, "Your submissions go to the clan's Discord.",
			"Nothing can be submitted. Copy the webhook link from the clan's pinned Discord message<br>to the settings of Sanity Submissions.");
		show("Loot Tracker", " off", hasLootTracker(plugins), config.trackDrops(), "Your drops are noticed.",
			"Your drops are not noticed. Turn on Loot Tracker in RuneLite's list of plugins.");
		show("Clan website", " off", config.updateList(), false, "Your points, submissions and the bingo come from sanityosrs.com.",
			"Without it you do not see your points, your submissions or the bingo.<br>Turn on \"Use the clan website\" in the settings of Sanity Submissions.");
		show("RuneProfile", " off", isOn(plugins, plugin -> "RuneProfile".equals(plugin.getName())), false,
			"The clan website can show your character, collection log and best times.",
			"Submitting works without it, but the clan website cannot show your character, collection log and best times.<br>Install it from RuneLite's Plugin Hub, or turn it on.");
		revalidate();
		repaint();
	}

	private void show(String name, String problem, boolean on, boolean needed, String why, String fix)
	{
		Color color = (on ? PastSubmission.Status.APPROVED : needed ? PastSubmission.Status.DENIED : PastSubmission.Status.REVIEW).color;
		// The word is for who cannot tell the colors apart
		JLabel label = new JLabel(name + (on ? "" : problem), HistoryPanel.dot(color), JLabel.LEADING);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(on ? ColorScheme.LIGHT_GRAY_COLOR : color);
		label.setToolTipText("<html>" + (on ? why : fix) + "</html>");
		add(label);
	}

	static boolean hasLootTracker(PluginManager plugins)
	{
		return isOn(plugins, plugin -> plugin instanceof LootTrackerPlugin);
	}

	private static boolean isOn(PluginManager plugins, Predicate<Plugin> which)
	{
		return plugins.getPlugins().stream().anyMatch(plugin -> which.test(plugin) && plugins.isPluginActive(plugin));
	}
}
