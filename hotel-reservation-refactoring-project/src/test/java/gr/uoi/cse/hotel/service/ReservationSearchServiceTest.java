package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.ReservationSearchCriteria;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.model.RoomType;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReservationSearchServiceTest {

	private ReservationRepository reservationRepository;
	private ReservationSearchService searchService;

	@BeforeEach
	void setUp() {
		reservationRepository = mock(ReservationRepository.class);
		searchService = new ReservationSearchService(reservationRepository);
	}

	@Test
	void filtersReservationsByQueryStatusDateRangeSourceAndUnpaidFlag() {
		Room room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		Guest guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");

		Reservation unpaidDirect = new Reservation();
		unpaidDirect.setCode("RSV-101");
		unpaidDirect.setGuest(guest);
		unpaidDirect.setRoom(room);
		unpaidDirect.setStatus(ReservationStatus.CONFIRMED);
		unpaidDirect.setPaymentStatus(PaymentStatus.UNPAID);
		unpaidDirect.setSource("DIRECT");
		unpaidDirect.setCheckInDate(LocalDate.of(2027, 4, 10));
		unpaidDirect.setCheckOutDate(LocalDate.of(2027, 4, 12));

		Reservation paidAgency = new Reservation();
		paidAgency.setCode("RSV-202");
		paidAgency.setGuest(guest);
		paidAgency.setRoom(room);
		paidAgency.setStatus(ReservationStatus.CONFIRMED);
		paidAgency.setPaymentStatus(PaymentStatus.PAID);
		paidAgency.setSource("AGENCY");
		paidAgency.setCheckInDate(LocalDate.of(2027, 4, 15));
		paidAgency.setCheckOutDate(LocalDate.of(2027, 4, 18));

		when(reservationRepository.findAllByOrderByCheckInDateDesc()).thenReturn(List.of(paidAgency, unpaidDirect));

		ReservationSearchCriteria criteria = new ReservationSearchCriteria("maria", "CONFIRMED",
				LocalDate.of(2027, 4, 1), LocalDate.of(2027, 4, 20), "DIRECT", true);
		List<Reservation> matches = searchService.searchReservations(criteria);

		assertEquals(1, matches.size());
		assertEquals("RSV-101", matches.get(0).getCode());
	}
}
