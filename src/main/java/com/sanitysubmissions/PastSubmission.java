package com.sanitysubmissions;

import com.google.gson.annotations.SerializedName;
import java.awt.Color;
import lombok.RequiredArgsConstructor;

/** A drop or time the user submitted before, also through Discord. The names in here are the website's. */
class PastSubmission
{
	@RequiredArgsConstructor
	enum Status
	{
		@SerializedName("confirm")
		CONFIRM(new Color(0x4A9BE8), "Press \"Looks good\" in Discord"),
		@SerializedName("review")
		REVIEW(new Color(0xF2C230), "Awaiting approval"),
		@SerializedName("approved")
		APPROVED(new Color(0x35B56A), "Approved"),
		@SerializedName("denied")
		DENIED(new Color(0xE5484D), "Denied");

		final Color color;
		final String text;
	}

	int id;
	String type;
	String name;
	int value;
	int scale;
	String time;
	String date;
	String reviewer;
	/** Null when the website has a status this version does not know. */
	Status status;

	/** Drops and times are numbered separately. */
	String key()
	{
		return type + id;
	}

	boolean isReviewed()
	{
		return status == Status.APPROVED || status == Status.DENIED;
	}

	@Override
	public String toString()
	{
		return "pb".equals(type) ? name + " " + scale + "-man " + time : name + (value > 0 ? " (" + value + "m)" : "");
	}
}
