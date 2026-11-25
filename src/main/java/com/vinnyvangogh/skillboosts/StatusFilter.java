package com.vinnyvangogh.skillboosts;

/** The panel's Have it / Can make / Missing filter. */
enum StatusFilter
{
	ALL("All"),
	HAVE("Have it"),
	CAN_MAKE("Can make"),
	/** Neither held nor makeable right now: obtainable or locked. */
	MISSING("Missing");

	final String label;

	StatusFilter(String label)
	{
		this.label = label;
	}

	boolean accepts(Status status)
	{
		switch (this)
		{
			case HAVE:
				return status == Status.HAVE;
			case CAN_MAKE:
				return status == Status.CAN_MAKE;
			case MISSING:
				return status == Status.CAN_GET || status == Status.LOCKED;
			default:
				return true;
		}
	}
}
