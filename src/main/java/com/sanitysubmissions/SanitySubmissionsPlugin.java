package com.sanitysubmissions;

import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Provider;
import javax.swing.SwingUtilities;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.WorldType;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.MessageNode;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ResizeableChanged;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;
import net.runelite.http.api.item.ItemPrice;
import net.runelite.http.api.loottracker.LootRecordType;
import okhttp3.HttpUrl;

@Slf4j
@PluginDescriptor(
	name = "Sanity Submissions",
	description = "Helps Sanity clan members submit drops and personal best times to the clan Discord",
	tags = {"clan", "sanity", "drops", "personal best", "pb", "raids", "discord"}
)
public class SanitySubmissionsPlugin extends Plugin implements BingoTracker.Listener
{
	/** RuneLite puts its own name and version in front of it. */
	static final String USER_AGENT = "sanity-submissions";
	private static final String COMMAND = "submit";
	private static final String CHAT_TAG = "[Sanity] ";
	// For the normal beige chatbox
	private static final Color SANITY = new Color(0x0A4A8F);
	private static final Color APPROVED = new Color(0x0B6B2E);
	private static final Color DENIED = new Color(0xA31515);
	/** What replaces them on a transparent chatbox, where dark colors are hard to read. */
	private static final Map<Color, Color> BRIGHT = Map.of(
		SANITY, new Color(0x22D3EE),
		APPROVED, new Color(0x3DDC7F),
		DENIED, new Color(0xFF6060));
	private static final int MILLION = 1_000_000;

	private static final Pattern PET = Pattern.compile("^You (?:have a funny feeling like you|feel something weird sneaking)");
	private static final Pattern NEW_ITEM = Pattern.compile(
		"^(?:New item added to your collection log|Untradeable drop): (?<item>.+?)\\.?$");
	/** Pet and collection log messages come in several parts, and the loot itself may still follow. */
	private static final int SETTLE_TICKS = 5;
	/** The chat line about a drop is drawn slightly after it arrives, and the screenshot has to show it. */
	private static final int SCREENSHOT_DELAY_TICKS = 2;
	/** The same item from the same player inside this window, reported another way, is the same drop. */
	private static final int SAME_DROP_TICKS = 500;

	private static final int MAX_BYSTANDERS = 8;
	private static final int CLAN_NEWS_INTERVAL_TICKS = 10;

	/** Worlds with their own economy or progress, where drops and times do not count. */
	private static final EnumSet<WorldType> IGNORED_WORLDS = EnumSet.of(
		WorldType.SEASONAL, WorldType.TOURNAMENT_WORLD, WorldType.BETA_WORLD, WorldType.NOSAVE_MODE, WorldType.DEADMAN,
		WorldType.QUEST_SPEEDRUNNING);

	@Inject
	private Client client;
	@Inject
	private ClientThread clientThread;
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private ChatMessageManager chatMessageManager;
	@Inject
	private DrawManager drawManager;
	@Inject
	private ItemManager itemManager;
	@Inject
	private PluginManager pluginManager;
	@Inject
	private ScheduledExecutorService executor;
	@Inject
	private SanitySubmissionsConfig config;
	@Inject
	private ConfigManager settings;
	@Inject
	private PartyTracker party;
	@Inject
	private PartyService partyService;
	@Inject
	private DiscordSender sender;
	@Inject
	private ClanWebsite website;
	@Inject
	private OverlayManager overlayManager;
	@Inject
	private CodewordOverlay codewordOverlay;
	@Inject
	private HeadIconOverlay headIconOverlay;
	@Inject
	private Provider<BingoPanel> bingoPanels;
	@Inject
	private KillCounts killCounts;
	@Inject
	private PopUps popUps;
	@Inject
	private BingoTracker bingoTracker;
	@Inject
	private TeamIcons teamIcons;

	private DropCatalog catalog;
	private CompletionParser completions;
	private SubmissionPanel panel;
	private HistoryPanel history;
	private BingoPanel bingoPanel;
	private SetupPanel setupPanel;
	private NavigationButton navButton;

	/** Submissions without a screenshot yet, and the tick they were offered. */
	private final Map<Submission, Integer> awaitingScreenshot = new HashMap<>();
	/** Player and item to when it was offered. Used to spot the same drop reported twice. */
	private final Map<String, Offered> offered = new HashMap<>();
	private final Map<String, Integer> newItems = new HashMap<>();
	/** The newest item in the player's collection log, or -1 when it is not known yet. */
	private int lastLogItem = -1;
	private String lastLogName;
	private int lastLogTick;
	/** Said in the chat at the next tick, because there is no chat before the login. */
	private final Queue<PastSubmission> reviewed = new ConcurrentLinkedQueue<>();
	private int petTick = -1;
	private String petName;
	private String lastLootSource;
	private int lastLootTick;
	private boolean lootTrackerChecked;
	private boolean bingoAnnounced;

	@Value
	private static class Offered
	{
		int tick;
		boolean fromLoot;
	}

	@Provides
	SanitySubmissionsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SanitySubmissionsConfig.class);
	}

	@Override
	protected void startUp()
	{
		catalog = new DropCatalog();
		completions = new CompletionParser();
		bingoPanel = bingoPanels.get();
		bingoPanel.start();
		history = new HistoryPanel(website, config, settings, reviewed::add);
		history.start();
		setupPanel = new SetupPanel(pluginManager, config);
		panel = new SubmissionPanel(setupPanel, history, bingoPanel, catalog, config, this::submit, this::takeScreenshot,
			(name, answer) -> clientThread.invoke(() ->
			{
				boolean clan = isClanMember(name);
				SwingUtilities.invokeLater(() -> answer.accept(clan));
			}));
		navButton = NavigationButton.builder()
			.tooltip("Sanity Submissions")
			.icon(ImageUtil.loadImageResource(getClass(), "panel_icon.png"))
			.priority(8)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(codewordOverlay);
		overlayManager.add(headIconOverlay);
		website.reload(catalog);
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		overlayManager.remove(codewordOverlay);
		overlayManager.remove(headIconOverlay);
		bingoPanel.stop();
		history.stop();
		clientThread.invoke(() ->
		{
			forgetCharacter();
			teamIcons.shutDown();
		});
	}

	private void forgetCharacter()
	{
		party.reset();
		completions.reset();
		awaitingScreenshot.clear();
		offered.clear();
		newItems.clear();
		petTick = -1;
		petName = null;
		lastLootSource = null;
		lootTrackerChecked = false;
		bingoAnnounced = false;
		lastLogItem = -1;
		lastLogName = null;
		killCounts.reset();
		popUps.reset();
		bingoTracker.reset(this);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			website.update(catalog);
		}
		if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			// Tick counts restart at login, so nothing timed may carry over
			forgetCharacter();
		}
		if (event.getGameState() == GameState.HOPPING)
		{
			// The game sends these again, and that is not a kill or a new item
			killCounts.reset();
			lastLogItem = -1;
		}
	}

	@Subscribe
	public void onPluginChanged(PluginChanged event)
	{
		SwingUtilities.invokeLater(setupPanel::update);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (!event.getGroup().equals(SanitySubmissionsConfig.GROUP))
		{
			return;
		}
		SwingUtilities.invokeLater(setupPanel::update);
		if (event.getKey().equals("teamIcons") || event.getKey().equals("headIcons") || event.getKey().equals("updateList"))
		{
			clientThread.invoke(() -> bingoTracker.reset(this));
		}
		if (event.getKey().equals("updateList"))
		{
			website.reload(catalog);
			SwingUtilities.invokeLater(bingoPanel::reset);
			SwingUtilities.invokeLater(history::reset);
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		party.onTick();
		killCounts.onTick();
		popUps.onTick();
		if (lastLogItem < 0)
		{
			lastLogItem = client.getVarpValue(VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0);
		}
		if (!lootTrackerChecked)
		{
			lootTrackerChecked = true;
			warnWithoutLootTracker();
		}

		for (PastSubmission submission = reviewed.poll(); submission != null; submission = reviewed.poll())
		{
			say(submission.status, ": " + submission + "."
				+ (submission.reviewer == null ? "" : " Reviewed by " + submission.reviewer + "."));
			if (config.statusPopUp())
			{
				popUps.add(("pb".equals(submission.type) ? "Time " : "Drop ") + submission.status.text.toLowerCase(Locale.ROOT),
					Text.escapeJagex(submission.toString())
						+ (submission.reviewer == null ? "" : white("Reviewed by " + submission.reviewer)));
			}
		}

		int tick = client.getTickCount();
		if (tick % CLAN_NEWS_INTERVAL_TICKS == 0)
		{
			showClanNews();
		}
		awaitingScreenshot.entrySet().removeIf(entry ->
		{
			if (tick - entry.getValue() < SCREENSHOT_DELAY_TICKS)
			{
				return false;
			}
			Submission submission = entry.getKey();
			// The counter can go up just after the loot
			if (Names.same(submission.getRecipient(), party.selfName()))
			{
				submission.setKillCount(killCounts.of(submission.getSource(), entry.getValue()));
			}
			takeScreenshot(submission);
			return true;
		});

		if (petTick >= 0 && tick - petTick >= SETTLE_TICKS)
		{
			// The collection log line names a new pet, and is then not a second drop
			if (petName == null && !newItems.isEmpty())
			{
				petName = newItems.keySet().iterator().next();
				newItems.remove(petName);
			}
			if (petName == null && lastLogName != null && tick - lastLogTick <= SETTLE_TICKS * 2)
			{
				petName = lastLogName;
			}
			String name = petName == null ? "" : petName;
			petTick = -1;
			petName = null;
			offerDrop(party.selfName(), name, 0, lootSource(), false, true);
		}
		newItems.entrySet().removeIf(entry ->
		{
			if (tick - entry.getValue() < SETTLE_TICKS)
			{
				return false;
			}
			offerDrop(party.selfName(), entry.getKey(), 0, lootSource(), false, false);
			return true;
		});
	}

	/** Checked again and again, because the website may answer some time after the login. */
	private void showClanNews()
	{
		String name = party.selfName();
		String progress = website.rankProgress(name);
		SwingUtilities.invokeLater(() ->
		{
			panel.setRankProgress(progress);
			bingoPanel.setPlayer(name);
			history.setPlayer(name);
		});

		website.updateOldBingo();
		if (config.tilePopUp() || config.tileMessages() || config.teamIcons() || config.headIcons())
		{
			bingoTracker.update(this);
		}
		String bingo = bingoAnnounced ? null : website.bingoNews();
		if (bingo != null)
		{
			bingoAnnounced = true;
			say(bingo);
		}
	}

	/** Own drops are read from the Loot Tracker's events. RuneLite does not allow declaring that it is needed. */
	private void warnWithoutLootTracker()
	{
		if (config.trackDrops() && !SetupPanel.hasLootTracker(pluginManager))
		{
			say("Turn on RuneLite's Loot Tracker plugin, or your drops will not be noticed.");
		}
	}

	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		if (event.getType() != LootRecordType.NPC && event.getType() != LootRecordType.EVENT)
		{
			return;
		}
		// The PvP loot chest holds other players' items
		if (event.getName().equals("Loot Chest"))
		{
			return;
		}
		lastLootSource = event.getName();
		lastLootTick = client.getTickCount();

		for (ItemStack stack : event.getItems())
		{
			int id = itemManager.canonicalize(stack.getId());
			long price = priceOf(id) * stack.getQuantity();
			offerDrop(party.selfName(), itemManager.getItemComposition(id).getName(), price, event.getName(), true, false);
		}
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		String message = CompletionParser.plain(event.getMessage());
		if (event.getType() == ChatMessageType.CLAN_MESSAGE)
		{
			LootMessage.fromClan(message).ifPresent(this::onLootMessage);
			return;
		}
		if (event.getType() != ChatMessageType.GAMEMESSAGE
			&& event.getType() != ChatMessageType.SPAM
			&& event.getType() != ChatMessageType.FRIENDSCHATNOTIFICATION)
		{
			return;
		}

		completions.onMessage(event.getMessage(), client.getTickCount()).ifPresent(this::onCompletion);

		Raid raid = party.recentRaid();
		if (raid != null)
		{
			LootMessage.fromRaid(message, raid).ifPresent(this::onLootMessage);
		}

		if (PET.matcher(message).find())
		{
			petTick = client.getTickCount();
		}
		Matcher newItem = NEW_ITEM.matcher(message);
		if (newItem.find())
		{
			onNewItem(newItem.group("item"));
		}
	}

	/** Reported by the chat, by the collection log itself, or by both. */
	private void onNewItem(String name)
	{
		boolean known = newItems.keySet().stream().anyMatch(item -> DropCatalog.key(item).equals(DropCatalog.key(name)));
		if (!known && (catalog.find(name) != null || website.countsForBingo(name)))
		{
			newItems.put(name, client.getTickCount());
		}
	}

	/** Also works for players who turned off the game's messages about the collection log. */
	private void onLogItem(int itemId)
	{
		int before = lastLogItem;
		lastLogItem = itemId;
		// At login the game first sends nothing, and then the item that was already the newest
		if (before > 0 && itemId > 0 && itemId != before)
		{
			lastLogName = itemManager.getItemComposition(itemManager.canonicalize(itemId)).getName();
			lastLogTick = client.getTickCount();
			onNewItem(lastLogName);
		}
	}

	@Override
	public void onTeams(@Nullable BingoTeams teams)
	{
		teamIcons.show(config.teamIcons() || config.headIcons() ? teams : null, config.teamIcons());
	}

	@Override
	public void onTileDone(BingoTeams teams, BingoTeams.Team team, BingoTeams.Tile tile, int tilesDone, int level)
	{
		boolean own = team.has(party.selfName());
		if (config.tileMessages())
		{
			say((own ? "Your team" : team.name) + " finished " + tile.name + " (" + tilesDone + "/" + teams.tileCount + ")."
				+ (level > 0 ? " Level " + level + " is done." : ""));
		}
		if (own && config.tilePopUp())
		{
			popUps.add(level > 0 ? "Level " + level + " complete" : "Bingo tile complete",
				Text.escapeJagex(tile.name) + white(tilesDone + " of " + teams.tileCount + " tiles"));
		}
	}

	/** Under the first line of a pop-up, like the game does it. */
	private static String white(String text)
	{
		return "<br><br><col=ffffff>" + Text.escapeJagex(text) + "</col>";
	}

	@Subscribe
	public void onScriptCallbackEvent(ScriptCallbackEvent event)
	{
		teamIcons.onScriptCallbackEvent(event);
	}

	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		teamIcons.onScriptPreFired(event);
	}

	@Subscribe
	public void onScriptPostFired(ScriptPostFired event)
	{
		teamIcons.onScriptPostFired(event);
	}

	/** Someone is named as receiving an item. The player's own loot is picked up when it is opened. */
	private void onLootMessage(LootMessage loot)
	{
		if (Names.same(loot.getPlayer(), party.selfName()))
		{
			if (petTick >= 0)
			{
				petName = loot.getItem();
			}
			return;
		}

		Raid raid = party.recentRaid();
		boolean onTeam = raid != null
			&& party.raidTeam(raid).stream().anyMatch(name -> Names.same(name, loot.getPlayer()));
		if (config.teammateDrops() && onTeam && isClanMember(loot.getPlayer()))
		{
			offerDrop(loot.getPlayer(), loot.getItem(), priceByName(loot.getItem()), raid.getGameName(), false, false);
		}
	}

	private void offerDrop(String recipient, String itemName, long price, String source, boolean fromLoot, boolean isPet)
	{
		if (!config.trackDrops() || ignoredWorld())
		{
			return;
		}
		DropCatalog.Entry entry = catalog.find(itemName);
		boolean worthIt = entry != null || isPet || price >= Math.round(config.minimumValue() * MILLION);
		boolean onBingoList = website.countsForBingo(itemName);
		if (!worthIt && !onBingoList)
		{
			return;
		}

		String name = entry != null ? entry.getName() : itemName;
		int tick = client.getTickCount();
		String key = Names.key(recipient) + "|" + DropCatalog.key(name);
		Offered earlier = offered.get(key);
		offered.put(key, new Offered(tick, fromLoot));
		// Two loot events are two drops. Anything else repeated this soon is one drop reported twice.
		if (earlier != null && tick - earlier.tick <= SAME_DROP_TICKS && !(fromLoot && earlier.fromLoot))
		{
			return;
		}

		Submission drop = new Submission(Submission.Type.DROP, source);
		drop.setRecipient(recipient);
		drop.setItem(name);
		// The clan rounds up to whole millions
		int market = (int) Math.min(Submission.MAX_VALUE, (price + MILLION - 1) / MILLION);
		drop.setValue(Math.max(market, entry == null ? 0 : entry.getValue()));
		boolean bingo = !config.bingoCodeword().trim().isEmpty() || website.isBingoRunning();
		drop.setBingo(bingo && website.canBeBingoItem(name));
		fillTeam(drop, recipient, source);

		boolean own = Names.same(recipient, party.selfName());
		offer(drop, own && config.openPanel());
		String share = drop.nonClannies() > 0
			? " Team of " + drop.teamSize() + ", " + drop.nonClannies() + " not in the clan."
			: "";
		if (drop.getOtherTeam() != null)
		{
			share += " Your party is different, so choose who was there.";
		}
		if (drop.isBingo())
		{
			share += " Bingo drop is ticked, so untick it if this is not for the bingo.";
		}
		say((own ? "Drop to submit: " : recipient + " got a drop: ") + (name.isEmpty() ? "a pet" : name) + "." + share
			+ " Check it in the side panel" + (own ? "." : ", in case they do not submit it."));
	}

	private void fillTeam(Submission drop, String recipient, String source)
	{
		Raid raid = Raid.in(source);
		List<String> names = raid != null ? party.raidTeam(raid) : party.fightTeam(source);
		// In a raid or a private boss room everyone there took part. In the open world, strangers
		// at the same boss usually did not, so they start unticked.
		boolean everyone = raid != null || client.getTopLevelWorldView().isInstance();
		for (String name : names)
		{
			boolean clan = isClanMember(name);
			drop.getTeam().add(new Teammate(name, clan, raid != null ? Teammate.Seen.RAID : Teammate.Seen.FIGHT,
				everyone || clan || Names.same(name, recipient)));
		}
		if (raid == null)
		{
			addClanmatesNearby(drop);
			offerParty(drop);
		}
	}

	/** Clanmates who were close but not seen fighting. Unticked, so the user can add them with one click. */
	private void addClanmatesNearby(Submission drop)
	{
		party.playersNearby().stream()
			.filter(name -> drop.getTeam().stream().noneMatch(t -> Names.same(t.getName(), name)))
			.filter(this::isClanMember)
			.limit(MAX_BYSTANDERS)
			.forEach(name -> drop.getTeam().add(new Teammate(name, true, Teammate.Seen.NEARBY, false)));
	}

	/** Lets the user choose when RuneLite's party is not the same as the players who were fighting. */
	private void offerParty(Submission drop)
	{
		List<Teammate> members = new ArrayList<>();
		members.add(new Teammate(party.selfName(), isClanMember(party.selfName()), Teammate.Seen.PARTY, true));
		for (PartyMember member : partyService.getMembers())
		{
			String name = Names.clean(member.getDisplayName());
			if (member.isLoggedIn() && !name.isEmpty() && members.stream().noneMatch(t -> Names.same(t.getName(), name)))
			{
				members.add(new Teammate(name, isClanMember(name), Teammate.Seen.PARTY, true));
			}
		}
		if (members.size() > 1 && !includedNames(members).equals(includedNames(drop.getTeam())))
		{
			drop.setOtherTeam(members);
		}
	}

	private static Set<String> includedNames(List<Teammate> team)
	{
		return team.stream().filter(Teammate::isIncluded).map(t -> Names.key(t.getName())).collect(Collectors.toSet());
	}

	private void onCompletion(Completion completion)
	{
		List<String> names;
		if (completion.getRaid() != null)
		{
			names = party.completeRaid(completion.getRaid(), completion.getTeamSize());
		}
		else
		{
			names = List.of(party.selfName());
		}

		Submission time = new Submission(Submission.Type.PB, completion.getBoss());
		time.setTime(completion.getTime());
		time.setNewPersonalBest(completion.isNewPersonalBest());
		time.setStatedTeamSize(completion.getTeamSize());
		if (completion.getRaid() == Raid.TOA)
		{
			time.setNote("Raid level " + client.getVarbitValue(VarbitID.TOA_CLIENT_RAID_LEVEL));
		}
		for (String name : names)
		{
			time.getTeam().add(new Teammate(name, isClanMember(name), Teammate.Seen.RAID, true));
		}

		if (ignoredWorld() || !wantsTime(time))
		{
			return;
		}
		offer(time, false);
		String team = time.scale() == 1 ? "" : " with " + time.teamNames();
		if (time.teamSize() == time.scale())
		{
			say(time.getSource() + " " + time.getTime() + team + ". Type ::" + COMMAND + " to submit it.");
		}
		else
		{
			say(time.getSource() + " " + time.getTime() + ". Check the team in the side panel to submit it.");
		}
	}

	private boolean wantsTime(Submission time)
	{
		if (time.scale() > 1)
		{
			// The bot only takes times where everyone is a member. Alts are submitted by hand.
			return config.teamTimes() && time.nonClannies() == 0;
		}
		switch (config.soloTimes())
		{
			case ALL:
				return true;
			case NEW_PB:
				return time.isNewPersonalBest();
			default:
				return false;
		}
	}

	private void offer(Submission submission, boolean openPanel)
	{
		awaitingScreenshot.put(submission, client.getTickCount());
		SwingUtilities.invokeLater(() ->
		{
			panel.add(submission);
			if (openPanel)
			{
				panel.showSubmissions();
				clientToolbar.openPanel(navButton);
			}
		});
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if (!event.getCommand().equalsIgnoreCase(COMMAND))
		{
			return;
		}
		SwingUtilities.invokeLater(() ->
		{
			Submission newest = panel.newest();
			if (newest == null)
			{
				say("There is nothing to submit.");
			}
			else if (newest.getType() == Submission.Type.PB && newest.problem() == null)
			{
				submit(newest);
			}
			else
			{
				// Drops carry points, so they are always checked first
				panel.showSubmissions();
				clientToolbar.openPanel(navButton);
			}
		});
	}

	/** Runs on the Swing thread. */
	private void submit(Submission submission)
	{
		if (submission.problem() != null || panel.isSending(submission))
		{
			return;
		}
		HttpUrl webhook = DiscordSender.webhook(config.webhookUrl());
		if (webhook == null)
		{
			String error = "Add the clan's webhook link in the plugin settings first.";
			panel.setSending(submission, false, error);
			say(error);
			return;
		}

		panel.setSending(submission, true, null);
		clientThread.invoke(() ->
		{
			String submitter = party.selfName();
			SwingUtilities.invokeLater(() -> sender.send(webhook, submission, submitter, error ->
				SwingUtilities.invokeLater(() -> onSent(submission, error))));
		});
	}

	private void onSent(Submission submission, @Nullable String error)
	{
		if (error != null)
		{
			panel.setSending(submission, false, error);
			say("Not submitted. " + error);
			return;
		}
		panel.remove(submission);
		history.loadAfterSending();
		say("Sent. Press the green button under the bot's message in Discord to finish.");
	}

	private void takeScreenshot(Submission submission)
	{
		drawManager.requestNextFrameListener((Image frame) -> executor.execute(() ->
		{
			try
			{
				BufferedImage image = ImageUtil.bufferedImageFromImage(frame);
				submission.setScreenshot(Screenshot.of(image));
				SwingUtilities.invokeLater(() -> panel.refresh(submission));
			}
			catch (IOException e)
			{
				log.warn("Could not save the screenshot", e);
			}
		}));
	}

	/** Where a pet or log item came from: the raid just done, or the last thing looted. */
	private String lootSource()
	{
		Raid raid = party.recentRaid();
		if (raid != null)
		{
			return raid.getGameName();
		}
		boolean recent = lastLootSource != null && client.getTickCount() - lastLootTick <= SETTLE_TICKS * 2;
		return recent ? lastLootSource : "Unknown source";
	}

	/** Untradeable pieces have no price in RuneLite, so they get their share of the finished item. */
	private long priceOf(int id)
	{
		switch (id)
		{
			case ItemID.NOXIOUS_HALBERD_PART_1:
			case ItemID.NOXIOUS_HALBERD_PART_2:
			case ItemID.NOXIOUS_HALBERD_PART_3:
				return itemManager.getItemPrice(ItemID.NOXIOUS_HALBERD) / 3;
			case ItemID.SOULREAPER_AXE_HEAD:
			case ItemID.SOULREAPER_AXE_EYE:
			case ItemID.SOULREAPER_AXE_STAFF:
			case ItemID.SOULREAPER_AXE_LURE:
				return itemManager.getItemPrice(ItemID.SOULREAPER) / 4;
			// The other parts of these rings cost next to nothing
			case ItemID.ULTOR_VESTIGE:
				return itemManager.getItemPrice(ItemID.ULTOR_RING);
			case ItemID.VENATOR_VESTIGE:
				return itemManager.getItemPrice(ItemID.VENATOR_RING);
			case ItemID.MAGUS_VESTIGE:
				return itemManager.getItemPrice(ItemID.MAGUS_RING);
			case ItemID.BELLATOR_VESTIGE:
				return itemManager.getItemPrice(ItemID.BELLATOR_RING);
			case ItemID.MOKHAIOTL_CLOTH:
				return Math.max(0, itemManager.getItemPrice(ItemID.CONFLICTION_GAUNTLETS)
					- itemManager.getItemPrice(ItemID.ZENYTE_BRACELET_ENCHANTED)
					- 10_000 * itemManager.getItemPrice(ItemID.DEMON_TEAR));
			default:
				return itemManager.getItemPrice(id);
		}
	}

	private long priceByName(String itemName)
	{
		return itemManager.search(itemName).stream()
			.filter(item -> DropCatalog.key(item.getName()).equals(DropCatalog.key(itemName)))
			.map(ItemPrice::getId)
			.mapToLong(itemManager::getItemPrice)
			.max()
			.orElse(0);
	}

	private boolean isClanMember(String name)
	{
		ClanSettings clan = client.getClanSettings();
		return clan != null && clan.findMember(Names.clean(name)) != null || website.isRegistered(name);
	}

	private boolean ignoredWorld()
	{
		return client.getWorldType().stream().anyMatch(IGNORED_WORLDS::contains);
	}

	private void say(String text)
	{
		say(null, text);
	}

	/** The text can start with a status, in green or red. */
	private void say(@Nullable PastSubmission.Status status, String text)
	{
		clientThread.invoke(() ->
		{
			ChatMessageBuilder message = new ChatMessageBuilder().append(SANITY, CHAT_TAG);
			if (status != null)
			{
				message.append(status == PastSubmission.Status.APPROVED ? APPROVED : DENIED, status.text);
			}
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(colorForChatbox(message.append(ChatColorType.NORMAL).append(text).build()))
				.build());
		});
	}

	private String colorForChatbox(String message)
	{
		boolean transparent = client.isResized() && client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY) != 0;
		for (Map.Entry<Color, Color> color : BRIGHT.entrySet())
		{
			String dark = ColorUtil.colorTag(color.getKey());
			String bright = ColorUtil.colorTag(color.getValue());
			message = transparent ? message.replace(dark, bright) : message.replace(bright, dark);
		}
		return message;
	}

	/** RuneLite only adjusts its own colors when the chatbox changes, so this does it for the plugin's lines. */
	private void recolorChat()
	{
		// Later, because the game may still be changing it
		clientThread.invokeLater(() ->
		{
			for (MessageNode line : client.getMessages())
			{
				String message = line.getRuneLiteFormatMessage();
				if (line.getType() == ChatMessageType.CONSOLE && message != null && message.contains(">" + CHAT_TAG + "<"))
				{
					line.setRuneLiteFormatMessage(colorForChatbox(message));
				}
			}
			client.refreshChat();
		});
	}

	@Subscribe
	public void onResizeableChanged(ResizeableChanged event)
	{
		recolorChat();
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (event.getVarbitId() == VarbitID.CHATBOX_TRANSPARENCY)
		{
			recolorChat();
		}
		if (event.getVarbitId() == -1)
		{
			killCounts.onChanged(event.getVarpId(), event.getValue());
			if (event.getVarpId() == VarPlayerID.COLLECTION_OVERVIEW_LAST_ITEM0)
			{
				onLogItem(event.getValue());
			}
		}
	}
}
