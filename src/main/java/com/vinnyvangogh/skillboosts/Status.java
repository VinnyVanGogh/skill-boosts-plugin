package com.vinnyvangogh.skillboosts;

/** Where a boost stands for this account. Order is "best first". */
enum Status
{
	/** The item is in the bank, inventory or worn. */
	HAVE("Have it"),
	/** Not held, but every recipe ingredient and level is. */
	CAN_MAKE("Can make"),
	/** Requirements met, not held and not makeable right now. */
	CAN_GET("Can get"),
	/** A level or quest requirement is not met. */
	LOCKED("Locked");

	final String label;

	Status(String label)
	{
		this.label = label;
	}
}
