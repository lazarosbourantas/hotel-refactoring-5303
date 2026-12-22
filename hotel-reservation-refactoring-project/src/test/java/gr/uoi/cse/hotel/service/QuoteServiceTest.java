package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.model.RoomType;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuoteServiceTest {

	private QuoteService quoteService;

	@BeforeEach
	void setUp() {
		RoomRepository roomRepository = mock(RoomRepository.class);
		EventRepository eventRepository = mock(EventRepository.class);
		RoomService roomService = new RoomService(roomRepository, new AuditService(eventRepository));
		quoteService = new QuoteService(roomService, new PricingService());

		Room room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
	}

	@Test
	void rejectsDepartureBeforeArrival() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 3),
				1, 0, false, false, false, null, false);
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> quoteService.quoteReservation(request));
		assertTrue(error.getMessage().contains("Check-out"));
	}

	@Test
	void rejectsCapacityOverflow() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 6),
				2, 1, false, false, false, null, false);
		assertThrows(IllegalArgumentException.class, () -> quoteService.quoteReservation(request));
	}

	@Test
	void calculatesTwoOrdinaryWeekNights() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				1, 0, false, false, false, null, false);
		assertEquals(new BigDecimal("200.00"), quoteService.quoteReservation(request));
	}

	@Test
	void addsBreakfastPerPersonPerNight() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				2, 0, true, false, false, null, false);
		assertEquals(new BigDecimal("248.00"), quoteService.quoteReservation(request));
	}

	@Test
	void appliesVipDiscountToRoomAndExtras() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				1, 0, true, false, false, null, true);
		assertEquals(new BigDecimal("201.60"), quoteService.quoteReservation(request));
	}

	@Test
	void includesFridayWeekendSurcharge() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 6),
				1, 0, false, false, false, null, false);
		assertEquals(new BigDecimal("115.00"), quoteService.quoteReservation(request));
	}

	@Test
	void appliesSummerPeakSeasonMultiplier() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 7),
				1, 0, false, false, false, null, false);
		assertEquals(new BigDecimal("280.00"), quoteService.quoteReservation(request));
	}

	@Test
	void appliesSummer10PromoCodeDiscount() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				1, 0, false, false, false, "SUMMER10", false);
		assertEquals(new BigDecimal("180.00"), quoteService.quoteReservation(request));
	}

	@Test
	void appliesExtendedStayDiscountForSevenNights() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 8),
				1, 0, false, false, false, null, false);
		assertEquals(new BigDecimal("678.90"), quoteService.quoteReservation(request));
	}
}
