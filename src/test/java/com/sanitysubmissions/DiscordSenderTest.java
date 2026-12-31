package com.sanitysubmissions;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Sends to a local server and keeps the JSON, which the bot's own test reads. */
public class DiscordSenderTest
{
	@Test
	public void sendsReadableLineScreenshotAndData() throws Exception
	{
		Submission drop = new Submission(Submission.Type.DROP, "Theatre of Blood");
		drop.setItem("Scythe of vitur (uncharged)");
		drop.setValue(900);
		drop.setRecipient("Clannie");
		for (String name : new String[]{"Me", "Clannie", "Rando A", "Rando B", "Rando C"})
		{
			drop.getTeam().add(new Teammate(name, name.equals("Me") || name.equals("Clannie"), Teammate.Seen.RAID, true));
		}
		String body = send(drop, 200, "drop");
		assertTrue(body.contains("name=\"payload_json\""));
		assertTrue(body.contains("name=\"files[0]\"; filename=\"screenshot.png\""));
		assertTrue(body.contains("name=\"files[1]\"; filename=\"sanity-submission.json\""));
		assertTrue(body.contains("**Me** submitted a drop: Scythe of vitur (uncharged) (900m), received by Clannie"));

		assertTrue("not bingo unless ticked", body.contains("\"bingo\":false"));

		drop.setBingo(true);
		body = send(drop, 200, "bingo");
		assertTrue(body.contains("\"bingo\":true"));
		assertTrue(body.contains("**Me** submitted a bingo drop: Scythe of vitur"));

		Submission time = new Submission(Submission.Type.PB, "Theatre of Blood");
		time.setTime("12:45.60");
		time.getTeam().add(new Teammate("Me", true, Teammate.Seen.RAID, true));
		time.getTeam().add(new Teammate("Clannie", true, Teammate.Seen.RAID, true));
		send(time, 200, "pb");
	}

	private static String send(Submission submission, int status, String name) throws Exception
	{
		submission.setScreenshot(Screenshot.of(new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB)));
		AtomicReference<String> body = new AtomicReference<>();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange ->
		{
			assertEquals("sanity-submissions", exchange.getRequestHeaders().getFirst("User-Agent"));
			body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
			exchange.sendResponseHeaders(status, -1);
			exchange.close();
		});
		server.start();
		try
		{
			CompletableFuture<String> result = new CompletableFuture<>();
			HttpUrl url = HttpUrl.parse("http://127.0.0.1:" + server.getAddress().getPort() + "/hook");
			new DiscordSender(new OkHttpClient(), new Gson()).send(url, submission, "Me", result::complete);
			assertNull(result.get(10, TimeUnit.SECONDS));
			new File("build").mkdirs();
			Files.write(new File("build/sample-" + name + ".json").toPath(),
				new Gson().toJson(DiscordSender.data(submission, "Me")).getBytes(StandardCharsets.UTF_8));
			return body.get();
		}
		finally
		{
			server.stop(0);
		}
	}
}
