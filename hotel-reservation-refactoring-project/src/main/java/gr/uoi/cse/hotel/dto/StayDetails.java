package gr.uoi.cse.hotel.dto;

import java.time.Duration;
import java.time.LocalDate;

public record StayDetails(
		LocalDate checkIn,
		LocalDate checkOut,
		int adults,
		int children,
		boolean breakfast,
		boolean parking,
		boolean airportTransfer,
		String promoCode
) {
	public int totalGuests() {
		return adults + children;
	}

	public long nights() {
		return Duration.between(checkIn.atStartOfDay(), checkOut.atStartOfDay()).toDays();
	}
}
