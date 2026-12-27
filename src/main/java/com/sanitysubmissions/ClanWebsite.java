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
import java.util.Arrays;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Downloads the clan's pinned values, registered names and bingo from its website. Only when the
 * user turned that on, and nothing about the user is sent.
 */
@Slf4j
@Singleton
class ClanWebsite
{
	private static final String API = "https://sanityosrs.com/api/";
	private static final Duration UPDATE_INTERVAL = Duration.ofMinutes(10);

	// The field names in these three are the website's

	private static class Member
	{
		private String mainRSN;
		private String altRSN;
		private String alt2RSN;
	}

	private static class BingoItem
	{
		private String name;
	}

	private static class BingoEvent
	{
		@SerializedName("start_date")
		private String start;
		@SerializedName("end_date")
		private String end;

		private boolean isRunning(Instant now)
		{
			try
			{
				return start != null && end != null && !now.isBefore(parse(start)) && !now.isAfter(parse(end));
			}
			catch (DateTimeParseException e)
			{
				return false;
			}
		}

		private static Instant parse(String date)
		{
			return ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
		}
	}

	@Inject
	private OkHttpClient http;
	@Inject
	private Gson gson;
	@Inject
	private SanitySubmissionsConfig config;

	private Instant lastUpdate = Instant.EPOCH;
	private volatile Set<String> members = Set.of();
	private volatile Set<String> bingoItems = Set.of();
	private volatile BingoEvent[] bingoEvents = {};

	/** Forgets what was downloaded, and gets it again if that is still turned on. */
	void reload(DropCatalog catalog)
	{
		members = Set.of();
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
		download("users", Member[].class, users -> members = Arrays.stream(users)
			.flatMap(user -> Stream.of(Names.key(user.mainRSN), Names.key(user.altRSN), Names.key(user.alt2RSN)))
			.filter(name -> !name.isEmpty())
			.collect(Collectors.toSet()));
		download("bingo/drop_names", BingoItem[].class, items -> bingoItems = Arrays.stream(items)
			.filter(item -> item.name != null)
			.map(item -> DropCatalog.key(item.name))
			.collect(Collectors.toSet()));
		download("bingo/events", BingoEvent[].class, events -> bingoEvents = events);
	}

	/** Whether it is a main or alt name registered with the clan. The in-game clan list does not have every alt. */
	boolean isRegistered(String name)
	{
		return members.contains(Names.key(name));
	}

	/** Whether the item is on the bingo list and a bingo is running right now. */
	boolean countsForBingo(String itemName)
	{
		Instant now = Instant.now();
		return bingoItems.contains(DropCatalog.key(itemName))
			&& Arrays.stream(bingoEvents).anyMatch(event -> event.isRunning(now));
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
