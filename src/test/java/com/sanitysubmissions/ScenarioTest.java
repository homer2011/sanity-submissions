package com.sanitysubmissions;

import com.google.common.util.concurrent.MoreExecutors;
import com.google.gson.JsonObject;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicHTML;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HeadIcon;
import net.runelite.api.IndexedSprite;
import net.runelite.api.IterableHashTable;
import net.runelite.api.MessageNode;
import net.runelite.api.Point;
import net.runelite.api.ScriptID;
import net.runelite.api.SkullIcon;
import net.runelite.api.SpritePixels;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.ItemComposition;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.clan.ClanMember;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ResizeableChanged;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetModalMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.plugins.loottracker.LootTrackerPlugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.NavigationButton;
import net.runelite.http.api.item.ItemPrice;
import net.runelite.http.api.loottracker.LootRecordType;
import okhttp3.Dispatcher;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mockito;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Runs whole situations through the real plugin, with the game client faked. */
public class ScenarioTest
{
	private static final int SCYTHE = 22486;
	private static final int BONES = 526;
	private static final int CUDGEL = 23528;
	private static final int LIL_ZIK = 22473;
	/** The chat icons before it are the game's and other plugins'. */
	private static final int FIRST_TEAM_ICON = 40;

	private final Client client = mock(Client.class);
	private final ClientToolbar toolbar = mock(ClientToolbar.class);
	private final ItemManager items = mock(ItemManager.class);
	private final DiscordSender sender = mock(DiscordSender.class);
	private final ChatMessageManager chat = mock(ChatMessageManager.class);
	private final PluginManager plugins = mock(PluginManager.class);
	private final LootTrackerPlugin lootTracker = mock(LootTrackerPlugin.class);
	private final DrawManager drawManager = mock(DrawManager.class);
	private final PartyService partyService = mock(PartyService.class);
	private final OverlayManager overlays = mock(OverlayManager.class);
	/** Path to the JSON the clan's website returns. Anything else is a 404. */
	private final Map<String, String> website = new HashMap<>();
	private final Map<String, String> savedSettings = new HashMap<>();
	private final List<String> requested = new ArrayList<>();
	private final Set<String> userAgents = new HashSet<>();
	private final WorldView world = mock(WorldView.class);
	private final SanitySubmissionsConfig config = mock(SanitySubmissionsConfig.class, Mockito.CALLS_REAL_METHODS);
	private final Map<Integer, Integer> varbits = new HashMap<>();
	private final Map<Integer, String> names = new HashMap<>();
	private final Map<Integer, Integer> varps = new HashMap<>();
	private final Map<Integer, SpritePixels> spriteOverrides = new HashMap<>();
	private final ChatIconManager chatIcons = mock(ChatIconManager.class);
	private final SpriteManager sprites = mock(SpriteManager.class);
	private Set<String> clan = Set.of("Me", "Clannie");
	private int tick = 1000;
	private Injector injector;
	private SanitySubmissionsPlugin plugin;
	private SubmissionPanel panel;

	@Before
	public void before() throws Exception
	{
		when(plugins.getPlugins()).thenReturn(List.of(lootTracker));
		when(plugins.isPluginActive(lootTracker)).thenReturn(true);
		when(client.getTickCount()).thenAnswer(i -> tick);
		when(client.getVarbitValue(anyInt())).thenAnswer(i -> varbits.getOrDefault(i.<Integer>getArgument(0), 0));
		when(client.getVarcStrValue(anyInt())).thenAnswer(i -> names.getOrDefault(i.<Integer>getArgument(0), ""));
		when(client.getVarpValue(anyInt())).thenAnswer(i -> varps.getOrDefault(i.<Integer>getArgument(0), 0));
		when(client.getSpriteOverrides()).thenReturn(spriteOverrides);
		when(client.createSpritePixels(any(), anyInt(), anyInt())).thenAnswer(i -> mock(SpritePixels.class));
		IndexedSprite[] modIcons = new IndexedSprite[FIRST_TEAM_ICON + 3];
		Arrays.setAll(modIcons, i -> mock(IndexedSprite.class));
		when(client.getModIcons()).thenReturn(modIcons);
		when(chatIcons.registerChatIcon(any())).thenReturn(0, 1, 2);
		when(chatIcons.chatIconIndex(anyInt())).thenAnswer(i -> FIRST_TEAM_ICON + i.<Integer>getArgument(0));
		when(sprites.getSprite(anyInt(), anyInt())).thenReturn(new BufferedImage(9, 9, BufferedImage.TYPE_INT_ARGB));
		when(client.getWorldType()).thenReturn(EnumSet.noneOf(net.runelite.api.WorldType.class));
		when(client.getTopLevelWorldView()).thenReturn(world);
		players();
		Player me = player("Me", null);
		when(client.getLocalPlayer()).thenReturn(me);
		ClanSettings settings = mock(ClanSettings.class);
		when(settings.findMember(anyString())).thenAnswer(
			i -> clan.contains(i.<String>getArgument(0)) ? mock(ClanMember.class) : null);
		when(client.getClanSettings()).thenReturn(settings);

		when(items.canonicalize(anyInt())).thenAnswer(i -> i.getArgument(0));
		item(SCYTHE, "Scythe of vitur (uncharged)", 900_000_000L);
		item(BONES, "Bones", 100L);
		when(items.search(anyString())).thenReturn(Collections.emptyList());

		ClientThread clientThread = mock(ClientThread.class);
		doAnswer(i ->
		{
			i.<Runnable>getArgument(0).run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));
		doAnswer(i ->
		{
			i.<Runnable>getArgument(0).run();
			return null;
		}).when(clientThread).invokeLater(any(Runnable.class));
		ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
		doAnswer(i ->
		{
			i.<Runnable>getArgument(0).run();
			return null;
		}).when(executor).execute(any());
		doAnswer(i ->
		{
			i.<Consumer<Image>>getArgument(0).accept(new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_ARGB));
			return null;
		}).when(drawManager).requestNextFrameListener(any());

		ConfigManager configManager = mock(ConfigManager.class);
		when(configManager.getConfiguration(anyString(), anyString())).thenAnswer(i -> savedSettings.get(i.<String>getArgument(1)));
		doAnswer(i -> savedSettings.put(i.getArgument(1), i.getArgument(2)))
			.when(configManager).setConfiguration(anyString(), anyString(), anyString());

		injector = Guice.createInjector(binder ->
		{
			binder.bind(ConfigManager.class).toInstance(configManager);
			binder.bind(Client.class).toInstance(client);
			binder.bind(ClientThread.class).toInstance(clientThread);
			binder.bind(ClientToolbar.class).toInstance(toolbar);
			binder.bind(ChatMessageManager.class).toInstance(chat);
			binder.bind(PluginManager.class).toInstance(plugins);
			binder.bind(DrawManager.class).toInstance(drawManager);
			binder.bind(ItemManager.class).toInstance(items);
			binder.bind(ScheduledExecutorService.class).toInstance(executor);
			binder.bind(OkHttpClient.class).toInstance(websiteClient());
			binder.bind(PartyService.class).toInstance(partyService);
			binder.bind(SanitySubmissionsConfig.class).toInstance(config);
			binder.bind(DiscordSender.class).toInstance(sender);
			binder.bind(OverlayManager.class).toInstance(overlays);
			binder.bind(ChatIconManager.class).toInstance(chatIcons);
			binder.bind(SpriteManager.class).toInstance(sprites);
		});
		plugin = injector.getInstance(SanitySubmissionsPlugin.class);

		SwingUtilities.invokeAndWait(plugin::startUp);
		ArgumentCaptor<NavigationButton> button = ArgumentCaptor.forClass(NavigationButton.class);
		verify(toolbar).addNavigation(button.capture());
		panel = (SubmissionPanel) button.getValue().getPanel();
	}

	@After
	public void after()
	{
		plugin.shutDown();
		if (window != null)
		{
			window.dispose();
		}
	}

	private void item(int id, String name, long price)
	{
		ItemComposition composition = mock(ItemComposition.class);
		when(composition.getName()).thenReturn(name);
		when(items.getItemComposition(id)).thenReturn(composition);
		when(items.getItemPrice(id)).thenReturn(price);
	}

	private static Player player(String name, NPC target)
	{
		Player player = mock(Player.class);
		when(player.getName()).thenReturn(name);
		when(player.getInteracting()).thenReturn(target);
		return player;
	}

	@SuppressWarnings("unchecked")
	private void players(Player... nearby)
	{
		IndexedObjectSet<Player> set = mock(IndexedObjectSet.class);
		when(set.iterator()).thenAnswer(i -> List.of(nearby).iterator());
		Mockito.<IndexedObjectSet<? extends Player>>when(world.players()).thenReturn(set);
	}

	private void theatre(String... party)
	{
		varbits.put(VarbitID.TOB_CLIENT_PARTYSTATUS, 2);
		for (int i = 0; i < 5; i++)
		{
			varbits.put(VarbitID.TOB_CLIENT_P0 + i, i < party.length ? 27 : 0);
			// A name left over from an earlier, larger party must not count
			names.put(VarClientID.TOB_CLIENT_NAME0 + i, i < party.length ? party[i] : "Old Mate");
		}
	}

	private void ticks(int count)
	{
		for (int i = 0; i < count; i++)
		{
			tick++;
			plugin.onGameTick(new GameTick());
		}
	}

	private void chat(ChatMessageType type, String message)
	{
		plugin.onChatMessage(new ChatMessage(null, type, "", message, null, 0));
	}

	private void varp(int id, int value)
	{
		varps.put(id, value);
		VarbitChanged changed = new VarbitChanged();
		changed.setVarpId(id);
		changed.setValue(value);
		plugin.onVarbitChanged(changed);
	}

	private void finishTheatre()
	{
		ticks(10);
		chat(ChatMessageType.GAMEMESSAGE, "Theatre of Blood completion time: <col=ff0000>12:45.60</col>. Personal best: 12:00.00");
		chat(ChatMessageType.GAMEMESSAGE, "Your completed Theatre of Blood count is: <col=ff0000>73</col>.");
		ticks(2);
	}

	private void loot(String source, int... ids)
	{
		List<ItemStack> stacks = new java.util.ArrayList<>();
		for (int id : ids)
		{
			stacks.add(new ItemStack(id, 1));
		}
		plugin.onLootReceived(new LootReceived(source, -1,
			Raid.in(source) == null ? LootRecordType.NPC : LootRecordType.EVENT, stacks, 1, null));
		ticks(2);
	}

	private Submission newest() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> { });
		return panel.newest();
	}

	@Test
	public void dropWithTwoClanniesAndThreeOthers() throws Exception
	{
		theatre("Me", "Clannie", "Rando A", "Rando B", "Rando C");
		finishTheatre();
		assertNull("a time with non-members is not offered", newest());

		// Everyone leaves before the chest is opened
		theatre("Me");
		loot("Theatre of Blood", BONES, SCYTHE);

		Submission drop = newest();
		assertEquals("Scythe of vitur (uncharged)", drop.getItem());
		assertEquals("the pinned value beats a lower GE price", 1000, drop.getValue());
		assertEquals(2, drop.clannies());
		assertEquals(3, drop.nonClannies());
		assertTrue(hasText(panel, "Who was there: 2 clan + 3 non-clan"));
		assertNull(drop.problem());
		verify(toolbar).openPanel(any());
		assertTrue(submitButton(panel).isEnabled());

		JsonObject data = DiscordSender.data(drop, "Me");
		assertEquals("drop", data.get("type").getAsString());
		assertEquals(5, data.getAsJsonArray("members").size());
		render("drop");
	}

	@Test
	public void clannieGotTheDrop() throws Exception
	{
		theatre("Me", "Clannie", "Rando A");
		finishTheatre();
		chat(ChatMessageType.GAMEMESSAGE, "Rando A found something special: Avernic defender hilt");
		assertNull("a non-member's drop is ignored", newest());

		chat(ChatMessageType.GAMEMESSAGE, "Clannie found something special: Avernic defender hilt");
		chat(ChatMessageType.CLAN_MESSAGE, "Clannie received special loot from a raid: Avernic defender hilt.");
		ticks(1);
		Submission drop = newest();
		assertEquals("Clannie", drop.getRecipient());
		assertEquals(60, drop.getValue());
		assertEquals(1, drop.nonClannies());
		SwingUtilities.invokeAndWait(() -> panel.remove(drop));
		assertNull("the clan broadcast is the same drop", newest());
		verify(toolbar, never()).openPanel(any());
	}

	@Test
	public void teamTimeIsSentByCommand() throws Exception
	{
		when(config.webhookUrl()).thenReturn("https://discord.com/api/webhooks/1/abc");
		clan = Set.of("Me", "Clannie", "Third");
		theatre("Me", "Clannie", "Third");
		finishTheatre();
		Submission time = newest();
		assertEquals("Theatre of Blood", time.getSource());
		assertEquals("12:45.60", time.getTime());
		assertEquals(3, time.scale());
		assertTrue(submitButton(panel).isEnabled());
		render("time");

		plugin.onCommandExecuted(new CommandExecuted("submit", new String[0]));
		newest();
		newest();
		ArgumentCaptor<Consumer<String>> done = ArgumentCaptor.forClass(Consumer.class);
		verify(sender).send(any(), eq(time), eq("Me"), done.capture());
		done.getValue().accept("Discord is busy.");
		assertNotNull("a failed send stays in the list", newest());
		assertFalse(panel.isSending(time));
		done.getValue().accept(null);
		assertNull(newest());
	}

	@Test
	public void soloTimesOnlyWhenNewPersonalBest() throws Exception
	{
		chat(ChatMessageType.GAMEMESSAGE, "Your TzTok-Jad kill count is: <col=ff0000>2</col>.");
		chat(ChatMessageType.GAMEMESSAGE, "Fight duration: <col=ff0000>20:06</col>. Personal best: 19:19.");
		assertNull(newest());
		chat(ChatMessageType.GAMEMESSAGE, "Your TzTok-Jad kill count is: <col=ff0000>3</col>.");
		chat(ChatMessageType.GAMEMESSAGE, "Fight duration: <col=ff0000>19:06</col> (new personal best).");
		assertEquals("19:06.00", newest().getTime());
	}

	@Test
	public void bossOutsideRaidTicksOnlyClannies() throws Exception
	{
		NPC corp = mock(NPC.class);
		when(corp.getName()).thenReturn("Corporeal Beast");
		NPC banker = mock(NPC.class);
		when(banker.getName()).thenReturn("Banker");
		players(player("Me", corp), player("Clannie", corp), player("Rando A", corp), player("Rando B", banker));
		ticks(10);
		loot("Corporeal Beast", SCYTHE);
		Submission drop = newest();
		assertEquals("the player at the bank was not there", 3, drop.getTeam().size());
		assertEquals("Me, Clannie", drop.teamNames());
	}

	@Test
	public void petIsOneDropNamedByTheCollectionLog() throws Exception
	{
		theatre("Me", "Clannie");
		finishTheatre();
		Submission time = newest();
		chat(ChatMessageType.GAMEMESSAGE, "<col=ef1020>You have a funny feeling like you're being followed.</col>");
		chat(ChatMessageType.GAMEMESSAGE, "New item added to your collection log: <col=ef1020>Lil' zik</col>");
		ticks(12);
		Submission pet = newest();
		assertEquals("Lil' Zik", pet.getItem());
		assertEquals(50, pet.getValue());
		SwingUtilities.invokeAndWait(() -> panel.remove(pet));
		assertEquals("nothing else was added", time, newest());
	}

	@Test
	public void unnamedPetAsksForItsName() throws Exception
	{
		chat(ChatMessageType.GAMEMESSAGE, "You have a funny feeling like you would have been followed...");
		ticks(8);
		assertEquals("Fill in the item name", newest().problem());
	}

	@Test
	public void newLogItemsAreSeenWithoutTheChat() throws Exception
	{
		item(LIL_ZIK, "Lil' zik", 0);
		varp(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, 0);
		ticks(1);
		varp(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, SCYTHE);
		ticks(8);
		assertNull("the login only tells what was the newest already", newest());

		chat(ChatMessageType.GAMEMESSAGE, "You have a funny feeling like you're being followed.");
		varp(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, LIL_ZIK);
		ticks(8);
		Submission pet = newest();
		assertEquals("Lil' Zik", pet.getItem());
		SwingUtilities.invokeAndWait(() -> panel.remove(pet));
		assertNull("one drop for one pet", newest());

		// The chat and the log both report it
		chat(ChatMessageType.GAMEMESSAGE, "New item added to your collection log: Scythe of vitur");
		varp(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, SCYTHE);
		ticks(8);
		Submission scythe = newest();
		assertTrue(scythe.getItem().startsWith("Scythe of vitur"));
		SwingUtilities.invokeAndWait(() -> panel.remove(scythe));
		assertNull(newest());

		varp(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, BONES);
		ticks(8);
		assertNull("not on the clan's list", newest());
	}

	@Test
	public void turnedOnWhilePlayingTheNextLogItemIsNew() throws Exception
	{
		varps.put(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, BONES);
		ticks(1);
		varp(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, SCYTHE);
		ticks(8);
		assertTrue(newest().getItem().startsWith("Scythe of vitur"));
		Submission scythe = newest();
		SwingUtilities.invokeAndWait(() -> panel.remove(scythe));

		GameStateChanged hop = new GameStateChanged();
		hop.setGameState(GameState.HOPPING);
		plugin.onGameStateChanged(hop);
		varp(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, 0);
		varp(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0, SCYTHE);
		ticks(8);
		assertNull("hopping worlds is not a new item", newest());
	}

	@Test
	public void killCountGoesWithTheOwnDrop() throws Exception
	{
		varps.put(VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD, 40);
		varps.put(VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD_HARD, 11);
		theatre("Me", "Clannie");
		finishTheatre();
		varp(VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD_HARD, 12);
		loot("Theatre of Blood", SCYTHE);
		assertEquals("the mode that was just finished",
			new KillCounts.KillCount("Theatre of Blood (Hard Mode)", 12), newest().getKillCount());
		assertTrue(hasText(panel, "Theatre of Blood, KC 12"));
		JsonObject sent = DiscordSender.data(newest(), "Me").getAsJsonObject("killCount");
		assertEquals("{\"name\":\"Theatre of Blood (Hard Mode)\",\"count\":12}", sent.toString());
	}

	@Test
	public void killCountOfABossWithOneCounterOrAnotherName()
	{
		KillCounts kills = injector.getInstance(KillCounts.class);
		varps.put(VarPlayerID.TOTAL_LEVIATHAN_KILLS, 5);
		varps.put(VarPlayerID.TOTAL_NEX_KILLS, 300);
		varps.put(VarPlayerID.TOTAL_SOL_KILLS, 7);
		ticks(1);
		assertEquals(300, kills.of("Nex", tick).getCount());
		assertNull("awakened or not?", kills.of("The Leviathan", tick));
		assertNull(kills.of("Fortis Colosseum", tick));
		assertNull("never killed", kills.of("Zulrah", tick));

		varp(VarPlayerID.TOTAL_SOL_KILLS, 8);
		assertEquals("Sol Heredit", kills.of("Fortis Colosseum", tick + 1).getName());
		assertNull("that was a while ago", kills.of("Man", tick + 10));
		varp(VarPlayerID.TOTAL_LEVIATHAN_AWAKENED_KILLS, 1);
		assertEquals("Leviathan (Awakened)", kills.of("The Leviathan", tick).getName());
	}

	@Test
	public void killCountOfSomeoneElseIsNotKnown() throws Exception
	{
		varps.put(VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD, 40);
		theatre("Me", "Clannie");
		finishTheatre();
		varp(VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD, 41);
		loot("Theatre of Blood", BONES);
		chat(ChatMessageType.FRIENDSCHATNOTIFICATION, "Clannie found something special: Scythe of vitur (uncharged)");
		ticks(12);
		if (newest() != null && newest().getType() == Submission.Type.DROP)
		{
			assertNull(newest().getKillCount());
			assertFalse(DiscordSender.data(newest(), "Me").has("killCount"));
		}
	}

	@Test
	public void staffHearHowEveryoneWasSeen() throws Exception
	{
		NPC man = mock(NPC.class);
		when(man.getName()).thenReturn("Man");
		players(player("Me", man), player("Rando A", man), player("Clannie", null), player("Rando B", null));
		ticks(10);
		loot("Man", SCYTHE);
		Submission drop = newest();
		drop.getTeam().add(new Teammate("Typed", false, Teammate.Seen.ADDED, true));
		JsonObject sent = DiscordSender.data(drop, "Me");
		assertEquals("only names that are in the list on the screen",
			"{\"fight\":[\"Me\",\"Rando A\"],\"nearby\":[\"Clannie\"]}", sent.getAsJsonObject("seen").toString());
		assertTrue(sent.toString(), sent.toString().contains("Typed"));

		for (int i = 0; i < 30; i++)
		{
			drop.getTeam().add(new Teammate("Extra " + i, false, Teammate.Seen.FIGHT, false));
		}
		JsonObject seen = DiscordSender.data(drop, "Me").getAsJsonObject("seen");
		// Rando A and Clannie are not ticked either
		assertEquals("Me and 20 others", 21, seen.getAsJsonArray("fight").size() + seen.getAsJsonArray("nearby").size());
		assertEquals(12, seen.get("more").getAsInt());
	}

	@Test
	public void questSpeedrunningWorldsDoNotCount() throws Exception
	{
		when(client.getWorldType()).thenReturn(EnumSet.of(net.runelite.api.WorldType.QUEST_SPEEDRUNNING));
		loot("Man", SCYTHE);
		assertNull(newest());
	}

	@Test
	public void warnsOnceWhenLootTrackerIsOff()
	{
		ticks(1);
		verify(chat, never()).queue(any());
		plugin.shutDown();
		when(plugins.isPluginActive(lootTracker)).thenReturn(false);
		ticks(3);
		verify(chat).queue(any());
	}

	@Test
	public void screenshotWaitsForTheChatLine() throws Exception
	{
		theatre("Me", "Clannie");
		ticks(1);
		chat(ChatMessageType.GAMEMESSAGE, "Clannie found something special: Avernic defender hilt");
		ticks(1);
		assertNull(newest().getScreenshot());
		assertFalse(submitButton(panel).isEnabled());
		ticks(1);
		assertNotNull(newest().getScreenshot());
		newest();
		assertTrue(submitButton(panel).isEnabled());
	}

	@Test
	public void screenshotCanBeRetaken() throws Exception
	{
		loot("Corporeal Beast", SCYTHE);
		Submission drop = newest();
		Screenshot first = drop.getScreenshot();
		assertNotNull(first);

		// The new frame only arrives after the click, so hold it back
		List<Consumer<Image>> waiting = new java.util.ArrayList<>();
		doAnswer(i ->
		{
			waiting.add(i.getArgument(0));
			return null;
		}).when(drawManager).requestNextFrameListener(any());
		JButton retake = button(panel, "Retake screenshot");
		SwingUtilities.invokeAndWait(retake::doClick);
		assertFalse("the old picture cannot be sent", submitButton(panel).isEnabled());
		assertFalse("one retake at a time", retake.isEnabled());

		waiting.get(0).accept(new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB));
		newest();
		assertNotNull(drop.getScreenshot());
		assertTrue(first != drop.getScreenshot());
		assertTrue(submitButton(panel).isEnabled());
		assertTrue(retake.isEnabled());

		SwingUtilities.invokeAndWait(() -> panel.setSending(drop, true, null));
		assertFalse("not while it is being sent", retake.isEnabled());
	}

	/** Answers from {@link #website}, on the calling thread. */
	private OkHttpClient websiteClient()
	{
		return new OkHttpClient.Builder()
			.dispatcher(new Dispatcher(MoreExecutors.newDirectExecutorService()))
			.addInterceptor(chain ->
			{
				requested.add(chain.request().url().toString());
				userAgents.add(String.valueOf(chain.request().header("User-Agent")));
				String body = website.get(chain.request().url().encodedPath());
				return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
					.code(body == null ? 404 : 200).message("")
					.body(ResponseBody.create(MediaType.parse("application/json"), body == null ? "" : body))
					.build();
			})
			.build();
	}

	private static PartyMember partyMember(String name, boolean loggedIn)
	{
		PartyMember member = mock(PartyMember.class);
		when(member.getDisplayName()).thenReturn(name);
		when(member.isLoggedIn()).thenReturn(loggedIn);
		return member;
	}

	private void useWebsite()
	{
		website.put("/api/users", "[{\"displayName\":\"C\",\"mainRSN\":\"Clannie\",\"altRSN\":\"im_shaking\",\"points\":5},"
			+ "{\"displayName\":\"D\",\"mainRSN\":null,\"altRSN\":null,\"alt2RSN\":\"second alt\"}]");
		website(true);
	}

	private void website(boolean on)
	{
		when(config.updateList()).thenReturn(on);
		ConfigChanged changed = new ConfigChanged();
		changed.setGroup("sanitysubmissions");
		changed.setKey("updateList");
		plugin.onConfigChanged(changed);
	}

	@Test
	public void partyIsOfferedWhenItDiffersFromWhoWasFighting() throws Exception
	{
		NPC man = mock(NPC.class);
		when(man.getName()).thenReturn("Man");
		// Clannie stands next to me without fighting, a stranger walks by
		players(player("Me", man), player("Clannie", null), player("Rando A", null));
		List<PartyMember> members = List.of(partyMember("Me", true), partyMember("Clannie", true),
			partyMember("im shaking", true), partyMember("Offline", false));
		when(partyService.getMembers()).thenReturn(members);
		ticks(10);
		loot("Man", SCYTHE);

		Submission drop = newest();
		assertEquals("only I was fighting", "Me", drop.teamNames());
		assertEquals("Clannie can be ticked, strangers are left out",
			List.of(new Teammate("Me", true, Teammate.Seen.FIGHT, true), new Teammate("Clannie", true, Teammate.Seen.NEARBY, false)), drop.getTeam());
		render("choice");

		JToggleButton party = toggle(panel, "Party (3)");
		SwingUtilities.invokeAndWait(party::doClick);
		render("party");
		assertEquals("Me, Clannie, im shaking", drop.teamNames());
		assertEquals(1, drop.nonClannies());
		assertTrue("says why a registered alt is not recognised", hasText(panel, "Use the clan website"));
		assertTrue(hasText(panel, "Who was there: 2 clan + 1 non-clan"));
		assertEquals(3, DiscordSender.data(drop, "Me").getAsJsonArray("members").size());
		SwingUtilities.invokeAndWait(party::doClick);
		assertEquals("a second click changes nothing", 3, drop.teamSize());
		SwingUtilities.invokeAndWait(toggle(panel, "Nearby (1)")::doClick);
		assertEquals("Me", drop.teamNames());
	}

	@Test
	public void noQuestionWhenThePartyIsTheSame() throws Exception
	{
		NPC corp = mock(NPC.class);
		when(corp.getName()).thenReturn("Corporeal Beast");
		players(player("Me", corp), player("Clannie", corp));
		List<PartyMember> members = List.of(partyMember("Me", true), partyMember("Clannie", true));
		when(partyService.getMembers()).thenReturn(members);
		ticks(10);
		loot("Corporeal Beast", SCYTHE);
		assertNull(newest().getOtherTeam());
		assertFalse(hasText(panel, "Party ("));
	}

	@Test
	public void theRaidPartyIsNeverQuestioned() throws Exception
	{
		List<PartyMember> members = List.of(partyMember("Me", true), partyMember("Someone Else", true));
		when(partyService.getMembers()).thenReturn(members);
		theatre("Me", "Clannie");
		finishTheatre();
		loot("Theatre of Blood", SCYTHE);
		assertNull(newest().getOtherTeam());
		assertEquals("Me, Clannie", newest().teamNames());
	}

	@Test
	public void registeredAltsAreClanMembers() throws Exception
	{
		theatre("Me", "im shaking");
		finishTheatre();
		assertNull("unknown without the website", newest());

		useWebsite();
		ticks(200);
		finishTheatre();
		assertEquals("Me, im shaking", newest().teamNames());
		assertEquals(0, newest().nonClannies());

		loot("Theatre of Blood", SCYTHE);
		assertEquals(2, newest().clannies());
		assertFalse(hasText(panel, "Use the clan website"));
	}

	@Test
	public void secondAltsAreClanMembers() throws Exception
	{
		useWebsite();
		theatre("Me", "Second_Alt");
		finishTheatre();
		assertEquals(0, newest().nonClannies());

		loot("Theatre of Blood", SCYTHE);
		assertEquals(2, newest().clannies());
	}

	private static String date(int hoursFromNow)
	{
		return DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC).plusHours(hoursFromNow));
	}

	private void bingo(int startsInHours, int endsInHours)
	{
		website.put("/api/bingo/drop_names", "[{\"id\":1,\"name\":\"Sarachnis Cudgel\",\"value\":1.5},"
			+ "{\"id\":2,\"name\":\"Scythe of Vitur\",\"value\":0},{\"id\":3,\"name\":null,\"value\":null}]");
		website.put("/api/bingo/events", "[{\"id\":9,\"start_date\":null,\"end_date\":\"soon\",\"is_active\":0},"
			+ "{\"id\":8,\"start_date\":\"" + date(startsInHours) + "\",\"end_date\":\"" + date(endsInHours)
			+ "\",\"is_active\":0,\"wom_id\":null}]");
		useWebsite();
	}

	@Test
	public void cheapBingoItemsAreOfferedWhileABingoRuns() throws Exception
	{
		item(CUDGEL, "Sarachnis cudgel", 120_000L);
		loot("Sarachnis", CUDGEL);
		assertNull("the website is off", newest());

		bingo(1, 48);
		loot("Sarachnis", CUDGEL);
		assertNull("it has not started", newest());

		bingo(-48, -1);
		loot("Sarachnis", CUDGEL);
		assertNull("it is over", newest());

		bingo(-1, 1);
		loot("Sarachnis", CUDGEL, BONES);
		assertEquals("Sarachnis cudgel", newest().getItem());
		assertEquals(1, newest().getValue());
		assertTrue(newest().isBingo());
		assertTrue(toggle(panel, "Bingo drop").isSelected());
	}

	@Test
	public void changesToTheBingoAreNoticedWithoutLoggingIn() throws Exception
	{
		item(CUDGEL, "Sarachnis cudgel", 120_000L);
		bingo(24 * 20, 24 * 25);
		login();
		loot("Sarachnis", CUDGEL);
		assertNull("it has not started", newest());

		// The start is moved to now, which is not asked for again right away
		String events = "[" + event("Winter Levels", -1, 48) + "]";
		website.put("/api/bingo/events", events);
		requested.clear();
		ticks(100);
		loot("Sarachnis", CUDGEL);
		assertNull(newest());
		assertFalse(requested.toString().contains("bingo/events"));

		injector.getInstance(ClanWebsite.class).lastBingoUpdate = Instant.now().minusSeconds(601);
		ticks(20);
		said(1, "Winter Levels is running");
		loot("Sarachnis", CUDGEL);
		assertTrue(newest().isBingo());
		assertEquals("asked for once", 1, requested.stream().filter(url -> url.endsWith("bingo/events")).count());
		assertFalse("only the bingo", requested.toString().contains("api/users"));
	}

	@Test
	public void refreshAlsoLoadsWhatCountsForTheBingo() throws Exception
	{
		item(CUDGEL, "Sarachnis cudgel", 120_000L);
		bingo(-1, 48);
		website.put("/api/plugin/bingo", board(date(48)));
		ticks(10);
		openBingo();
		int coins = 995;
		item(coins, "Coins", 1L);
		loot("Guard", coins);
		assertNull("not on the list", newest());

		website.put("/api/bingo/drop_names", "[{\"id\":1,\"name\":\"Coins\",\"value\":0}]");
		SwingUtilities.invokeAndWait(() -> button(panel, "Refresh").doClick());
		loot("Guard", coins);
		assertEquals("Coins", newest().getItem());
		assertTrue(newest().isBingo());
	}

	@Test
	public void dropsAreTickedWhileABingoRuns() throws Exception
	{
		bingo(1, 48);
		loot("Theatre of Blood", SCYTHE);
		assertFalse("it has not started", newest().isBingo());
		said(0, "Bingo drop is ticked");

		bingo(-1, 1);
		ticks(200);
		loot("Theatre of Blood", SCYTHE);
		assertTrue(newest().isBingo());
		assertTrue(toggle(panel, "Bingo drop").isSelected());
		said(1, "Bingo drop is ticked");

		int bow = 20997;
		item(bow, "Twisted bow", 1_500_000_000L);
		loot("Chambers of Xeric", bow);
		assertEquals("Twisted Bow", newest().getItem());
		assertFalse("the bot refuses items that are not on the list", newest().isBingo());
	}

	@Test
	public void dropsAreTickedWithACodeword() throws Exception
	{
		when(config.bingoCodeword()).thenReturn("  ");
		loot("Theatre of Blood", SCYTHE);
		assertFalse(newest().isBingo());

		when(config.bingoCodeword()).thenReturn("Bald eagle");
		ticks(200);
		loot("Theatre of Blood", SCYTHE);
		assertTrue("also without the website", newest().isBingo());

		// Listed under a longer or a shorter name than in the game
		bingo(1, 48);
		int mask = 26241;
		item(mask, "Sarachnis cudgel (broken)", 90_000_000L);
		loot("Sarachnis", mask);
		assertTrue(newest().isBingo());
		int part = 26242;
		item(part, "Sarachnis", 90_000_000L);
		loot("Sarachnis", part);
		assertTrue(newest().isBingo());
		int bow = 20997;
		item(bow, "Twisted bow", 1_500_000_000L);
		loot("Chambers of Xeric", bow);
		assertFalse("known not to be on the list", newest().isBingo());
	}

	/** Every part that shows this exact text, with whether Swing would read it as HTML. */
	private static List<Boolean> readAsHtml(Container within, String text)
	{
		List<Boolean> found = new ArrayList<>();
		for (Component child : within.getComponents())
		{
			String shown = child instanceof JLabel ? ((JLabel) child).getText()
				: child instanceof AbstractButton ? ((AbstractButton) child).getText() : null;
			if (shown != null && shown.startsWith(text))
			{
				found.add(((JComponent) child).getClientProperty(BasicHTML.propertyKey) != null);
			}
			if (child instanceof Container)
			{
				found.addAll(readAsHtml((Container) child, text));
			}
		}
		return found;
	}

	@Test
	public void textFromTheWebsiteIsNeverReadAsHtml() throws Exception
	{
		String tag = "<html><b>x";
		website.put("/api/plugin/bingo", board(date(48)).replace("Yama\"", tag + "\"").replace("Any 2 uniques", tag)
			.replace("Oathplate legs", tag).replace("\"Mine\"", "\"" + tag + "\"").replace("Winter Levels", tag)
			.replace("\"Raids\",\"description\":\"\"", "\"Raids\",\"description\":\"" + tag + " and much more text than fits\""));
		useWebsite();
		ticks(10);
		openBingo();
		SwingUtilities.invokeAndWait(() -> assertTrue(click(panel, "&lt;html&gt;&lt;b&gt;x")));
		assertEquals("tile, description and item", List.of(false, false, false), readAsHtml(panel, tag));
		SwingUtilities.invokeAndWait(() -> assertTrue(click(panel, "Raids")));
		assertEquals("a long text is wrapped, with the tags shown as text", List.of(true),
			readAsHtml(panel, SubmissionPanel.wrap(tag).replaceAll("</body.*", "")));
		for (JComboBox<?> list : combos(panel))
		{
			JLabel shown = shownIn(list);
			assertEquals(tag, shown.getText());
			assertNull(shown.getClientProperty(BasicHTML.propertyKey));
		}
	}

	private static <T> JLabel shownIn(JComboBox<T> list)
	{
		return (JLabel) list.getRenderer().getListCellRendererComponent(new JList<>(), list.getItemAt(list.getSelectedIndex()), 0, false, false);
	}

	@Test
	public void websitesCanSeeWhichPluginAsks() throws Exception
	{
		website.put("/api/plugin/bingo", board(date(48)));
		useWebsite();
		ticks(10);
		openBingo();
		assertTrue(requested.size() > 5);
		assertEquals(Set.of("sanity-submissions"), userAgents);
	}

	@Test
	public void turningTheWebsiteOffForgetsTheBingo() throws Exception
	{
		item(CUDGEL, "Sarachnis cudgel", 120_000L);
		bingo(-1, 1);
		website(false);
		loot("Sarachnis", CUDGEL);
		assertNull(newest());
	}

	private void said(int times, String text)
	{
		verify(chat, times(times)).queue(argThat(m -> m.getRuneLiteFormattedMessage().replaceAll("<[^>]*>", "").contains(text)));
	}

	private void saidWithColors(String text)
	{
		verify(chat).queue(argThat(m -> m.getRuneLiteFormattedMessage().contains(text)));
	}

	private void review(String approvedStatus, String deniedStatus)
	{
		String row = "{\"id\":%d,\"type\":\"drop\",\"name\":\"%s\",\"value\":1,\"date\":\"today\",\"reviewer\":\"Boss\",\"status\":\"%s\"}";
		website.put("/api/plugin/submissions", "[" + String.format(row, 2, "Coins", deniedStatus) + ","
			+ String.format(row, 1, "Bones", approvedStatus) + "]");
	}

	@Test
	public void chatColorsFitTheChatbox() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> plugin.onCommandExecuted(new CommandExecuted("submit", new String[0])));
		newest();
		saidWithColors("<col=0a4a8f>[Sanity] </col><colNORMAL>There is nothing to submit.");

		when(client.isResized()).thenReturn(true);
		varbits.put(VarbitID.CHATBOX_TRANSPARENCY, 1);
		review("review", "review");
		useWebsite();
		ticks(30);
		openSubmissions();
		review("approved", "denied");
		openSubmissions();
		ticks(1);
		saidWithColors("<col=22d3ee>[Sanity] </col><col=3ddc7f>Approved</col><colNORMAL>: Bones (1m). Reviewed by Boss.");
		saidWithColors("<col=22d3ee>[Sanity] </col><col=ff6060>Denied</col><colNORMAL>: Coins (1m). Reviewed by Boss.");
	}

	@Test
	@SuppressWarnings("unchecked")
	public void chatLinesChangeColorWithTheChatbox()
	{
		String bright = "<col=22d3ee>[Sanity] </col><col=3ddc7f>Approved</col><colNORMAL>: Bones.";
		String dark = "<col=0a4a8f>[Sanity] </col><col=0b6b2e>Approved</col><colNORMAL>: Bones.";
		String[] ours = {bright};
		MessageNode line = mock(MessageNode.class);
		when(line.getType()).thenReturn(ChatMessageType.CONSOLE);
		when(line.getRuneLiteFormatMessage()).thenAnswer(i -> ours[0]);
		doAnswer(i -> ours[0] = i.getArgument(0)).when(line).setRuneLiteFormatMessage(anyString());
		MessageNode other = mock(MessageNode.class);
		when(other.getType()).thenReturn(ChatMessageType.CONSOLE);
		when(other.getRuneLiteFormatMessage()).thenReturn("<col=22d3ee>Another plugin</col>");
		MessageNode plain = mock(MessageNode.class);
		when(plain.getType()).thenReturn(ChatMessageType.CONSOLE);
		IterableHashTable<MessageNode> lines = mock(IterableHashTable.class);
		when(lines.iterator()).thenAnswer(i -> List.of(plain, other, line).iterator());
		when(client.getMessages()).thenReturn(lines);
		varbits.put(VarbitID.CHATBOX_TRANSPARENCY, 1);

		plugin.onResizeableChanged(new ResizeableChanged());
		assertEquals("fixed mode is never transparent", dark, ours[0]);
		when(client.isResized()).thenReturn(true);
		plugin.onResizeableChanged(new ResizeableChanged());
		assertEquals(bright, ours[0]);

		varbits.put(VarbitID.CHATBOX_TRANSPARENCY, 0);
		VarbitChanged changed = new VarbitChanged();
		changed.setVarbitId(VarbitID.CHATBOX_TRANSPARENCY + 1);
		plugin.onVarbitChanged(changed);
		assertEquals("another setting", bright, ours[0]);
		changed.setVarbitId(VarbitID.CHATBOX_TRANSPARENCY);
		plugin.onVarbitChanged(changed);
		assertEquals(dark, ours[0]);
		verify(other, never()).setRuneLiteFormatMessage(any());
		verify(client, times(3)).refreshChat();
	}

	private static String event(String name, int startsInHours, int endsInHours)
	{
		return "{\"name\":\"" + name + "\",\"start_date\":\"" + date(startsInHours) + "\",\"end_date\":\"" + date(endsInHours) + "\"}";
	}

	private void login()
	{
		GameStateChanged state = new GameStateChanged();
		state.setGameState(GameState.LOGIN_SCREEN);
		plugin.onGameStateChanged(state);
		state.setGameState(GameState.LOGGED_IN);
		plugin.onGameStateChanged(state);
		ticks(30);
	}

	@Test
	public void bingoIsAnnouncedOncePerLogin()
	{
		login();
		said(0, "starts in");
		website.put("/api/bingo/events", "[" + event("Far away", 24 * 9, 24 * 12) + "," + event("Winter Levels", 49, 90) + ","
			+ event("Old one", -90, -40) + ",{\"name\":\"Broken\",\"start_date\":null,\"end_date\":\"soon\"}]");
		useWebsite();
		login();
		said(1, "Winter Levels starts in 2 days.");
		said(0, "Far away");
		said(0, "Old one");
		said(0, "Broken");
		login();
		said(2, "Winter Levels starts in 2 days.");
	}

	@Test
	public void runningBingoSaysWhenItEnds()
	{
		website.put("/api/bingo/events", "[" + event("Winter Levels", -5, 1) + "]");
		useWebsite();
		login();
		said(1, "Winter Levels is running and ends in 1 hour.");
	}

	/** A Levels board of 3 by 2, where the second level was just revealed by team Best. */
	private static String board(String endDate)
	{
		return ("{'event':{'id':8,'name':'Winter Levels','start_date':'" + date(-5) + "','end_date':'" + endDate + "'},"
			+ "'events':[{'id':8,'name':'Winter Levels'},{'id':3,'name':'Old bingo'}],"
			+ "'levels':true,'rows':3,'cols':2,'revealed':2,'tileCount':6,'maxPoints':60.0,'tiles':["
			+ "{'id':1,'slot':0,'level':0,'name':'Yama','description':'Any 2 uniques','type':'Unique','needed':1.0,'points':10.0,"
			+ "'image':'https://oldschool.runescape.wiki/images/Yama.png','items':[{'name':'Soulflame horn','points':0},{'name':'Oathplate legs','points':0}]},"
			+ "{'id':2,'slot':1,'level':0,'name':'Raids','description':'','type':'Points','needed':50.0,'points':5.0,"
			+ "'image':'https://elsewhere.example/x.png','items':[{'name':'Twisted bow','points':40.0}]},"
			+ "{'id':3,'slot':2,'level':1,'name':'Nex','description':'','type':'Unique','needed':1.0,'points':20.0,'image':null,'items':[]}],"
			+ "'teams':[{'id':20,'name':'Best','place':1,'points':15.0,'tilesDone':2,'levelsDone':1,'names':['someone'],'progress':{}},"
			+ "{'id':21,'name':'Mine','place':2,'points':10.0,'tilesDone':1,'levelsDone':0,'names':['clannie','me'],'progress':{"
			+ "'1':{'value':1,'drops':[{'id':22763,'item':'Soulflame horn','players':'Me, Clannie, Third, Someone Else','proof':'https://discord.com/channels/1/2/3'},"
			+ "{'id':22764,'item':'Soulflame horn','players':'Me','proof':null}]},"
			+ "'2':{'value':40.0,'drops':[{'item':'Twisted bow','players':'Clannie'}]}}}]}").replace('\'', '"');
	}

	private void openBingo() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			click(panel, "Bingo");
			panel.onActivate();
		});
		newest();
	}

	/** Presses the label with this text, or with this first line of its tooltip. */
	private static boolean click(Container within, String text)
	{
		for (Component child : within.getComponents())
		{
			if (child instanceof JLabel && text.equals(((JLabel) child).getText())
				|| child instanceof JComponent && String.valueOf(((JComponent) child).getToolTipText()).startsWith("<html>" + text + "<br>"))
			{
				MouseEvent press = new MouseEvent(child, MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false);
				for (MouseListener listener : child.getMouseListeners())
				{
					listener.mousePressed(press);
				}
				return true;
			}
			if (child instanceof Container && click((Container) child, text))
			{
				return true;
			}
		}
		return false;
	}

	@Test
	public void bingoTabShowsTheBoardOfTheOwnTeam() throws Exception
	{
		openBingo();
		assertTrue("the website is off", hasText(panel, "in the settings to see the bingo"));

		website.put("/api/plugin/bingo", board(date(48)));
		useWebsite();
		ticks(10);
		openBingo();
		assertTrue(hasText(panel, "Ends in 2 days"));
		assertTrue(hasText(panel, "2nd"));
		assertTrue(hasText(panel, "10/60"));
		assertTrue(hasText(panel, "Level 1 of 3"));
		assertTrue("a level nobody has reached stays secret", hasText(panel, "Level 3: not revealed yet"));
		assertTrue(hasText(panel, "Yama<br>Completed"));
		assertTrue(hasText(panel, "Raids<br>In progress"));
		assertTrue("revealed by the other team", hasText(panel, "Nex<br>Level locked"));

		AsyncBufferedImage icon = mock(AsyncBufferedImage.class);
		ItemPrice horn = new ItemPrice();
		horn.setId(5);
		horn.setName("Soulflame horn");
		when(items.search("Soulflame horn")).thenReturn(List.of(horn));
		when(items.getImage(5)).thenReturn(icon);
		SwingUtilities.invokeAndWait(() -> assertTrue(click(panel, "Yama")));
		assertTrue(hasText(panel, "Any 2 uniques"));
		assertTrue(hasText(panel, "Completed - 1/1"));
		assertTrue("who got it", hasText(panel, "Soulflame horn<br>Me, Clannie"));
		assertFalse(hasText(panel, "#22763"));
		SwingUtilities.invokeAndWait(() -> assertTrue(click(panel, "Soulflame horn")));
		assertTrue(hasText(panel, "#22763 Me, Clannie, Third"));
		assertTrue(hasText(panel, "https://discord.com/channels/1/2/3"));
		assertTrue("without a link", hasText(panel, "#22764 Me"));
		render("proof");
		SwingUtilities.invokeAndWait(() -> assertTrue(click(panel, "Soulflame horn")));
		assertFalse("closed again", hasText(panel, "#22763"));
		assertTrue(hasText(panel, "Oathplate legs<br>Nobody got it yet"));
		verify(icon, atLeastOnce()).addTo(any(JLabel.class));

		SwingUtilities.invokeAndWait(() -> assertTrue(click(panel, "Raids")));
		assertTrue(hasText(panel, "In progress - 40/50 Points"));
		assertTrue("what the item is worth", hasText(panel, "Twisted bow (40)"));
		render("bingo");
		assertTrue(requested.contains("https://oldschool.runescape.wiki/images/Yama.png"));
		assertFalse("only pictures from the wiki", requested.toString().contains("elsewhere"));
	}

	@Test
	public void otherTeamsAndBingosCanBeChosen() throws Exception
	{
		website.put("/api/plugin/bingo", board(date(-1)));
		useWebsite();
		ticks(10);
		openBingo();
		assertTrue(hasText(panel, "Ended "));
		assertTrue("the running or last bingo", requested.contains("https://sanityosrs.com/api/plugin/bingo"));
		JComboBox<?>[] lists = combos(panel).toArray(new JComboBox<?>[0]);
		assertEquals("Mine", String.valueOf(lists[1].getSelectedItem()));

		SwingUtilities.invokeAndWait(() -> lists[1].setSelectedIndex(0));
		assertTrue(hasText(panel, "15/60"));
		assertTrue(hasText(panel, "Level 2 of 3"));
		SwingUtilities.invokeAndWait(() -> lists[0].setSelectedIndex(1));
		newest();
		assertTrue(requested.contains("https://sanityosrs.com/api/plugin/bingo?event_id=3"));

		website.remove("/api/plugin/bingo");
		SwingUtilities.invokeAndWait(() -> button(panel, "Refresh").doClick());
		newest();
		assertTrue(hasText(panel, "Could not load the bingo"));
		assertTrue("the last board stays", hasText(panel, "Yama<br>Completed"));
		assertTrue(button(panel, "Refresh").isEnabled());

		website(false);
		newest();
		assertFalse("gone when the website is turned off", hasText(panel, "Yama"));
	}

	@Test
	public void ownDropGoesBackToTheSubmissions() throws Exception
	{
		openBingo();
		assertNull(submitButton(panel));
		loot("Theatre of Blood", SCYTHE);
		newest();
		assertNotNull("the drop is on screen", submitButton(panel));
		assertTrue(hasText(panel, "Submissions (1)"));
	}

	private void openSubmissions() throws Exception
	{
		SwingUtilities.invokeAndWait(panel::onActivate);
		newest();
	}

	@Test
	public void earlierSubmissionsShowTheirStatus() throws Exception
	{
		openSubmissions();
		assertFalse("the website is off", hasText(panel, "Your submissions"));

		useWebsite();
		ticks(10);
		openSubmissions();
		assertTrue(hasText(panel, "Could not load them"));

		website.put("/api/plugin/submissions", "[]");
		openSubmissions();
		assertTrue(hasText(panel, "None yet"));

		website.put("/api/plugin/submissions", ("[{'id':9,'type':'drop','name':'Scythe of Vitur','value':900,'status':'confirm','date':'27 Dec 2026','reviewer':null},"
			+ "{'id':8,'type':'pb','name':'Theatre of Blood','scale':4,'time':'15:32.40','status':'review','date':'26 Dec 2026','reviewer':null},"
			+ "{'id':7,'type':'drop','name':'Leviathan <Lure>','value':null,'status':'approved','date':'25 Dec 2026','reviewer':'Boss'},"
			+ "{'id':6,'type':'drop','name':'Shadow of some very long item name (uncharged)','value':1200,'status':'denied','date':'24 Dec 2026','reviewer':'Boss'},"
			+ "{'id':5,'type':'drop','name':'From the future','value':1,'status':'new','date':'1 Dec 2026'}]").replace('\'', '"'));
		openSubmissions();
		assertTrue(hasText(panel, "Scythe of Vitur (900m)</font><br>Press \"Looks good\" in Discord"));
		assertTrue(hasText(panel, "Theatre of Blood 4-man 15:32.40</font><br>Awaiting approval"));
		assertTrue(hasText(panel, "Leviathan &lt;Lure&gt;</font><br>Approved"));
		assertTrue(hasText(panel, "name (uncharged) (1200m)</font><br>Denied"));
		assertTrue("who to ask about it", hasText(panel, "Number 6, sent 24 Dec 2026<br>Reviewed by Boss"));
		assertFalse("a status this version does not know", hasText(panel, "From the future"));
		assertTrue(requested.contains("https://sanityosrs.com/api/plugin/submissions?rsn=Me"));
		render("history");

		website.remove("/api/plugin/submissions");
		openSubmissions();
		assertTrue("kept when the website does not answer", hasText(panel, "Awaiting approval"));
		website(false);
		newest();
		assertFalse("gone when the website is turned off", hasText(panel, "Your submissions"));
	}

	@Test
	public void theListIsLoadedAgainAfterSending() throws Exception
	{
		when(config.webhookUrl()).thenReturn("https://discord.com/api/webhooks/1/abc");
		useWebsite();
		clan = Set.of("Me", "Clannie", "Third");
		theatre("Me", "Clannie", "Third");
		finishTheatre();
		ticks(10);
		newest();
		website.put("/api/plugin/submissions", "[{\"id\":9,\"type\":\"drop\",\"name\":\"Scythe\",\"status\":\"confirm\",\"date\":\"\"}]");
		plugin.onCommandExecuted(new CommandExecuted("submit", new String[0]));
		newest();
		newest();
		ArgumentCaptor<Consumer<String>> done = ArgumentCaptor.forClass(Consumer.class);
		verify(sender).send(any(), any(), eq("Me"), done.capture());
		done.getValue().accept(null);
		assertNull(newest());
		for (int i = 0; i < 100 && !hasText(panel, "Scythe</font><br>Press"); i++)
		{
			Thread.sleep(100);
			newest();
		}
		assertTrue(hasText(panel, "Scythe</font><br>Press"));
	}

	private void submissions(String... statuses)
	{
		StringBuilder list = new StringBuilder();
		for (int i = 0; i < statuses.length; i++)
		{
			// Every second one is a time, and shares its number with the drop before it
			list.append(i == 0 ? "" : ",").append("{'id':").append(i / 2).append(",'type':'").append(i % 2 == 0 ? "drop" : "pb")
				.append("','name':'Name").append(i).append("','time':'10:00.00','scale':2,'date':'','reviewer':'Boss','status':'")
				.append(statuses[i]).append("'}");
		}
		website.put("/api/plugin/submissions", ("[" + list + "]").replace('\'', '"'));
	}

	@Test
	public void reviewsAreToldOnceInTheChat() throws Exception
	{
		submissions("confirm", "review", "approved", "review");
		useWebsite();
		ticks(10);
		newest();
		ticks(1);
		said(0, "Reviewed by");

		submissions("review", "approved", "approved", "denied");
		openSubmissions();
		said(0, "Reviewed by");
		ticks(1);
		said(1, "Approved: Name1 2-man 10:00.00. Reviewed by Boss.");
		said(1, "Denied: Name3 2-man 10:00.00. Reviewed by Boss.");
		said(2, "Reviewed by");

		// RuneLite was closed when this one was approved
		SwingUtilities.invokeAndWait(plugin::shutDown);
		submissions("approved", "approved", "approved", "denied");
		SwingUtilities.invokeAndWait(plugin::startUp);
		ticks(10);
		newest();
		newest();
		ticks(1);
		said(1, "Approved: Name0. Reviewed by Boss.");
		said(3, "Reviewed by");
	}

	/** The number of tiles each team has finished. Tile 1 is "Tile 1". */
	private void teams(int best, int bestLevels, int mine, int mineLevels)
	{
		StringBuilder teams = new StringBuilder();
		for (int team = 20; team <= 21; team++)
		{
			StringBuilder done = new StringBuilder();
			for (int tile = 1; tile <= (team == 20 ? best : mine); tile++)
			{
				done.append(tile == 1 ? "" : ",").append("{'id':").append(tile).append(",'name':'Tile ").append(tile).append("'}");
			}
			teams.append(team == 20 ? "" : ",").append("{'id':").append(team).append(",'name':'").append(team == 20 ? "The <Best>" : "Mine")
				.append("','names':").append(team == 20 ? "['Some-one']" : "['clannie','me']")
				.append(",'levelsDone':").append(team == 20 ? bestLevels : mineLevels).append(",'done':[").append(done).append("]}");
		}
		website.put("/api/plugin/bingo/teams", ("{'id':8,'tileCount':25,'teams':[" + teams + "]}").replace('\'', '"'));
	}

	/** The website is asked once a minute, and there is no waiting for that here. */
	private void minuteLater() throws Exception
	{
		java.lang.reflect.Field lastUpdate = BingoTracker.class.getDeclaredField("lastUpdate");
		lastUpdate.setAccessible(true);
		lastUpdate.set(injector.getInstance(BingoTracker.class), Instant.EPOCH);
		ticks(10);
	}

	private void poppedUp(int times, String title, String text)
	{
		verify(client, times(times)).runScript(3343, title, text, -1);
	}

	@Test
	public void finishedTilesAreToldOnce() throws Exception
	{
		teams(1, 0, 2, 0);
		bingo(-1, 1);
		login();
		said(0, "finished");
		minuteLater();
		said(0, "finished");

		teams(3, 0, 3, 1);
		minuteLater();
		ticks(20);
		said(1, "The <lt>Best<gt> finished Tile 2 (2/25).".replaceAll("<[^>]*>", ""));
		said(1, "Your team finished Tile 3 (3/25). Level 1 is done.");
		said(3, " finished ");
		poppedUp(1, "Level 1 complete", "Tile 3<br><br><col=ffffff>3 of 25 tiles</col>");
		verify(client, times(1)).runScript(any(), any(), any(), any());

		teams(3, 0, 5, 1);
		minuteLater();
		ticks(20);
		poppedUp(1, "Bingo tile complete", "Tile 4<br><br><col=ffffff>4 of 25 tiles</col>");
		poppedUp(1, "Bingo tile complete", "Tile 5<br><br><col=ffffff>5 of 25 tiles</col>");
		// A drop that staff took back and approved again is no news
		teams(3, 0, 4, 1);
		minuteLater();
		teams(3, 0, 5, 1);
		minuteLater();
		ticks(20);
		verify(client, times(3)).runScript(any(), any(), any(), any());
		said(5, " finished ");
	}

	@Test
	public void tilesAreQuietWhenTurnedOffOrAfterTheBingo() throws Exception
	{
		when(config.tileMessages()).thenReturn(false);
		when(config.tilePopUp()).thenReturn(false);
		teams(1, 0, 1, 0);
		bingo(-1, 1);
		login();
		teams(1, 0, 2, 0);
		minuteLater();
		said(0, "finished");
		verify(client, never()).runScript(any(), any(), any(), any());

		when(config.teamIcons()).thenReturn(false);
		when(config.headIcons()).thenReturn(false);
		requested.clear();
		minuteLater();
		assertFalse("nothing to ask for", requested.stream().anyMatch(url -> url.contains("bingo/teams")));
		when(config.teamIcons()).thenReturn(true);
		bingo(-3, -1);
		login();
		requested.clear();
		minuteLater();
		assertFalse("the bingo is over", requested.stream().anyMatch(url -> url.contains("bingo/teams")));
	}

	@Test
	public void popUpsWaitForTheGamesOwn() throws Exception
	{
		PopUps popUps = injector.getInstance(PopUps.class);
		Widget box = mock(Widget.class);
		when(box.getWidth()).thenReturn(200);
		when(box.getHeight()).thenReturn(80);
		when(client.getWidget(InterfaceID.NotificationDisplay.CONTAINER)).thenReturn(box);
		popUps.add("First", "a");
		popUps.add("Second", "b");
		ticks(5);
		verify(client, never()).runScript(any(), any(), any(), any());
		when(box.isHidden()).thenReturn(true);
		ticks(2);
		poppedUp(1, "First", "a");
		poppedUp(0, "Second", "b");
		when(box.isHidden()).thenReturn(false);
		ticks(6);
		poppedUp(0, "Second", "b");
		when(box.isHidden()).thenReturn(true);
		ticks(2);
		poppedUp(1, "Second", "b");
		verify(client, atLeastOnce()).openInterface(35913770, InterfaceID.NOTIFICATION_DISPLAY, WidgetModalMode.MODAL_CLICKTHROUGH);
	}

	@Test
	public void reviewsPopUpOnlyWhenTurnedOn() throws Exception
	{
		for (boolean on : new boolean[]{false, true})
		{
			when(config.statusPopUp()).thenReturn(on);
			submissions("review");
			useWebsite();
			ticks(10);
			openSubmissions();
			ticks(1);
			submissions("approved");
			openSubmissions();
			ticks(5);
			poppedUp(on ? 1 : 0, "Drop approved", "Name0<br><br><col=ffffff>Reviewed by Boss</col>");
			savedSettings.clear();
		}
	}

	private MessageNode clanLine(int id, ChatMessageType type)
	{
		MessageNode line = mock(MessageNode.class);
		when(line.getType()).thenReturn(type);
		@SuppressWarnings("unchecked")
		IterableHashTable<MessageNode> lines = mock(IterableHashTable.class);
		when(lines.get(id)).thenReturn(line);
		when(lines.iterator()).thenAnswer(i -> List.of(line).iterator());
		when(client.getMessages()).thenReturn(lines);
		return line;
	}

	/** Runs the two steps the game takes to draw a line of chat. Returns the name, and the number and width of the rank. */
	private Object[] drawn(ChatMessageType type, String name, int rankSprite)
	{
		clanLine(77, type);
		Object[] texts = {"unrelated", name, "message", "x"};
		when(client.getObjectStack()).thenReturn(texts);
		when(client.getObjectStackSize()).thenReturn(4);
		when(client.getIntStack()).thenReturn(new int[]{5, 77});
		when(client.getIntStackSize()).thenReturn(2);
		ScriptCallbackEvent building = new ScriptCallbackEvent();
		building.setEventName("chatMessageBuilding");
		plugin.onScriptCallbackEvent(building);

		Object[] layout = {"[Sanity]", texts[1], "message"};
		int[] numbers = new int[16];
		numbers[2] = rankSprite;
		numbers[3] = 9;
		numbers[4] = 9;
		when(client.getObjectStack()).thenReturn(layout);
		when(client.getObjectStackSize()).thenReturn(3);
		when(client.getIntStack()).thenReturn(numbers);
		when(client.getIntStackSize()).thenReturn(16);
		plugin.onScriptPreFired(new ScriptPreFired(4483));
		return new Object[]{layout[1], numbers[2], numbers[3], numbers[4]};
	}

	@Test
	public void teamIconsStandNextToTheRank() throws Exception
	{
		Object[] untouched = {"Clannie", 3100, 9, 9};
		assertArrayEquals("no bingo", untouched, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100));

		teams(1, 0, 1, 0);
		bingo(-1, 1);
		login();
		// The flag of the second team
		Object[] line = drawn(ChatMessageType.CLAN_CHAT, "<img=3>Clannie", 3100);
		assertEquals("the ironman icon stays with the name", "<img=3>Clannie", line[0]);
		assertTrue(spriteOverrides.containsKey((Integer) line[1]));
		assertEquals("rank, a gap and the flag", 9 + 1 + 11, line[2]);
		assertEquals(13, line[3]);
		assertArrayEquals("the same picture again", line, drawn(ChatMessageType.CLAN_CHAT, "<img=3>Clannie", 3100));
		assertEquals("without a rank only the flag", 11, drawn(ChatMessageType.CLAN_GUEST_CHAT, "Me", -1)[2]);
		assertArrayEquals(new Object[]{"<img=" + (FIRST_TEAM_ICON + 1) + ">Me", -500, 9, 9},
			drawn(ChatMessageType.CLAN_CHAT, "Me", -500));
		assertArrayEquals("not on a team", new Object[]{"Rando", 3100, 9, 9}, drawn(ChatMessageType.CLAN_CHAT, "Rando", 3100));
		assertArrayEquals("only the clan's chat", untouched, drawn(ChatMessageType.PUBLICCHAT, "Clannie", 3100));

		ConfigChanged changed = new ConfigChanged();
		changed.setGroup("sanitysubmissions");
		changed.setKey("teamIcons");
		when(config.teamIcons()).thenReturn(false);
		plugin.onConfigChanged(changed);
		assertArrayEquals(untouched, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100));
		minuteLater();
		assertArrayEquals(untouched, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100));
		plugin.shutDown();
		assertTrue("nothing is left behind", spriteOverrides.isEmpty());
	}

	@Test
	public void teamsCanChooseTheirIcon() throws Exception
	{
		teams(1, 0, 1, 0);
		String flags = website.get("/api/plugin/bingo/teams");
		bingo(-1, 1);
		// Unreadable icons become a flag
		for (String icon : new String[]{"bm90IGEgcGljdHVyZQ==", "%%%", ""})
		{
			website.put("/api/plugin/bingo/teams", flags.replace("\"name\":\"Mine\"", "\"name\":\"Mine\",\"icon\":\"" + icon + "\""));
			login();
			assertEquals(9 + 1 + 11, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100)[2]);
		}
		website.put("/api/plugin/bingo/teams",
			flags.replace("\"name\":\"Mine\"", "\"name\":\"Mine\",\"icon\":\"" + SimulatorPlugin.PARTYHAT + "\""));
		minuteLater();
		assertEquals("changed during the bingo", 9 + 1 + 15, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100)[2]);
		// Two flags and a partyhat, however often the website is asked
		minuteLater();
		verify(chatIcons, times(3)).registerChatIcon(any());

		BufferedImage hat = TeamIcons.forChat(ClanWebsite.readIcon(SimulatorPlugin.PARTYHAT));
		assertEquals(13, hat.getHeight());
		assertEquals("in the middle", 0, hat.getRGB(1, 0) >>> 24);
		assertEquals(0xFF010101, hat.getRGB(1, 1));

		BufferedImage odd = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
		odd.setRGB(0, 0, 0xFF000000);
		odd.setRGB(1, 0, 0x40FFFFFF);
		assertEquals("pure black is not drawn in the chat", 0xFF010101, TeamIcons.forChat(odd).getRGB(0, 6));
		assertEquals(0, TeamIcons.forChat(odd).getRGB(1, 6));

		ByteArrayOutputStream large = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(20, 13, BufferedImage.TYPE_INT_RGB), "png", large);
		assertNull("too wide", ClanWebsite.readIcon(Base64.getEncoder().encodeToString(large.toByteArray())));
	}

	@Test
	public void teamIconsInTheMemberList() throws Exception
	{
		String[] texts = {"Some one", "World 330", "Rando"};
		Widget[] rows = new Widget[texts.length + 1];
		for (int i = 0; i < texts.length; i++)
		{
			int row = i;
			rows[i] = mock(Widget.class);
			when(rows[i].getType()).thenReturn(WidgetType.TEXT);
			when(rows[i].getXTextAlignment()).thenReturn(i == 1 ? WidgetTextAlignment.RIGHT : WidgetTextAlignment.LEFT);
			when(rows[i].getText()).thenAnswer(x -> texts[row]);
			when(rows[i].setText(anyString())).thenAnswer(x ->
			{
				texts[row] = x.getArgument(0);
				return x.getMock();
			});
		}
		Widget list = mock(Widget.class);
		when(list.getChildren()).thenReturn(rows);
		when(client.getWidget(InterfaceID.ClansSidepanel.PLAYERLIST)).thenReturn(list);

		teams(1, 0, 1, 0);
		// Teams gather in the last hour before the start
		bingo(0, 5);
		login();
		ScriptPostFired drawn = new ScriptPostFired(ScriptID.CLAN_SIDEPANEL_DRAW);
		plugin.onScriptPostFired(drawn);
		plugin.onScriptPostFired(drawn);
		assertArrayEquals(new String[]{"<img=" + FIRST_TEAM_ICON + ">Some one", "World 330", "Rando"}, texts);

		website(false);
		assertEquals("Some one", texts[0]);
	}

	private static final int HEAD_X = 100;
	private static final int HEAD_Y = 200;

	/** Someone 200 high, where every 10 the game counts upwards is a pixel. */
	private static Player standing(String name, WorldView world)
	{
		Player player = player(name, null);
		LocalPoint place = new LocalPoint(64, 64, 0);
		when(player.getLocalLocation()).thenReturn(place);
		when(world.contains(place)).thenReturn(true);
		when(player.getLogicalHeight()).thenReturn(200);
		when(player.getSkullIcon()).thenReturn(SkullIcon.NONE);
		when(player.getCanvasTextLocation(any(), eq(""), anyInt()))
			.thenAnswer(i -> new Point(HEAD_X, HEAD_Y - (i.<Integer>getArgument(2) - 200) / 10));
		return player;
	}

	/** Where the game is drawn on, as {left, top, right, bottom}, or null for nowhere. */
	private int[] aboveHeads()
	{
		BufferedImage screen = new BufferedImage(HEAD_X * 2, HEAD_Y * 2, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = screen.createGraphics();
		injector.getInstance(HeadIconOverlay.class).render(graphics);
		graphics.dispose();
		int[] area = null;
		for (int y = 0; y < screen.getHeight(); y++)
		{
			for (int x = 0; x < screen.getWidth(); x++)
			{
				if (screen.getRGB(x, y) >>> 24 != 0)
				{
					area = area == null ? new int[]{x, y, x, y}
						: new int[]{Math.min(area[0], x), Math.min(area[1], y), Math.max(area[2], x), Math.max(area[3], y)};
				}
			}
		}
		return area;
	}

	@SuppressWarnings("unchecked")
	private void boats(WorldView... boats)
	{
		IndexedObjectSet<WorldView> set = mock(IndexedObjectSet.class);
		when(set.iterator()).thenAnswer(i -> List.of(boats).iterator());
		Mockito.<IndexedObjectSet<? extends WorldView>>when(world.worldViews()).thenReturn(set);
	}

	private void setting(String key)
	{
		ConfigChanged changed = new ConfigChanged();
		changed.setGroup("sanitysubmissions");
		changed.setKey(key);
		plugin.onConfigChanged(changed);
	}

	@Test
	public void teamIconsAboveHeads() throws Exception
	{
		boats();
		Player mate = standing("Clannie", world);
		players(mate, standing("Rando", world), standing(null, world));
		assertNull("no bingo", aboveHeads());

		teams(1, 0, 1, 0);
		bingo(-1, 1);
		login();
		int[] flag = aboveHeads();
		assertEquals("as wide as one flag, so the others have none", 11, flag[2] - flag[0] + 1);
		assertEquals("in the middle", HEAD_X, (flag[0] + flag[2]) / 2);
		int nameTop = HEAD_Y - 4 - new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics().getFontMetrics().getHeight();
		assertTrue("above the name of Player Indicators", flag[3] < nameTop);

		when(mate.getOverheadIcon()).thenReturn(HeadIcon.MELEE);
		int prayer = aboveHeads()[3];
		assertTrue("above the prayer", prayer < HEAD_Y - 1 - 25);
		when(mate.getSkullIcon()).thenReturn(SkullIcon.SKULL);
		assertEquals("above the skull and the prayer", prayer - 25, aboveHeads()[3]);

		when(config.headIcons()).thenReturn(false);
		setting("headIcons");
		minuteLater();
		assertNull("turned off", aboveHeads());
		assertEquals("the chat has its own setting", 9 + 1 + 11, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100)[2]);

		when(config.headIcons()).thenReturn(true);
		when(config.teamIcons()).thenReturn(false);
		setting("teamIcons");
		minuteLater();
		assertNotNull(aboveHeads());
		assertArrayEquals(new Object[]{"Clannie", 3100, 9, 9}, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100));

		// On a boat, and then too far away to be drawn
		WorldView boat = mock(WorldView.class);
		Player sailor = standing("Me", boat);
		IndexedObjectSet<? extends Player> crew = world.players();
		players(sailor);
		IndexedObjectSet<? extends Player> aboard = world.players();
		Mockito.<IndexedObjectSet<? extends Player>>when(boat.players()).thenReturn(aboard);
		Mockito.<IndexedObjectSet<? extends Player>>when(world.players()).thenReturn(crew);
		when(world.contains(any(LocalPoint.class))).thenReturn(false);
		assertNull(aboveHeads());
		boats(boat);
		assertNotNull(aboveHeads());
		when(sailor.getCanvasTextLocation(any(), eq(""), anyInt())).thenReturn(null);
		assertNull(aboveHeads());

		website(false);
		plugin.shutDown();
		assertNull(aboveHeads());
	}

	private static List<JComboBox<?>> combos(Container within)
	{
		List<JComboBox<?>> found = new ArrayList<>();
		for (Component child : within.getComponents())
		{
			if (child instanceof JComboBox)
			{
				found.add((JComboBox<?>) child);
			}
			else if (child instanceof Container)
			{
				found.addAll(combos((Container) child));
			}
		}
		return found;
	}

	private void rank(int points, int rankId, int diaryPoints, int masterDiaries, String expected) throws Exception
	{
		website.put("/api/ranks", "{\"data\":[{\"id\":8,\"name\":\"HERO\",\"pointRequirement\":12000,\"diaryPointRequirement\":75,"
			+ "\"masterDiaryRequirement\":3},{\"id\":7,\"name\":\"NOBLE\",\"pointRequirement\":12000,\"diaryPointRequirement\":0,"
			+ "\"masterDiaryRequirement\":0}]}");
		useWebsite();
		website.put("/api/users", "[{\"mainRSN\":\"Someone\",\"alt2RSN\":\"me\",\"points\":" + points + ",\"rankId\":" + rankId
			+ ",\"diaryPoints\":" + diaryPoints + ",\"masterDiaryPoints\":" + masterDiaries + "}]");
		website(true);
		ticks(10);
		newest();
		assertTrue(expected, hasText(panel, expected));
	}

	@Test
	public void showsWhatTheNextRankTakes() throws Exception
	{
		rank(11500, 6, 0, 0, "11,500 points. Next rank NOBLE: 500 more points.");
		rank(12500, 7, 40, 1, "12,500 points. Next rank HERO: 75 diary points (you have 40) or 3 master diaries (you have 1).");
		render("rank");
		rank(11999, 7, 40, 1, "Next rank HERO: 1 more point and 75 diary points");
		rank(12500, 7, 40, 3, "12,500 points. Next rank HERO.");
		rank(50000, 8, 0, 0, "50,000 points. You have the highest rank.");
		website(false);
		ticks(10);
		newest();
		assertFalse("gone when the website is turned off", hasText(panel, "highest rank"));
	}

	@Test
	public void codewordIsOnlyShownWhenFilledIn() throws Exception
	{
		CodewordOverlay overlay = injector.getInstance(CodewordOverlay.class);
		verify(overlays).add(any(CodewordOverlay.class));
		BufferedImage image = new BufferedImage(200, 60, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setFont(FontManager.getRunescapeFont());
		assertNull(overlay.render(g));
		when(config.bingoCodeword()).thenReturn(" Bald eagle ");
		// The background gets its size from the frame before, as in the game
		overlay.render(g);
		Dimension size = overlay.render(g);
		assertTrue("two lines, but was " + size, size.height > 30);
		ImageIO.write(image, "png", new File("build/preview-codeword.png"));
	}

	@Test
	public void onlyDropsCanBeTickedForBingo() throws Exception
	{
		theatre("Me", "Clannie");
		finishTheatre();
		assertNull("times have no bingo", toggle(panel, "Bingo drop"));

		loot("Theatre of Blood", SCYTHE);
		JToggleButton box = toggle(panel, "Bingo drop");
		assertFalse(box.isSelected());
		assertFalse(newest().isBingo());
		box.doClick();
		assertTrue(newest().isBingo());
		box.doClick();
		assertFalse(newest().isBingo());
	}

	private static boolean hasText(Container within, String text)
	{
		for (Component child : within.getComponents())
		{
			String label = child instanceof JLabel ? ((JLabel) child).getText()
				: child instanceof AbstractButton ? ((AbstractButton) child).getText() : null;
			String tooltip = child instanceof JComponent ? ((JComponent) child).getToolTipText() : null;
			if ((label + tooltip).contains(text)
				|| child instanceof Container && hasText((Container) child, text))
			{
				return true;
			}
		}
		return false;
	}

	private static JToggleButton toggle(Container within, String text)
	{
		for (Component child : within.getComponents())
		{
			if (child instanceof JToggleButton && ((JToggleButton) child).getText().equals(text))
			{
				return (JToggleButton) child;
			}
			JToggleButton nested = child instanceof Container ? toggle((Container) child, text) : null;
			if (nested != null)
			{
				return nested;
			}
		}
		return null;
	}

	@Test
	public void decimalMinimumAndRoundingUp() throws Exception
	{
		assertEquals("the default", 2.5, config.minimumValue(), 0);
		item(BONES, "Bones", 2_499_999L);
		loot("Goblin", BONES);
		assertNull("just under the minimum", newest());

		long[][] pricesAndMillions = {{2_500_000, 3}, {3_000_000, 3}, {3_000_001, 4}, {7_100_000, 8}};
		for (long[] expected : pricesAndMillions)
		{
			item(BONES, "Bones", expected[0]);
			loot("Goblin", BONES);
			assertEquals(expected[1], newest().getValue());
		}
	}

	/** They have no price of their own, so without this they were skipped in silence. */
	@Test
	public void untradeablePiecesGetAShareOfTheFinishedItem() throws Exception
	{
		item(ItemID.NOXIOUS_HALBERD, "Noxious halberd", 30_177_893L);
		item(ItemID.SOULREAPER, "Soulreaper axe", 304_584_495L);
		item(ItemID.ULTOR_RING, "Ultor ring", 98_763_033L);
		item(ItemID.VENATOR_RING, "Venator ring", 63_851_331L);
		item(ItemID.MAGUS_RING, "Magus ring", 20_744_457L);
		item(ItemID.BELLATOR_RING, "Bellator ring", 15_592_025L);
		item(ItemID.CONFLICTION_GAUNTLETS, "Confliction gauntlets", 56_073_244L);
		item(ItemID.ZENYTE_BRACELET_ENCHANTED, "Tormented bracelet", 17_195_000L);
		item(ItemID.DEMON_TEAR, "Demon tear", 261L);

		Map<Integer, Integer> millions = Map.ofEntries(
			Map.entry(ItemID.NOXIOUS_HALBERD_PART_1, 11),
			Map.entry(ItemID.NOXIOUS_HALBERD_PART_2, 11),
			Map.entry(ItemID.NOXIOUS_HALBERD_PART_3, 11),
			Map.entry(ItemID.SOULREAPER_AXE_HEAD, 77),
			Map.entry(ItemID.SOULREAPER_AXE_EYE, 77),
			Map.entry(ItemID.SOULREAPER_AXE_STAFF, 77),
			Map.entry(ItemID.SOULREAPER_AXE_LURE, 77),
			Map.entry(ItemID.ULTOR_VESTIGE, 99),
			Map.entry(ItemID.VENATOR_VESTIGE, 64),
			Map.entry(ItemID.MAGUS_VESTIGE, 21),
			Map.entry(ItemID.BELLATOR_VESTIGE, 16),
			Map.entry(ItemID.MOKHAIOTL_CLOTH, 37));
		for (Map.Entry<Integer, Integer> piece : millions.entrySet())
		{
			String name = "Piece " + piece.getKey();
			item(piece.getKey(), name, 0);
			loot("Araxxor", piece.getKey());
			assertEquals(name, newest().getItem());
			assertEquals(name, (int) piece.getValue(), newest().getValue());
		}
	}

	@Test
	public void clothIsSkippedWhileTheGauntletsHaveNoPrice() throws Exception
	{
		item(ItemID.ZENYTE_BRACELET_ENCHANTED, "Tormented bracelet", 17_195_000L);
		item(ItemID.MOKHAIOTL_CLOTH, "Mokhaiotl cloth", 0);
		loot("Doom of Mokhaiotl", ItemID.MOKHAIOTL_CLOTH);
		assertNull(newest());
	}

	@Test
	public void cheapLootIsIgnored() throws Exception
	{
		loot("Goblin", BONES);
		assertNull(newest());
	}

	@Test
	public void twoLootsOfTheSameItemAreTwoDrops() throws Exception
	{
		loot("Corporeal Beast", SCYTHE);
		Submission first = newest();
		ticks(50);
		loot("Corporeal Beast", SCYTHE);
		assertTrue(first != newest());
	}

	/** The ::sim commands of the test client, through the real plugin. */
	@Test
	public void simulatorCommands() throws Exception
	{
		when(plugins.getPlugins()).thenReturn(List.of(lootTracker, plugin));
		ClanMember mate = mock(ClanMember.class);
		when(mate.getName()).thenReturn("Clannie");
		ClanSettings settings = client.getClanSettings();
		when(settings.getMembers()).thenReturn(List.of(mate));
		ItemPrice scythe = new ItemPrice();
		scythe.setId(SCYTHE);
		scythe.setName("Scythe of vitur (uncharged)");
		when(items.search("Scythe of vitur (uncharged)")).thenReturn(List.of(scythe));
		SimulatorPlugin simulator = injector.getInstance(SimulatorPlugin.class);

		Submission drop = simulate(simulator, "simdrop");
		assertEquals("Scythe of vitur (uncharged)", drop.getItem());
		assertEquals("Me, Clannie, " + SimulatorPlugin.OUTSIDER, drop.teamNames());
		assertEquals(1, drop.nonClannies());
		assertNull(drop.problem());

		Submission again = simulate(simulator, "simdrop");
		assertTrue("every ::simdrop is a new drop", again != drop);

		Submission mates = simulate(simulator, "simmate");
		assertEquals("Clannie", mates.getRecipient());
		assertEquals("Avernic Defender Hilt", mates.getItem());

		assertEquals("Lil' Zik", simulate(simulator, "simpet").getItem());

		String[][] raids = {{"tob", "Theatre of Blood"}, {"toa", "Tombs of Amascut"},
			{"cox", "Chambers of Xeric"}, {"tfa", "The Fractured Archives"}};
		for (String[] raid : raids)
		{
			Submission time = simulate(simulator, "simtime", raid[0]);
			assertEquals(raid[1], time.getSource());
			assertEquals("Me, Clannie", time.teamNames());
			assertFalse("the clan's time is the random one", List.of("10:00.00", "59:59.00").contains(time.getTime()));
			assertNull(time.problem());
		}

		clan = Set.of("Me", "Clannie", "Two Words");
		simulate(simulator, "simteam", "Clannie,", "Two", "Words");
		assertEquals("Me, Clannie, Two Words", simulate(simulator, "simtime").teamNames());

		simulate(simulator, "simbingo");
		said(1, "Your team finished Chambers of Xeric (1/25).");
		said(1, "Test Rivals finished Zulrah (1/25).");
		poppedUp(1, "Bingo tile complete", "Chambers of Xeric<br><br><col=ffffff>1 of 25 tiles</col>");
		verify(client).addChatMessage(eq(ChatMessageType.CLAN_CHAT), eq("Me"), anyString(), any(), eq(false));
		verify(client).addChatMessage(eq(ChatMessageType.CLAN_CHAT), eq(SimulatorPlugin.OUTSIDER), anyString(), any(), eq(false));
		assertEquals("no rank, only a partyhat", 15, drawn(ChatMessageType.CLAN_CHAT, SimulatorPlugin.OUTSIDER, -1)[2]);
		assertEquals("my rank and a flag", 9 + 1 + 11, drawn(ChatMessageType.CLAN_CHAT, "Me", 3100)[2]);
		assertEquals("Clannie is a rival", 9 + 1 + 15, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100)[2]);
		simulate(simulator, "simbingo", "off");
		assertEquals(9, drawn(ChatMessageType.CLAN_CHAT, "Clannie", 3100)[2]);
	}

	private Submission simulate(SimulatorPlugin simulator, String command, String... arguments) throws Exception
	{
		simulator.onCommandExecuted(new CommandExecuted(command, arguments));
		ticks(10);
		return newest();
	}

	private static JButton submitButton(Container within)
	{
		return button(within, "Submit");
	}

	private static JButton button(Container within, String text)
	{
		for (Component child : within.getComponents())
		{
			if (child instanceof JButton && ((JButton) child).getText().equals(text))
			{
				return (JButton) child;
			}
			JButton nested = child instanceof Container ? button((Container) child, text) : null;
			if (nested != null)
			{
				return nested;
			}
		}
		return null;
	}

	/** The dots at the top of the side panel, as their texts and the color of their icons. */
	private String setup() throws Exception
	{
		StringBuilder found = new StringBuilder();
		SwingUtilities.invokeAndWait(() ->
		{
			SetupPanel setup = (SetupPanel) ((Container) panel.getComponent(0)).getComponent(1);
			for (Component child : setup.getComponents())
			{
				JLabel label = (JLabel) child;
				int color = ((BufferedImage) ((ImageIcon) label.getIcon()).getImage()).getRGB(5, 5);
				found.append(label.getText()).append(color == PastSubmission.Status.APPROVED.color.getRGB() ? " green"
					: color == PastSubmission.Status.DENIED.color.getRGB() ? " red" : " yellow").append(", ");
			}
		});
		return found.toString();
	}

	@Test
	public void missingPartsAreShownAtTheTop() throws Exception
	{
		assertEquals("Webhook missing red, Loot Tracker green, Clan website off yellow, RuneProfile off yellow, ", setup());
		assertTrue(hasText(panel, "Copy the webhook link"));

		// Somebody else's plugin with the same first name does not count
		Plugin other = mock(Plugin.class);
		when(other.getName()).thenReturn("RuneProfile Extra");
		Plugin runeProfile = mock(Plugin.class);
		when(runeProfile.getName()).thenReturn("RuneProfile");
		when(plugins.getPlugins()).thenReturn(List.of(other, lootTracker, runeProfile));
		when(plugins.isPluginActive(other)).thenReturn(true);
		when(plugins.isPluginActive(lootTracker)).thenReturn(false);
		plugin.onPluginChanged(new PluginChanged(lootTracker, false));
		assertEquals("installed is not the same as on",
			"Webhook missing red, Loot Tracker off red, Clan website off yellow, RuneProfile off yellow, ", setup());
		render("setup-missing");

		when(config.trackDrops()).thenReturn(false);
		setting("trackDrops");
		assertTrue("nobody needs it without drops", setup().contains("Loot Tracker off yellow"));

		when(plugins.isPluginActive(lootTracker)).thenReturn(true);
		when(plugins.isPluginActive(runeProfile)).thenReturn(true);
		when(config.webhookUrl()).thenReturn("https://discord.com/api/webhooks/1/abc");
		when(config.updateList()).thenReturn(true);
		SwingUtilities.invokeAndWait(panel::onActivate);
		assertEquals("Webhook green, Loot Tracker green, Clan website green, RuneProfile green, ", setup());
		render("setup-fine");
	}

	/** The panel in a real but invisible window, because Swing only lays out again inside one. */
	private JFrame window;

	private void render(String name) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			if (window == null)
			{
				window = new JFrame();
				window.setUndecorated(true);
				window.add(panel);
				window.pack();
				window.setSize(225, 1200);
			}
			window.validate();
			int height = 20;
			for (Component c : panel.getComponents())
			{
				height += c.getPreferredSize().height + 8;
			}
			BufferedImage image = new BufferedImage(225, height, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = image.createGraphics();
			panel.paint(g);
			try
			{
				File file = new File("build/preview-" + name + ".png");
				file.getParentFile().mkdirs();
				ImageIO.write(image, "png", file);
			}
			catch (java.io.IOException e)
			{
				throw new IllegalStateException(e);
			}
		});
	}
}
