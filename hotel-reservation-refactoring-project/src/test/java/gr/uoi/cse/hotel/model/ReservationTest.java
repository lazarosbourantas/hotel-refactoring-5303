package gr.uoi.cse.hotel.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReservationTest {

	private Room room;
	private Guest guest;
	private Reservation reservation;

	@BeforeEach
	void setUp() {
		room = new Room("301", RoomType.SUITE, 3, new BigDecimal("200.00"));
		guest = new Guest("Elena", "Rossi", "elena@example.com", "1234567", "Italy", "IT12345");
		reservation = new Reservation();
		reservation.setCode("RSV-100");
		reservation.setRoom(room);
		reservation.setGuest(guest);
		reservation.setCheckInDate(LocalDate.of(2027, 5, 10));
		reservation.setCheckOutDate(LocalDate.of(2027, 5, 12));
		reservation.setRoomAmount(new BigDecimal("400.00"));
		reservation.setTotalAmount(new BigDecimal("450.00"));
		reservation.setPaidAmount(BigDecimal.ZERO);
		reservation.setStatus(ReservationStatus.PENDING);
		reservation.setPaymentStatus(PaymentStatus.UNPAID);
	}

	@Test
	void calculatesTieredCancellationFeesBasedOnDaysBeforeArrival() {
		assertEquals(new BigDecimal("450.00"),
				reservation.calculateCancellationFee(LocalDate.of(2027, 5, 10), false));
		assertEquals(new BigDecimal("225.0000"),
				reservation.calculateCancellationFee(LocalDate.of(2027, 5, 8), false));
		assertEquals(new BigDecimal("200.00"),
				reservation.calculateCancellationFee(LocalDate.of(2027, 5, 5), false));
		assertEquals(BigDecimal.ZERO,
				reservation.calculateCancellationFee(LocalDate.of(2027, 5, 1), false));
		assertEquals(BigDecimal.ZERO,
				reservation.calculateCancellationFee(LocalDate.of(2027, 5, 10), true));
	}

	@Test
	void transitionsPaymentAndReservationStatusWhenPaymentsArrive() {
		reservation.recordPayment(new BigDecimal("100.00"));
		assertEquals(ReservationStatus.CONFIRMED, reservation.getStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, reservation.getPaymentStatus());

		reservation.recordPayment(new BigDecimal("350.00"));
		assertEquals(PaymentStatus.PAID, reservation.getPaymentStatus());
	}

	@Test
	void matchesSearchQueriesAcrossCodeGuestAndRoom() {
		assertTrue(reservation.matchesQuery("rsv-100"));
		assertTrue(reservation.matchesQuery("elena rossi"));
		assertTrue(reservation.matchesQuery("elena@example.com"));
		assertTrue(reservation.matchesQuery("301"));
		assertFalse(reservation.matchesQuery("nonexistent"));
	}

	@Test
	void completesCheckInAndCheckOutUpdatingRoomAndLoyaltyPoints() {
		reservation.setStatus(ReservationStatus.CONFIRMED);
		LocalDate arrival = LocalDate.of(2027, 5, 10);
		reservation.checkIn(2, 1, "PASS-999", true, arrival, LocalDateTime.of(2027, 5, 10, 14, 0));

		assertEquals(ReservationStatus.CHECKED_IN, reservation.getStatus());
		assertFalse(room.isClean());
		assertEquals("PASS-999", guest.getDocumentNumber());

		room.markClean();
		reservation.completeCheckOut(LocalDateTime.of(2027, 5, 12, 11, 0));
		assertEquals(ReservationStatus.CHECKED_OUT, reservation.getStatus());
		assertFalse(room.isClean());
		assertEquals(1, guest.getStays());
		assertEquals(45, guest.getLoyaltyPoints());
	}
}
