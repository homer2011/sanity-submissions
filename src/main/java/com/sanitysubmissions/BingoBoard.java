package com.sanitysubmissions;

import com.google.gson.annotations.SerializedName;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** A bingo with every team's progress. The website works it all out, and these are its field names. */
class BingoBoard
{
	static class Event
	{
		int id;
		String name;
		@SerializedName("start_date")
		String start;
		@SerializedName("end_date")
		String end;

		boolean isRunning(Instant now)
		{
			return !now.isBefore(parse(start)) && now.isBefore(parse(end));
		}

		/** A missing or unreadable date counts as never. */
		static Instant parse(String date)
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

		@Override
		public String toString()
		{
			return name;
		}
	}

	static class Item
	{
		String name;
		/** What it is worth on a Points tile, otherwise 0. */
		double points;
	}

	static class Tile
	{
		int id;
		/** The place on the board, counted from the top left. */
		int slot;
		int level;
		String name;
		String description;
		String type;
		double needed;
		double points;
		String image;
		List<Item> items;
	}

	static class Drop
	{
		int id;
		String item;
		String players;
		/** Link to the Discord message or the picture, or null. */
		String proof;
	}

	static class Progress
	{
		double value;
		List<Drop> drops = Collections.emptyList();
	}

	static class Team
	{
		int id;
		String name;
		int place;
		double points;
		int tilesDone;
		int levelsDone;
		/** Every registered name of its members. */
		List<String> names;
		/** By tile id. Tiles without drops are not in it. */
		Map<Integer, Progress> progress;

		Progress on(Tile tile)
		{
			return progress.getOrDefault(tile.id, new Progress());
		}

		@Override
		public String toString()
		{
			return name;
		}
	}

	Event event;
	/** Every bingo there is, newest first. */
	List<Event> events;
	/** On a Levels board every row is a level, and a team only scores on a level after finishing the one above. */
	boolean levels;
	int rows;
	int cols;
	/** Rows that everyone may see. The website does not send the tiles of the others. */
	int revealed;
	int tileCount;
	double maxPoints;
	List<Tile> tiles;
	/** Best first. */
	List<Team> teams;
}
