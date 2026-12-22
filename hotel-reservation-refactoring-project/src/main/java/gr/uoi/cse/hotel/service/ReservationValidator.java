package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.BookingRequest;
import gr.uoi.cse.hotel.dto.ReservationRequest;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Component
public class ReservationValidator {

	private static final Set<String> SUPPORTED_BOOKING_SOURCES = Set.of("DIRECT", "PHONE", "BOOKING_SITE", "AGENCY");
	private static final int MAX_SPECIAL_REQUESTS_LENGTH = 1000;

	public void validateCreation(ReservationRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Reservation request is required");
		}
		List<String> errors = new ArrayList<>();
		if (request.getGuestId() == null) {
			errors.add("Guest is required");
		}
		if (request.getRoomId() == null) {
			errors.add("Room is required");
		}
		collectCommonBookingErrors(request, errors);
		throwIfInvalid(errors);
	}

	public void validateUpdate(UpdateReservationRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Update request is required");
		}
		List<String> errors = new ArrayList<>();
		if (request.getRoomId() == null) {
			errors.add("Room is required");
		}
		collectCommonBookingErrors(request, errors);
		throwIfInvalid(errors);
	}

	private void collectCommonBookingErrors(BookingRequest request, List<String> errors) {
		if (request.getCheckIn() == null) {
			errors.add("Check-in date is required");
		}
		if (request.getCheckOut() == null) {
			errors.add("Check-out date is required");
		}
		if (request.getCheckIn() != null && request.getCheckOut() != null
				&& !request.getCheckOut().isAfter(request.getCheckIn())) {
			errors.add("Check-out must be after check-in");
		}
		if (request.getCheckIn() != null && request.getCheckIn().isBefore(LocalDate.now())) {
			errors.add("Check-in cannot be in the past");
		}
		if (request.getAdults() < 1) {
			errors.add("At least one adult is required");
		}
		if (request.getChildren() < 0) {
			errors.add("Children cannot be negative");
		}
		if (request.getSpecialRequests() != null
				&& request.getSpecialRequests().length() > MAX_SPECIAL_REQUESTS_LENGTH) {
			errors.add("Special requests must not exceed 1000 characters");
		}
		if (request.getSource() == null || !SUPPORTED_BOOKING_SOURCES.contains(request.getSource())) {
			errors.add("A valid source is required");
		}
	}

	private void throwIfInvalid(List<String> errors) {
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
	}
}
