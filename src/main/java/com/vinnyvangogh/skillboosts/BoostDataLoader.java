package com.vinnyvangogh.skillboosts;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;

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
			try (Reader reader = new InputStreamReader(in, "UTF-8"))
			{
				return parse(gson, reader);
			}
		}
	}

	static BoostData parse(Gson gson, Reader reader) throws IOException
	{
		BoostData data = gson.fromJson(reader, BoostData.class);
		if (data == null)
		{
			throw new IOException("empty " + RESOURCE);
		}
		normalize(data);
		validate(data);
		return data;
	}

	static void validate(BoostData data) throws IOException
	{
		if (data.schema < 2)
		{
			throw new IOException("unsupported boosts.json schema " + data.schema + " (need >= 2)");
		}
		for (BoostData.Boost b : data.boosts)
		{
			String id = b.id == null ? "<missing id>" : b.id;
			if (b.details == null)
			{
				throw new IOException("boost " + id + ": missing details");
			}
			requireField(id, "make", b.details.make);
			requireField(id, "requires", b.details.requires);
			requireField(id, "where", b.details.where);
			requireField(id, "how", b.details.how);
		}
	}

	private static void requireField(String id, String field, String value) throws IOException
	{
		if (value == null || value.trim().isEmpty())
		{
			throw new IOException("boost " + id + ": missing or empty details." + field);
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
