package com.sanitysubmissions;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.clan.ClanMember;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.CommandExecuted;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.item.ItemPrice;
import net.runelite.http.api.loottracker.LootRecordType;

/**
 * Chat commands that fake drops and raid times, for trying the plugin without raiding. It is part
 * of the test code, so it is only in the client started by ./gradlew run and never published.
 *
 * <p>The fake events go straight to {@link SanitySubmissionsPlugin} and not to the rest of RuneLite,
 * which would otherwise save them as real personal bests and loot.
 */
@PluginDescriptor(
	name = "Sanity Simulator",
	description = "Fakes drops and raid times for Sanity Submissions: ::simdrop, ::simmate, ::simpet, ::simtime, ::simteam, ::simbingo",
	developerPlugin = true
)
public class SimulatorPlugin extends Plugin
{
	static final String OUTSIDER = "Test Rando";
	/** A purple partyhat, as the website makes it. */
	static final String PARTYHAT = "iVBORw0KGgoAAAANSUhEUgAAAA8AAAALCAYAAACgR9dcAAAAt0lEQVR4AZSOMQ7CMAxFnczcADFzBMTORTgEB+EEXIQRCbGxdq66"
		+ "dqrUrWmeW0epVCltlB/7x35xvMTlnAsxpL3Vexrr8yBEaGLJv45f7dfJQMhAcmT+3f2wCgCqiUeCmRZ92nhkIIUcxCcYQzMRASFy"
		+ "lIP//sOVLGBuABB5ST6E4E7V9MYWiKnP9iFwE1UaMdcB51TDLliJ7FCYL/D12+GSlZapTbUvU1WYxB64N1dZExCij340AgAA//9x"
		+ "wjG0AAAABklEQVQDAOvXaSnJV8ZgAAAAAElFTkSuQmCC";

	@Inject
	private Client client;
	@Inject
	private ItemManager itemManager;
	@Inject
	private ChatMessageManager chatMessageManager;
	@Inject
	private PluginManager pluginManager;

	private final Random random = new Random();
	/** Teammates chosen with ::simteam. Empty means one clanmate, plus an outsider for drops. */
	private List<String> chosenTeam = Collections.emptyList();
	private int bingoTiles;

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		String text = String.join(" ", event.getArguments()).trim();
		String command = event.getCommand().toLowerCase(Locale.ROOT);
		if (!List.of("simdrop", "simmate", "simpet", "simtime", "simteam", "simbingo").contains(command))
		{
			return;
		}
		SanitySubmissionsPlugin plugin = (SanitySubmissionsPlugin) pluginManager.getPlugins().stream()
			.filter(p -> p instanceof SanitySubmissionsPlugin).findFirst().orElse(null);
		if (plugin == null || client.getLocalPlayer() == null)
		{
			say("Log in first.");
			return;
		}
		switch (command)
		{
			case "simdrop":
				ownDrop(plugin, text.isEmpty() ? "Scythe of vitur (uncharged)" : text);
				break;
			case "simmate":
				teammateDrop(plugin, text.isEmpty() ? "Avernic defender hilt" : text);
				break;
			case "simpet":
				pet(plugin, text.isEmpty() ? "Lil' zik" : text);
				break;
			case "simtime":
				time(plugin, text.toLowerCase(Locale.ROOT));
				break;
			case "simbingo":
				bingo(plugin, text.equals("off"));
				break;
			default:
				chosenTeam = List.of(text.split(",")).stream()
					.map(Names::clean).filter(name -> !name.isEmpty()).collect(Collectors.toList());
				say(chosenTeam.isEmpty() ? "Using the standard test team again."
					: "Your test team is now you, " + String.join(", ", chosenTeam) + ".");
		}
	}

	private void ownDrop(SanitySubmissionsPlugin plugin, String name)
	{
		ItemPrice item = itemManager.search(name).stream()
			.filter(i -> DropCatalog.key(i.getName()).equals(DropCatalog.key(name))).findFirst().orElse(null);
		if (item == null)
		{
			say("No tradeable item is called \"" + name + "\". Use the full name, or ::simpet for a pet.");
			return;
		}
		enterRaid(plugin, Raid.TOB, team(true));
		say("You open the chest: " + item.getName() + ".");
		plugin.onLootReceived(new LootReceived(Raid.TOB.getGameName(), -1, LootRecordType.EVENT,
			List.of(new ItemStack(item.getId(), 1)), 1, null));
	}

	private void teammateDrop(SanitySubmissionsPlugin plugin, String item)
	{
		List<String> team = team(true);
		String clanmate = team.stream().filter(this::isClanMember).findFirst().orElse(null);
		if (clanmate == null)
		{
			say("This needs a clanmate on the team. Choose one with ::simteam Their name");
			return;
		}
		enterRaid(plugin, Raid.TOB, team);
		String message = clanmate + " found something special: " + item;
		say(message + " (repeats within 5 minutes are skipped, as in a real raid)");
		game(plugin, message);
	}

	private void pet(SanitySubmissionsPlugin plugin, String name)
	{
		enterRaid(plugin, Raid.TOB, team(true));
		say("You get a pet: " + name + ". It shows up after a few seconds. (repeats within 5 minutes are skipped)");
		game(plugin, "You have a funny feeling like you're being followed.");
		game(plugin, "New item added to your collection log: " + name);
	}

	/** Everyone in the clan is on a team, both teams finish a tile, and someone of each says something. */
	private void bingo(SanitySubmissionsPlugin plugin, boolean stop)
	{
		if (stop)
		{
			plugin.onTeams(null);
			say("The pretend bingo is over.");
			return;
		}
		BingoTeams.Team own = bingoTeam(-1, "Test Team");
		BingoTeams.Team rivals = bingoTeam(-2, "Test Rivals");
		rivals.icon = PARTYHAT;
		rivals.picture = ClanWebsite.readIcon(PARTYHAT);
		own.names.add(client.getLocalPlayer().getName());
		ClanSettings clan = client.getClanSettings();
		if (clan != null)
		{
			for (ClanMember member : clan.getMembers())
			{
				if (!own.has(member.getName()))
				{
					(own.names.size() > rivals.names.size() ? rivals : own).names.add(member.getName());
				}
			}
		}
		rivals.names.add(OUTSIDER);
		BingoTeams teams = new BingoTeams();
		teams.tileCount = 25;
		teams.teams = List.of(own, rivals);
		bingoTiles = bingoTiles % teams.tileCount + 1;
		say("You are on Test Team. Your team has a flag and the rivals a partyhat, in the clan chat, in the clan's member list and above heads. Stop with ::simbingo off");
		plugin.onTeams(teams);
		plugin.onTileDone(teams, rivals, bingoTile("Zulrah"), bingoTiles, 0);
		plugin.onTileDone(teams, own, bingoTile("Chambers of Xeric"), bingoTiles, bingoTiles % 3 == 0 ? bingoTiles / 3 : 0);
		clanChat(client.getLocalPlayer().getName(), "This is a pretend message. My team has a flag.");
		clanChat(OUTSIDER, "This is a pretend message. My team has a partyhat.");
	}

	/** Only on your own screen. Other plugins don't hear of it, because some pass the clan chat on to Discord. */
	private void clanChat(String name, String message)
	{
		ClanSettings clan = client.getClanSettings();
		client.addChatMessage(ChatMessageType.CLAN_CHAT, name, message, clan == null ? "Clan" : clan.getName(), false);
	}

	private static BingoTeams.Team bingoTeam(int id, String name)
	{
		BingoTeams.Team team = new BingoTeams.Team();
		team.id = id;
		team.name = name;
		team.names = new ArrayList<>();
		team.done = List.of();
		return team;
	}

	private static BingoTeams.Tile bingoTile(String name)
	{
		BingoTeams.Tile tile = new BingoTeams.Tile();
		tile.name = name;
		return tile;
	}

	private void time(SanitySubmissionsPlugin plugin, String raidName)
	{
		List<String> team = team(false);
		// A new time every try, because the bot refuses the same team and time twice
		String time = String.format("%d:%02d.%d0", 15 + random.nextInt(10), random.nextInt(60), random.nextInt(5) * 2);
		String longer = "59:59.00";
		String pb = " (new personal best)";
		switch (raidName)
		{
			case "":
			case "tob":
				enterRaid(plugin, Raid.TOB, team);
				say("You finish the Theatre of Blood. Challenge time " + time + ", total time " + longer + ".");
				game(plugin, "Theatre of Blood completion time: " + time + pb);
				game(plugin, "Theatre of Blood total completion time: " + longer);
				game(plugin, "Your completed Theatre of Blood count is: 73.");
				break;
			case "toa":
				enterRaid(plugin, Raid.TOA, team);
				say("You finish the Tombs of Amascut. Challenge time 10:00.00, total time " + time + ".");
				game(plugin, "Tombs of Amascut challenge completion time: 10:00.00");
				game(plugin, "Tombs of Amascut total completion time: " + time + pb);
				game(plugin, "Your completed Tombs of Amascut count is: 73.");
				break;
			case "cox":
				enterRaid(plugin, Raid.COX, team);
				say("You finish the Chambers of Xeric in " + time + ".");
				game(plugin, "Congratulations - your raid is complete!<br>Team size: "
					+ (team.isEmpty() ? "Solo" : team.size() + 1 + " players") + " Duration: " + time + pb);
				game(plugin, "Your completed Chambers of Xeric count is: 73.");
				break;
			case "tfa":
				enterRaid(plugin, Raid.TFA, team);
				say("You finish the Fractured Archive in " + time + ".");
				game(plugin, "The Fractured Archive: Total completion time: " + time + pb);
				game(plugin, "Your completed Fractured Archive count is: 73.");
				break;
			default:
				say("Use ::simtime tob, toa, cox or tfa.");
				return;
		}
		if (!team.stream().allMatch(this::isClanMember))
		{
			say("Someone on the test team is not in your clan, so the time is not offered.");
		}
	}

	/** Everyone except the player. */
	private List<String> team(boolean withOutsider)
	{
		if (!chosenTeam.isEmpty())
		{
			return chosenTeam;
		}
		List<String> team = new ArrayList<>();
		ClanSettings clan = client.getClanSettings();
		if (clan != null)
		{
			clan.getMembers().stream().map(ClanMember::getName).map(Names::clean)
				.filter(name -> !name.isEmpty() && !Names.same(name, client.getLocalPlayer().getName()))
				.findFirst().ifPresent(team::add);
		}
		if (withOutsider)
		{
			team.add(OUTSIDER);
		}
		return team;
	}

	private boolean isClanMember(String name)
	{
		ClanSettings clan = client.getClanSettings();
		return clan != null && clan.findMember(name) != null;
	}

	/** Leaves the party tracker as if it had just read these names inside the raid. */
	private void enterRaid(SanitySubmissionsPlugin plugin, Raid raid, Collection<String> team)
	{
		PartyTracker party = (PartyTracker) get(plugin, "party");
		party.reset();
		@SuppressWarnings("unchecked")
		Map<String, String> seen = (Map<String, String>) get(party, "seenInRaid");
		team.forEach(name -> seen.put(Names.key(name), name));
		set(party, "raid", raid);
		set(party, "lastRaidTick", client.getTickCount());
	}

	private static Object get(Object from, String field)
	{
		try
		{
			return field(from, field).get(from);
		}
		catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException(e);
		}
	}

	private static void set(Object on, String field, Object value)
	{
		try
		{
			field(on, field).set(on, value);
		}
		catch (ReflectiveOperationException e)
		{
			throw new IllegalStateException(e);
		}
	}

	private static Field field(Object of, String name) throws NoSuchFieldException
	{
		Field field = of.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static void game(SanitySubmissionsPlugin plugin, String message)
	{
		plugin.onChatMessage(new ChatMessage(null, ChatMessageType.GAMEMESSAGE, "", message, null, 0));
	}

	private void say(String text)
	{
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage("[Simulator] " + text)
			.build());
	}
}
