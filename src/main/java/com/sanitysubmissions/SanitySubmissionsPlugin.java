package com.sanitysubmissions;

import com.google.inject.Provides;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.WorldType;
import net.runelite.api.clan.ClanSettings;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.plugins.loottracker.LootTrackerPlugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.http.api.item.ItemPrice;
import net.runelite.http.api.loottracker.LootRecordType;
import okhttp3.HttpUrl;

@Slf4j
@PluginDescriptor(
	name = "Sanity Submissions",
	description = "Helps Sanity clan members submit drops and personal best times to the clan Discord",
	tags = {"clan", "sanity", "drops", "personal best", "pb", "raids", "discord"}
)
public class SanitySubmissionsPlugin extends Plugin
{
	private static final String COMMAND = "submit";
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
		WorldType.SEASONAL, WorldType.TOURNAMENT_WORLD, WorldType.BETA_WORLD, WorldType.NOSAVE_MODE, WorldType.DEADMAN);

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

	private DropCatalog catalog;
	private CompletionParser completions;
	private SubmissionPanel panel;
	private NavigationButton navButton;

	/** Submissions without a screenshot yet, and the tick they were offered. */
	private final Map<Submission, Integer> awaitingScreenshot = new HashMap<>();
	/** Player and item to when it was offered. Used to spot the same drop reported twice. */
	private final Map<String, Offered> offered = new HashMap<>();
	private final Map<String, Integer> newItems = new HashMap<>();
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
		panel = new SubmissionPanel(catalog, config, this::submit, this::takeScreenshot,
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
		website.reload(catalog);
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		overlayManager.remove(codewordOverlay);
		clientThread.invoke(this::forgetCharacter);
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
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (event.getGroup().equals(SanitySubmissionsConfig.GROUP) && event.getKey().equals("updateList"))
		{
			website.reload(catalog);
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		party.onTick();
		if (!lootTrackerChecked)
		{
			lootTrackerChecked = true;
			warnWithoutLootTracker();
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
			takeScreenshot(entry.getKey());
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
		String progress = website.rankProgress(party.selfName());
		SwingUtilities.invokeLater(() -> panel.setRankProgress(progress));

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
		boolean active = pluginManager.getPlugins().stream()
			.anyMatch(plugin -> plugin instanceof LootTrackerPlugin && pluginManager.isPluginActive(plugin));
		if (config.trackDrops() && !active)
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
			long price = itemManager.getItemPrice(id) * stack.getQuantity();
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
		if (newItem.find() && (catalog.find(newItem.group("item")) != null || website.countsForBingo(newItem.group("item"))))
		{
			newItems.put(newItem.group("item"), client.getTickCount());
		}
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
		// Offered only for the bingo, so there is no other reason to submit it
		drop.setBingo(onBingoList && !worthIt);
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
		if (onBingoList && worthIt)
		{
			share += " It is on the bingo list, so tick Bingo drop if you are playing.";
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
			drop.getTeam().add(new Teammate(name, clan, everyone || clan || Names.same(name, recipient)));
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
			.forEach(name -> drop.getTeam().add(new Teammate(name, true, false)));
	}

	/** Lets the user choose when RuneLite's party is not the same as the players who were fighting. */
	private void offerParty(Submission drop)
	{
		List<Teammate> members = new ArrayList<>();
		members.add(new Teammate(party.selfName(), isClanMember(party.selfName()), true));
		for (PartyMember member : partyService.getMembers())
		{
			String name = Names.clean(member.getDisplayName());
			if (member.isLoggedIn() && !name.isEmpty() && members.stream().noneMatch(t -> Names.same(t.getName(), name)))
			{
				members.add(new Teammate(name, isClanMember(name), true));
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
			time.getTeam().add(new Teammate(name, isClanMember(name), true));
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
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(new ChatMessageBuilder()
				.append(ChatColorType.HIGHLIGHT)
				.append("[Sanity] ")
				.append(ChatColorType.NORMAL)
				.append(text)
				.build())
			.build());
	}
}
