package com.sanitysubmissions;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.QuantityFormatter;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Downloads the clan's pinned values, members, ranks and bingo from its website. Only when the user
 * turned that on, and nothing about the user is sent.
 */
@Slf4j
@Singleton
class ClanWebsite
{
	private static final String API = "https://sanityosrs.com/api/";
	private static final Duration UPDATE_INTERVAL = Duration.ofMinutes(10);

	private static final Duration BINGO_NEWS = Duration.ofDays(7);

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

	private static class BingoEvent
	{
		private String name;
		@SerializedName("start_date")
		private String start;
		@SerializedName("end_date")
		private String end;

		private boolean isRunning(Instant now)
		{
			return !now.isBefore(parse(start)) && now.isBefore(parse(end));
		}

		/** A missing or unreadable date counts as never. */
		private static Instant parse(String date)
		{
			try
			{
				return ZonedDateTime.parse(date == null ? "" : date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
			}
			catch (DateTimeParseException e)
			{
				return Instant.MAX;
			}
		}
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
	/** By comparison name, so a member is there once for each registered name. */
	private volatile Map<String, Member> members = Map.of();
	private volatile Rank[] ranks = {};
	private volatile Set<String> bingoItems = Set.of();
	private volatile BingoEvent[] bingoEvents = {};

	/** Forgets what was downloaded, and gets it again if that is still turned on. */
	void reload(DropCatalog catalog)
	{
		members = Map.of();
		ranks = new Rank[0];
		bingoItems = Set.of();
		bingoEvents = new BingoEvent[0];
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
		download("bingo/drop_names", BingoItem[].class, items -> bingoItems = Arrays.stream(items)
			.filter(item -> item.name != null)
			.map(item -> DropCatalog.key(item.name))
			.collect(Collectors.toSet()));
		download("bingo/events", BingoEvent[].class, events -> bingoEvents = events);
	}

	/** Whether it is a main or alt name registered with the clan. The in-game clan list does not have every alt. */
	boolean isRegistered(String name)
	{
		return members.containsKey(Names.key(name));
	}

	/** Whether the item is on the bingo list and a bingo is running right now. */
	boolean countsForBingo(String itemName)
	{
		Instant now = Instant.now();
		return bingoItems.contains(DropCatalog.key(itemName))
			&& Arrays.stream(bingoEvents).anyMatch(event -> event.isRunning(now));
	}

	/** A line about the bingo that is running or starts within a week, or null. */
	@Nullable
	String bingoNews()
	{
		Instant now = Instant.now();
		for (BingoEvent event : bingoEvents)
		{
			Instant start = BingoEvent.parse(event.start);
			if (event.isRunning(now))
			{
				return event.name + " is running and ends in " + timeUntil(BingoEvent.parse(event.end), now) + ".";
			}
			if (now.isBefore(start) && start.isBefore(now.plus(BINGO_NEWS)))
			{
				return event.name + " starts in " + timeUntil(start, now) + ".";
			}
		}
		return null;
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
		http.newCall(new Request.Builder().url(API + path).build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Could not reach {}", path, e);
			}

			@Override
			public void onResponse(Call call, Response response) throws IOException
			{
				try (Response r = response)
				{
					T answer = r.isSuccessful() && r.body() != null ? gson.fromJson(r.body().charStream(), type) : null;
					// It may have been turned off while waiting
					if (answer != null && config.updateList())
					{
						done.accept(answer);
					}
				}
				catch (JsonParseException e)
				{
					log.debug("The answer from {} was not readable", path, e);
				}
			}
		});
	}
}
