package com.sanitysubmissions;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.QuantityFormatter;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Downloads the clan's pinned values, members, ranks and bingo from its website, and what the user
 * submitted before. Only when the user turned that on. Their name is all that is sent about them.
 */
@Slf4j
@Singleton
class ClanWebsite
{
	private static final String API = "https://sanityosrs.com/api/";
	/** What fits on a line of chat. The website makes its icons this size. */
	private static final int MAX_ICON_WIDTH = 19;
	private static final int MAX_ICON_HEIGHT = 13;
	private static final String WIKI_IMAGES = "https://oldschool.runescape.wiki/images/";
	private static final Duration UPDATE_INTERVAL = Duration.ofMinutes(10);

	private static final Duration BINGO_NEWS = Duration.ofDays(7);
	/** Teams gather before the start, so their icons are there an hour early. */
	private static final Duration BINGO_WARM_UP = Duration.ofHours(1);

	// The field names in these classes are the website's

	private static class Member
	{
		private String mainRSN;
		private String altRSN;
		private String alt2RSN;
		private int points;
		private int rankId;
		private int diaryPoints;
		private int masterDiaryPoints;
	}

	private static class BingoItem
	{
		private String name;
	}

	private static class Rank
	{
		private int id;
		private String name;
		private int pointRequirement;
		private int diaryPointRequirement;
		private int masterDiaryRequirement;
	}

	private static class Ranks
	{
		private Rank[] data;
	}

	@Inject
	private OkHttpClient http;
	@Inject
	private Gson gson;
	@Inject
	private SanitySubmissionsConfig config;

	private Instant lastUpdate = Instant.EPOCH;
	volatile Instant lastBingoUpdate = Instant.EPOCH;
	/** By comparison name, so a member is there once for each registered name. */
	private volatile Map<String, Member> members = Map.of();
	private volatile Rank[] ranks = {};
	private volatile Set<String> bingoItems = Set.of();
	private volatile BingoBoard.Event[] bingoEvents = {};

	/** Forgets what was downloaded, and gets it again if that is still turned on. */
	void reload(DropCatalog catalog)
	{
		members = Map.of();
		ranks = new Rank[0];
		bingoItems = Set.of();
		bingoEvents = new BingoBoard.Event[0];
		lastUpdate = Instant.EPOCH;
		update(catalog);
	}

	/** Skipped when the last update was moments ago. */
	void update(DropCatalog catalog)
	{
		if (!config.updateList() || Duration.between(lastUpdate, Instant.now()).compareTo(UPDATE_INTERVAL) < 0)
		{
			return;
		}
		lastUpdate = Instant.now();
		download("plugin/drops", DropCatalog.Entry[].class, drops -> catalog.update(Arrays.asList(drops)));
		download("users", Member[].class, users ->
		{
			Map<String, Member> byName = new HashMap<>();
			for (Member user : users)
			{
				byName.put(Names.key(user.mainRSN), user);
				byName.put(Names.key(user.altRSN), user);
				byName.put(Names.key(user.alt2RSN), user);
			}
			byName.remove("");
			members = byName;
		});
		download("ranks", Ranks.class, answer -> ranks = answer.data == null ? new Rank[0] : answer.data);
		updateBingo();
	}

	/** The bingo's items and dates can change while someone stays logged in for hours. */
	void updateOldBingo()
	{
		if (config.updateList() && Duration.between(lastBingoUpdate, Instant.now()).compareTo(UPDATE_INTERVAL) >= 0)
		{
			updateBingo();
		}
	}

	void updateBingo()
	{
		lastBingoUpdate = Instant.now();
		download("bingo/drop_names", BingoItem[].class, items -> bingoItems = Arrays.stream(items)
			.filter(item -> item.name != null)
			.map(item -> DropCatalog.key(item.name))
			.filter(key -> !key.isEmpty())
			.collect(Collectors.toSet()));
		download("bingo/events", BingoBoard.Event[].class, events -> bingoEvents = events);
	}

	/** Whether it is a main or alt name registered with the clan. The in-game clan list does not have every alt. */
	boolean isRegistered(String name)
	{
		return members.containsKey(Names.key(name));
	}

	boolean isBingoRunning()
	{
		Instant now = Instant.now();
		return Arrays.stream(bingoEvents).anyMatch(event -> event.isRunning(now));
	}

	/** The bingo that is running or starts within an hour, or null. */
	@Nullable
	BingoBoard.Event currentBingo()
	{
		Instant now = Instant.now();
		return Arrays.stream(bingoEvents).filter(event -> event.isRunning(now)).findFirst()
			.or(() -> Arrays.stream(bingoEvents).filter(event -> event.isRunning(now.plus(BINGO_WARM_UP))).findFirst())
			.orElse(null);
	}

	/** Whether the item is on the bingo list and a bingo is running right now. */
	boolean countsForBingo(String itemName)
	{
		return bingoItems.contains(DropCatalog.key(itemName)) && isBingoRunning();
	}

	/**
	 * False when the bingo list is known and has nothing like it. "Avernic defender hilt" can be on it
	 * as "Avernic Defender", and "Virtus mask" once for each boss. The bot then asks which one it is.
	 */
	boolean canBeBingoItem(String itemName)
	{
		String key = DropCatalog.key(itemName);
		return bingoItems.isEmpty()
			|| bingoItems.stream().anyMatch(listed -> listed.startsWith(key) || key.startsWith(listed));
	}

	/** A line about the bingo that is running or starts within a week, or null. */
	@Nullable
	String bingoNews()
	{
		Instant now = Instant.now();
		for (BingoBoard.Event event : bingoEvents)
		{
			Instant start = BingoBoard.Event.parse(event.start);
			if (event.isRunning(now))
			{
				return event.name + " is running and ends in " + timeUntil(BingoBoard.Event.parse(event.end), now) + ".";
			}
			if (now.isBefore(start) && start.isBefore(now.plus(BINGO_NEWS)))
			{
				return event.name + " starts in " + timeUntil(start, now) + ".";
			}
		}
		return null;
	}

	/** When a bingo starts or ends, for above its board. */
	static String describe(BingoBoard.Event event)
	{
		Instant now = Instant.now();
		Instant start = BingoBoard.Event.parse(event.start);
		Instant end = BingoBoard.Event.parse(event.end);
		if (start.equals(Instant.MAX) || end.equals(Instant.MAX))
		{
			return "No dates set yet";
		}
		return now.isBefore(start) ? "Starts in " + timeUntil(start, now)
			: now.isBefore(end) ? "Ends in " + timeUntil(end, now)
			: "Ended " + DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH).withZone(ZoneOffset.UTC).format(end);
	}

	/** The board of a bingo, or of the running or last one without an id. The answer is null when that failed. */
	void bingo(@Nullable Integer eventId, Consumer<BingoBoard> done)
	{
		request(API + "plugin/bingo" + (eventId == null ? "" : "?event_id=" + eventId),
			body -> gson.fromJson(body.charStream(), BingoBoard.class), done);
	}

	/** Who is on which team and what they finished. The answer is null when that failed. */
	void bingoTeams(int eventId, Consumer<BingoTeams> done)
	{
		request(API + "plugin/bingo/teams?event_id=" + eventId, body ->
		{
			BingoTeams bingo = gson.fromJson(body.charStream(), BingoTeams.class);
			if (bingo != null && bingo.teams != null)
			{
				bingo.teams.forEach(team -> team.picture = readIcon(team.icon));
			}
			return bingo;
		}, done);
	}

	@Nullable
	static BufferedImage readIcon(@Nullable String base64)
	{
		if (base64 == null)
		{
			return null;
		}
		try
		{
			BufferedImage icon;
			synchronized (ImageIO.class)
			{
				icon = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
			}
			return icon == null || icon.getWidth() > MAX_ICON_WIDTH || icon.getHeight() > MAX_ICON_HEIGHT ? null : icon;
		}
		catch (IOException | IllegalArgumentException e)
		{
			log.debug("Could not read a team icon", e);
			return null;
		}
	}

	/** What this player submitted before, newest first. The answer is null when that failed. */
	void submissions(String name, Consumer<PastSubmission[]> done)
	{
		request(HttpUrl.get(API + "plugin/submissions").newBuilder().addQueryParameter("rsn", name).build().toString(),
			body -> gson.fromJson(body.charStream(), PastSubmission[].class), done);
	}

	/** The picture on a bingo tile, or null. They are links to the OSRS wiki, and other hosts are refused. */
	void picture(String url, Consumer<BufferedImage> done)
	{
		if (url.startsWith(WIKI_IMAGES))
		{
			request(url, body ->
			{
				synchronized (ImageIO.class)
				{
					return ImageIO.read(body.byteStream());
				}
			}, done);
		}
	}

	private static String timeUntil(Instant then, Instant now)
	{
		long hours = Math.round(Duration.between(now, then).toMinutes() / 60.0);
		long amount = hours < 24 ? hours : Math.round(hours / 24.0);
		return amount == 0 ? "less than an hour" : amount + (hours < 24 ? " hour" : " day") + (amount == 1 ? "" : "s");
	}

	/** The player's points and what the next rank takes, or null when that is not known. */
	@Nullable
	String rankProgress(String name)
	{
		Member member = members.get(Names.key(name));
		if (member == null || ranks.length == 0)
		{
			return null;
		}
		String current = QuantityFormatter.formatNumber(member.points) + " points. ";
		Rank next = Arrays.stream(ranks).filter(rank -> rank.id == member.rankId + 1).findFirst().orElse(null);
		if (next == null)
		{
			return current + "You have the highest rank.";
		}

		List<String> missing = new ArrayList<>();
		if (member.points < next.pointRequirement)
		{
			int points = next.pointRequirement - member.points;
			missing.add(QuantityFormatter.formatNumber(points) + (points == 1 ? " more point" : " more points"));
		}
		// Either one of the two diary requirements is enough
		if (member.diaryPoints < next.diaryPointRequirement && member.masterDiaryPoints < next.masterDiaryRequirement)
		{
			missing.add(String.format("%d diary points (you have %d) or %d master diaries (you have %d)",
				next.diaryPointRequirement, member.diaryPoints, next.masterDiaryRequirement, member.masterDiaryPoints));
		}
		return current + "Next rank " + next.name + (missing.isEmpty() ? "." : ": " + String.join(" and ", missing) + ".");
	}

	private <T> void download(String path, Class<T> type, Consumer<T> done)
	{
		request(API + path, body -> gson.fromJson(body.charStream(), type), answer ->
		{
			if (answer != null)
			{
				done.accept(answer);
			}
		});
	}

	private interface Reader<T>
	{
		T read(ResponseBody body) throws IOException;
	}

	/** Gives null when there is no usable answer, and nothing at all when the website was turned off meanwhile. */
	private <T> void request(String url, Reader<T> reader, Consumer<T> done)
	{
		http.newCall(new Request.Builder().url(url).header("User-Agent", SanitySubmissionsPlugin.USER_AGENT).build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Could not reach {}", url, e);
				finish(null);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				T answer = null;
				try (Response r = response)
				{
					answer = r.isSuccessful() && r.body() != null ? reader.read(r.body()) : null;
				}
				catch (IOException | JsonParseException e)
				{
					log.debug("The answer from {} was not readable", url, e);
				}
				finish(answer);
			}

			private void finish(@Nullable T answer)
			{
				if (config.updateList())
				{
					done.accept(answer);
				}
			}
		});
	}
}
