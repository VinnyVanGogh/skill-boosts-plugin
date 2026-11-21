package com.vinnyvangogh.skillboosts;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/** Reads the bundled data file with the injected Gson. No network. */
final class BoostDataLoader
{
	static final String RESOURCE = "/com/vinnyvangogh/skillboosts/boosts.json";

	private BoostDataLoader()
	{
	}

	static BoostData load(Gson gson) throws IOException
	{
		try (InputStream in = BoostDataLoader.class.getResourceAsStream(RESOURCE))
		{
			if (in == null)
			{
				throw new IOException("missing resource " + RESOURCE);
			}
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				BoostData data = gson.fromJson(reader, BoostData.class);
				if (data == null)
				{
					throw new IOException("empty " + RESOURCE);
				}
				return normalize(data);
			}
		}
	}

	/** Gson leaves absent lists null; the rest of the code never checks. */
	static BoostData normalize(BoostData data)
	{
		if (data.source == null)
		{
			data.source = new BoostData.Source();
		}
		if (data.unfinished == null)
		{
			data.unfinished = new java.util.ArrayList<>();
		}
		if (data.boosts == null)
		{
			data.boosts = new java.util.ArrayList<>();
		}
		if (data.unlocks == null)
		{
			data.unlocks = new java.util.HashMap<>();
		}
		for (BoostData.Boost b : data.boosts)
		{
			if (b.items == null)
			{
				b.items = new java.util.ArrayList<>();
			}
			if (b.boosts == null)
			{
				b.boosts = new java.util.ArrayList<>();
			}
			if (b.drawbacks == null)
			{
				b.drawbacks = new java.util.ArrayList<>();
			}
			if (b.requires == null)
			{
				b.requires = new BoostData.Requirements();
			}
			if (b.requires.levels == null)
			{
				b.requires.levels = new java.util.ArrayList<>();
			}
			if (b.requires.quests == null)
			{
				b.requires.quests = new java.util.ArrayList<>();
			}
			if (b.recipe != null && b.recipe.ingredients == null)
			{
				b.recipe.ingredients = new java.util.ArrayList<>();
			}
		}
		return data;
	}
}
