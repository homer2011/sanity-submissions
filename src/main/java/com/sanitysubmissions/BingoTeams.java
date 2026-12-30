package com.sanitysubmissions;

import java.util.List;
import javax.annotation.Nullable;

/** The teams of a bingo and the tiles they finished. The names in here are the website's. */
class BingoTeams
{
	static class Tile
	{
		int id;
		String name;
	}

	static class Team
	{
		int id;
		String name;
		/** Every registered name of its members. */
		List<String> names;
		/** Finished tiles. */
		List<Tile> done;
		int levelsDone;

		boolean has(String player)
		{
			return names.stream().anyMatch(name -> Names.same(name, player));
		}
	}

	int tileCount;
	/** Always in the same order, so a team keeps its colour. */
	List<Team> teams;

	@Nullable
	Team of(String player)
	{
		return teams.stream().filter(team -> team.has(player)).findFirst().orElse(null);
	}
}
