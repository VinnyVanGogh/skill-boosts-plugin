package com.vinnyvangogh.skillboosts;

/** The panel's All / Have / Can make / Can obtain / Missing filter. */
enum StatusFilter
{
	ALL("All"),
	HAVE("Have"),
	/** You can craft it with your skills and items right now. */
	CAN_MAKE("Can make"),
	/** You can get it without making it: shop, drop, spawn or random event. Overlaps Can make. */
	CAN_OBTAIN("Can obtain"),
	/** Neither held nor makeable right now: obtainable or locked. */
	MISSING("Missing");

	final String label;

	StatusFilter(String label)
	{
		this.label = label;
	}

	/** A JComboBox renders toString(), so this is what the dropdown shows. */
	@Override
	public String toString()
	{
		return label;
	}

	boolean accepts(BoostRow row)
	{
		switch (this)
		{
			case HAVE:
				return row.status == Status.HAVE;
			case CAN_MAKE:
				return row.status == Status.CAN_MAKE;
			case CAN_OBTAIN:
				return row.obtainable;
			case MISSING:
				return row.status == Status.CAN_GET || row.status == Status.LOCKED;
			default:
				return true;
		}
	}
}
