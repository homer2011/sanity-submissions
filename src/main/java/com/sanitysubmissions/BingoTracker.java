package com.sanitysubmissions;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.callback.ClientThread;

/**
 * Follows the bingo that is running: who plays for which team, and which tiles they finish. Only
 * used on the client thread.
 */
@Singleton
class BingoTracker
{
	private static final Duration UPDATE_INTERVAL = Duration.ofMinutes(1);

	interface Listener
	{
		/** Null when there is no bingo now. */
		void onTeams(@Nullable BingoTeams teams);

		/** @param level the level that was finished with this tile, or 0 */
		void onTileDone(BingoTeams teams, BingoTeams.Team team, BingoTeams.Tile tile, int tilesDone, int level);
	}

	private static class Progress
	{
		private final Set<Integer> tiles = new HashSet<>();
		private int levels;
	}

	private final ClanWebsite website;
	private final ClientThread clientThread;
	private final Map<Integer, Progress> progress = new HashMap<>();
	private Integer eventId;
	private Instant lastUpdate = Instant.EPOCH;

	@Inject
	BingoTracker(ClanWebsite website, ClientThread clientThread)
	{
		this.website = website;
		this.clientThread = clientThread;
	}

	void reset(Listener listener)
	{
		if (eventId != null)
		{
			eventId = null;
			listener.onTeams(null);
		}
		progress.clear();
		lastUpdate = Instant.EPOCH;
	}

	void update(Listener listener)
	{
		BingoBoard.Event event = website.currentBingo();
		if (event == null || eventId != null && eventId != event.id)
		{
			reset(listener);
		}
		if (event == null || Duration.between(lastUpdate, Instant.now()).compareTo(UPDATE_INTERVAL) < 0)
		{
			return;
		}
		eventId = event.id;
		lastUpdate = Instant.now();
		website.bingoTeams(event.id, teams -> clientThread.invoke(() ->
		{
			// The website may answer after a logout
			if (teams != null && teams.teams != null && eventId != null && eventId == event.id)
			{
				listener.onTeams(teams);
				teams.teams.forEach(team -> compare(teams, team, listener));
			}
		}));
	}

	private void compare(BingoTeams teams, BingoTeams.Team team, Listener listener)
	{
		Progress before = progress.get(team.id);
		if (before == null)
		{
			// What was finished before the login is not news
			before = new Progress();
			team.done.stream().map(tile -> tile.id).forEach(before.tiles::add);
			before.levels = team.levelsDone;
			progress.put(team.id, before);
			return;
		}
		int level = team.levelsDone > before.levels ? team.levelsDone : 0;
		before.levels = Math.max(before.levels, team.levelsDone);
		List<BingoTeams.Tile> news = new ArrayList<>();
		for (BingoTeams.Tile tile : team.done)
		{
			if (before.tiles.add(tile.id))
			{
				news.add(tile);
			}
		}
		for (int left = news.size() - 1; left >= 0; left--)
		{
			// When several came in at once, the level belongs to the last one
			listener.onTileDone(teams, team, news.get(news.size() - 1 - left), team.done.size() - left, left == 0 ? level : 0);
		}
	}
}
