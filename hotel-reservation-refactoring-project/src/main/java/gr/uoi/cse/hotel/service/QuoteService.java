package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.dto.StayDetails;
import gr.uoi.cse.hotel.model.Room;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@Transactional(readOnly = true)
public class QuoteService {

	private final RoomService roomService;
	private final PricingService pricingService;

	public QuoteService(RoomService roomService, PricingService pricingService) {
		this.roomService = roomService;
		this.pricingService = pricingService;
	}

	public BigDecimal quoteReservation(QuoteRequest request) {
		validateQuoteRequest(request);
		Room room = roomService.getRoom(request.getRoomId());
		StayDetails stay = request.toStayDetails();
		if (stay.adults() < 1 || !room.canAccommodate(stay.totalGuests())) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
		return pricingService.calculatePrice(room, stay, request.isVip()).totalAmount();
	}

	private void validateQuoteRequest(QuoteRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Quote request is required");
		}
		if (request.getRoomId() == null) {
			throw new IllegalArgumentException("Room is required");
		}
		if (request.getCheckIn() == null || request.getCheckOut() == null
				|| !request.getCheckOut().isAfter(request.getCheckIn())) {
			throw new IllegalArgumentException("Check-out must be after check-in");
		}
	}
}
