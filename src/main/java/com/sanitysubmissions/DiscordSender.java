package com.sanitysubmissions;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Posts a submission to the clan's webhook as a readable line, the screenshot, and a small JSON
 * file. The Sanity bot only reads the JSON file.
 */
@Slf4j
@Singleton
class DiscordSender
{
	static final String DATA_FILE = "sanity-submission.json";
	private static final int FORMAT_VERSION = 1;
	/** At a busy boss the rest is only counted. */
	private static final int MAX_NOT_TICKED = 20;
	private static final MediaType PNG = MediaType.parse("image/png");
	private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

	private final OkHttpClient http;
	private final Gson gson;

	@Inject
	DiscordSender(OkHttpClient http, Gson gson)
	{
		this.http = http;
		this.gson = gson;
	}

	/** Returns null unless the text is a Discord webhook link. */
	@Nullable
	static HttpUrl webhook(String text)
	{
		HttpUrl url = text == null ? null : HttpUrl.parse(text.trim());
		if (url == null || !url.isHttps() || !url.encodedPath().startsWith("/api/webhooks/"))
		{
			return null;
		}
		String host = url.host();
		boolean discord = host.equals("discord.com") || host.endsWith(".discord.com") || host.equals("discordapp.com");
		return discord ? url.newBuilder().setQueryParameter("wait", "true").build() : null;
	}

	/** Calls back with null on success, or a message for the user. */
	void send(HttpUrl webhook, Submission submission, String submitter, Consumer<String> done)
	{
		JsonObject message = new JsonObject();
		message.addProperty("content", summary(submission, submitter));
		JsonObject mentions = new JsonObject();
		mentions.add("parse", new JsonArray());
		message.add("allowed_mentions", mentions);

		RequestBody body = new MultipartBody.Builder()
			.setType(MultipartBody.FORM)
			.addFormDataPart("payload_json", gson.toJson(message))
			.addFormDataPart("files[0]", "screenshot.png", RequestBody.create(PNG, submission.getScreenshot().getPng()))
			.addFormDataPart("files[1]", DATA_FILE,
				RequestBody.create(JSON, gson.toJson(data(submission, submitter)).getBytes(StandardCharsets.UTF_8)))
			.build();

		Request request = new Request.Builder().url(webhook).header("User-Agent", SanitySubmissionsPlugin.USER_AGENT).post(body).build();
		http.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				// The exception text can contain the webhook link, so it is not logged
				log.debug("Submission could not be sent: {}", e.getClass().getSimpleName());
				done.accept("Could not reach Discord. Try again.");
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response r = response)
				{
					done.accept(r.isSuccessful() ? null : error(r.code()));
				}
			}
		});
	}

	private static String error(int code)
	{
		switch (code)
		{
			case 401:
			case 403:
			case 404:
				return "The webhook link no longer works. Get the new one from Discord.";
			case 413:
				return "The screenshot is too large for Discord.";
			case 429:
				return "Discord is busy. Try again in a minute.";
			default:
				return "Discord returned error " + code + ". Try again.";
		}
	}

	static JsonObject data(Submission submission, String submitter)
	{
		JsonObject data = new JsonObject();
		data.addProperty("version", FORMAT_VERSION);
		data.addProperty("type", submission.getType() == Submission.Type.DROP ? "drop" : "pb");
		data.addProperty("submitter", submitter);
		data.addProperty("happenedAt", submission.getHappenedAt());
		data.addProperty("source", submission.getSource());
		data.addProperty("note", submission.getNote().trim());
		if (submission.getType() == Submission.Type.DROP)
		{
			data.addProperty("item", submission.getItem().trim());
			data.addProperty("value", submission.getValue());
			data.addProperty("recipient", submission.getRecipient());
			data.addProperty("bingo", submission.isBingo());
			if (submission.getKillCount() != null)
			{
				JsonObject kills = new JsonObject();
				kills.addProperty("name", submission.getKillCount().getName());
				kills.addProperty("count", submission.getKillCount().getCount());
				data.add("killCount", kills);
			}
			data.add("seen", seen(submission));
		}
		else
		{
			data.addProperty("time", submission.getTime());
			data.addProperty("scale", submission.scale());
		}
		JsonArray members = new JsonArray();
		submission.getTeam().stream().filter(Teammate::isIncluded).map(Teammate::getName).forEach(members::add);
		data.add("members", members);
		return data;
	}

	/**
	 * The names in the submission's list, by how the player was noticed. The bot tells staff about the ones
	 * that were not ticked.
	 */
	private static JsonObject seen(Submission submission)
	{
		Set<String> ticked = submission.getTeam().stream()
			.filter(Teammate::isIncluded).map(t -> Names.key(t.getName())).collect(Collectors.toSet());
		JsonObject seen = new JsonObject();
		int notTicked = 0;
		for (Teammate teammate : submission.seenInGame())
		{
			if (!ticked.contains(Names.key(teammate.getName())) && ++notTicked > MAX_NOT_TICKED)
			{
				continue;
			}
			String how = teammate.getSeen().name().toLowerCase(Locale.ROOT);
			if (!seen.has(how))
			{
				seen.add(how, new JsonArray());
			}
			seen.getAsJsonArray(how).add(teammate.getName());
		}
		if (notTicked > MAX_NOT_TICKED)
		{
			seen.addProperty("more", notTicked - MAX_NOT_TICKED);
		}
		return seen;
	}

	private static String summary(Submission s, String submitter)
	{
		return s.getType() == Submission.Type.DROP
			? String.format("**%s** submitted a %sdrop: %s (%dm), received by %s. Team: %s",
				submitter, s.isBingo() ? "bingo " : "", s.getItem().trim(), s.getValue(), s.getRecipient(), s.teamNames())
			: String.format("**%s** submitted a time: %s %d-man in %s. Team: %s",
				submitter, s.getSource(), s.scale(), s.getTime(), s.teamNames());
	}
}
