package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.junit.jupiter.api.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HotelManagerTest {

	RoomRepository rooms = mock(RoomRepository.class);
	GuestRepository guests = mock(GuestRepository.class);
	ReservationRepository reservations = mock(ReservationRepository.class);
	PaymentRepository payments = mock(PaymentRepository.class);
	EventRepository events = mock(EventRepository.class);
	HotelManager manager;

	Room room;
	Guest guest;

	@BeforeEach
	void setup() {
		manager = new HotelManager(rooms, guests, reservations, payments, events);
		room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");
		when(rooms.findById(1L)).thenReturn(Optional.of(room));
		when(guests.findById(1L)).thenReturn(Optional.of(guest));
		when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of());
		when(reservations.save(any())).thenAnswer(x -> x.getArgument(0));
		when(guests.save(any())).thenAnswer(x -> x.getArgument(0));
		when(payments.save(any())).thenAnswer(x -> x.getArgument(0));
	}

	@Test
	void rejectsDepartureBeforeArrival() {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> manager.quoteReservation(1L,
				LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 3), 1, 0, false, false, false, null, false));
		assertTrue(e.getMessage().contains("Check-out"));
	}

	@Test
	void rejectsCapacityOverflow() {
		assertThrows(IllegalArgumentException.class, () -> manager.quoteReservation(1L, LocalDate.of(2027, 1, 4),
				LocalDate.of(2027, 1, 6), 2, 1, false, false, false, null, false));
	}

	@Test
	void calculatesTwoOrdinaryWeekNights() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("200.00"), result);
	}

	@Test
	void addsBreakfastPerPersonPerNight() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 2, 0, true,
				false, false, null, false);
		assertEquals(new BigDecimal("248.00"), result);
	}

	@Test
	void appliesVipDiscountToRoomAndExtras() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 1, 0, true,
				false, false, null, true);
		assertEquals(new BigDecimal("201.60"), result);
	}

	@Test
	void includesFridayWeekendSurcharge() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 6), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("115.00"), result);
	}

	@Test
	void detectsOverlappingReservation() {
		when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of(new Reservation()));
		assertThrows(IllegalStateException.class,
				() -> manager.createReservation(1L, 1L, LocalDate.now().plusDays(5), LocalDate.now().plusDays(7), 1, 0,
						false, false, false, null, "DIRECT", null, BigDecimal.ZERO, "CARD", "test", false));
	}

	@Test
	void createsPendingReservationWithoutDeposit() {
		Reservation result = manager.createReservation(1L, 1L, LocalDate.now().plusDays(30),
				LocalDate.now().plusDays(32), 1, 0, false, false, false, "quiet", "DIRECT", null, BigDecimal.ZERO,
				"CARD", "test", true);
		assertEquals(ReservationStatus.PENDING, result.getStatus());
		assertEquals(PaymentStatus.UNPAID, result.getPaymentStatus());
		assertEquals(BigDecimal.ZERO, result.getPaidAmount());
		assertEquals(1, manager.outbox().size());
		verify(events).save(any(HotelEvent.class));
	}

	@Test
	void paymentConfirmsPendingReservation() {
		Reservation r = reservation(ReservationStatus.PENDING, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.recordPayment(5L, new BigDecimal("50"), "CARD", "TX-1", "test", false);
		assertEquals(ReservationStatus.CONFIRMED, r.getStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, r.getPaymentStatus());
		assertEquals(new BigDecimal("50"), r.getPaidAmount());
	}

	@Test
	void fullPaymentMarksReservationPaid() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		r.setPaidAmount(new BigDecimal("50"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.recordPayment(5L, new BigDecimal("150"), "CASH", "RCPT-1", "test", false);
		assertEquals(PaymentStatus.PAID, r.getPaymentStatus());
	}

	@Test
	void cannotCancelCheckedInStay() {
		Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		assertThrows(IllegalStateException.class,
				() -> manager.cancelReservation(5L, "changed plans", false, true, "test", false));
	}

	@Test
	void cancellationRequiresMeaningfulReason() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		assertThrows(IllegalArgumentException.class,
				() -> manager.cancelReservation(5L, "no", false, true, "test", false));
	}

	@Test
	void checkoutAddsChargesAndLoyaltyPoints() {
		Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		r.setPaidAmount(new BigDecimal("200"));
		r.setPaymentStatus(PaymentStatus.PAID);
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.checkOut(5L, new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"), "CARD", "OUT-1", "test",
				false);
		assertEquals(new BigDecimal("215"), r.getTotalAmount());
		assertEquals(ReservationStatus.CHECKED_OUT, r.getStatus());
		assertEquals(1, guest.getStays());
		assertEquals(21, guest.getLoyaltyPoints());
	}

	@Test
	void reportRejectsReversedPeriod() {
		assertThrows(IllegalArgumentException.class, () -> manager.managementReport(LocalDate.of(2027, 2, 2),
				LocalDate.of(2027, 2, 1), false, true, "TEXT"));
	}

	@Test
	void appliesSummerPeakSeasonMultiplier() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 7), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("280.00"), result);
	}

	@Test
	void appliesShoulderSeasonMultiplierAndOptionalExtras() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 6, 7), LocalDate.of(2027, 6, 9), 1, 0,
				false, true, true, null, false);
		assertEquals(new BigDecimal("301.00"), result);
	}

	@Test
	void appliesSummer10PromoCodeDiscount() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 1, 0,
				false, false, false, "SUMMER10", false);
		assertEquals(new BigDecimal("180.00"), result);
	}

	@Test
	void appliesExtendedStayDiscountAtSevenNightBoundary() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 8), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("678.90"), result);
	}

	@Test
	void createsConfirmedReservationAndRecordsDepositPayment() {
		Reservation created = manager.createReservation(1L, 1L, LocalDate.now().plusDays(15),
				LocalDate.now().plusDays(17), 2, 0, true, false, false, null, "DIRECT", null,
				new BigDecimal("50.00"), "CARD", "reception", false);

		assertEquals(ReservationStatus.CONFIRMED, created.getStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, created.getPaymentStatus());
		assertEquals(new BigDecimal("50.00"), created.getPaidAmount());
		verify(payments).save(any(Payment.class));
	}

	@Test
	void rejectsPastCheckInAndInvalidBookingSource() {
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> manager.createReservation(1L, 1L, LocalDate.now().minusDays(1), LocalDate.now().plusDays(2),
						1, 0, false, false, false, null, "INVALID_CHANNEL", null, BigDecimal.ZERO,
						"CARD", "reception", false));
		assertTrue(error.getMessage().contains("Check-in cannot be in the past"));
		assertTrue(error.getMessage().contains("A valid source is required"));
	}

	@Test
	void rejectsReservingInactiveRoom() {
		room.setActive(false);
		assertThrows(IllegalStateException.class,
				() -> manager.createReservation(1L, 1L, LocalDate.now().plusDays(5), LocalDate.now().plusDays(7),
						1, 0, false, false, false, null, "DIRECT", null, BigDecimal.ZERO,
						"CARD", "reception", false));
	}

	@Test
	void updatesReservationRecalculatingPriceAndNotifyingGuest() {
		Reservation existing = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		when(reservations.findById(5L)).thenReturn(Optional.of(existing));

		Reservation updated = manager.updateReservation(5L, 1L, LocalDate.now().plusDays(10),
				LocalDate.now().plusDays(13), 2, 0, true, true, false, " quiet room ", "AGENCY",
				null, "reception", true);

		assertEquals("AGENCY", updated.getSource());
		assertEquals("quiet room", updated.getSpecialRequests());
		assertEquals(1, manager.outbox().size());
	}

	@Test
	void rejectsEditingCompletedOrCancelledReservation() {
		Reservation completed = reservation(ReservationStatus.CHECKED_OUT, new BigDecimal("200.00"));
		when(reservations.findById(5L)).thenReturn(Optional.of(completed));

		assertThrows(IllegalStateException.class,
				() -> manager.updateReservation(5L, 1L, LocalDate.now().plusDays(10),
						LocalDate.now().plusDays(12), 1, 0, false, false, false, null, "DIRECT",
						null, "reception", false));
	}

	@Test
	void searchesReservationsAcrossQueryStatusDatesSourceAndUnpaidFilter() {
		Reservation matching = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		matching.setCode("RSV-101");
		matching.setSource("DIRECT");
		matching.setPaymentStatus(PaymentStatus.UNPAID);
		matching.setCheckInDate(LocalDate.of(2027, 4, 10));
		matching.setCheckOutDate(LocalDate.of(2027, 4, 12));

		Reservation nonMatchingPaid = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		nonMatchingPaid.setCode("RSV-202");
		nonMatchingPaid.setSource("AGENCY");
		nonMatchingPaid.setPaymentStatus(PaymentStatus.PAID);
		nonMatchingPaid.setCheckInDate(LocalDate.of(2027, 4, 15));
		nonMatchingPaid.setCheckOutDate(LocalDate.of(2027, 4, 18));

		when(reservations.findAllByOrderByCheckInDateDesc()).thenReturn(List.of(nonMatchingPaid, matching));

		List<Reservation> results = manager.searchReservations("maria", "CONFIRMED",
				LocalDate.of(2027, 4, 1), LocalDate.of(2027, 4, 20), "DIRECT", true);
		assertEquals(1, results.size());
		assertEquals("RSV-101", results.get(0).getCode());
	}

	@Test
	void appliesTieredCancellationFeesBasedOnDaysBeforeArrival() {
		Reservation twoDaysOut = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		twoDaysOut.setCheckInDate(LocalDate.now().plusDays(2));
		twoDaysOut.setCheckOutDate(LocalDate.now().plusDays(4));
		twoDaysOut.setPaidAmount(new BigDecimal("200.00"));
		when(reservations.findById(5L)).thenReturn(Optional.of(twoDaysOut));

		manager.cancelReservation(5L, "schedule conflict", false, true, "reception", false);
		assertEquals(0, new BigDecimal("100.00").compareTo(twoDaysOut.getPaidAmount()));
		assertEquals(PaymentStatus.REFUNDED, twoDaysOut.getPaymentStatus());

		Reservation fiveDaysOut = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		fiveDaysOut.setCheckInDate(LocalDate.now().plusDays(5));
		fiveDaysOut.setCheckOutDate(LocalDate.now().plusDays(7));
		fiveDaysOut.setPaidAmount(new BigDecimal("200.00"));
		when(reservations.findById(6L)).thenReturn(Optional.of(fiveDaysOut));

		manager.cancelReservation(6L, "schedule conflict", false, true, "reception", false);
		assertEquals(0, new BigDecimal("100.00").compareTo(fiveDaysOut.getPaidAmount()));
	}

	@Test
	void waivesCancellationFeeAndRefundsFullPaidAmount() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		r.setCheckInDate(LocalDate.now());
		r.setPaidAmount(new BigDecimal("200.00"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));

		Reservation cancelled = manager.cancelReservation(5L, "emergency waiver", true, true, "manager", false);
		assertEquals(ReservationStatus.CANCELLED, cancelled.getStatus());
		assertEquals(0, BigDecimal.ZERO.compareTo(cancelled.getPaidAmount()));
		assertEquals(PaymentStatus.REFUNDED, cancelled.getPaymentStatus());
		verify(payments).save(any(Payment.class));
	}

	@Test
	void checksInConfirmedReservationOnArrivalDateAndMarksRoomDirty() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		r.setCheckInDate(LocalDate.now());
		when(reservations.findById(5L)).thenReturn(Optional.of(r));

		Reservation checkedIn = manager.checkIn(5L, 2, 0, "ID-12345", true, "welcome", "reception", true);
		assertEquals(ReservationStatus.CHECKED_IN, checkedIn.getStatus());
		assertFalse(r.getRoom().isClean());
		assertNotNull(checkedIn.getActualCheckIn());
		assertEquals("ID-12345", r.getGuest().getDocumentNumber());
		assertEquals(1, manager.outbox().size());
	}

	@Test
	void rejectsCheckInWhenRoomNotInspectedOrNotClean() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		r.setCheckInDate(LocalDate.now());
		when(reservations.findById(5L)).thenReturn(Optional.of(r));

		assertThrows(IllegalStateException.class,
				() -> manager.checkIn(5L, 2, 0, "ID-12345", false, "not inspected", "reception", false));
	}

	@Test
	void rejectsCheckInOutsideArrivalDateOrWithShortDocument() {
		Reservation futureArrival = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		when(reservations.findById(5L)).thenReturn(Optional.of(futureArrival));
		assertThrows(IllegalStateException.class,
				() -> manager.checkIn(5L, 1, 0, "ID-12345", true, null, "reception", false));

		Reservation todayArrival = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		todayArrival.setCheckInDate(LocalDate.now());
		when(reservations.findById(6L)).thenReturn(Optional.of(todayArrival));
		assertThrows(IllegalArgumentException.class,
				() -> manager.checkIn(6L, 1, 0, "123", true, null, "reception", false));
	}

	@Test
	void createsGuestAndRejectsInvalidOrDuplicateEmail() {
		Guest created = manager.createGuest("Nikos", "Papadopoulos", "NIKOS@example.com", "+30 6971234567",
				"Greece", "AB12345", true, "reception", true);
		assertEquals("nikos@example.com", created.getEmail());
		assertTrue(created.isVip());

		assertThrows(IllegalArgumentException.class,
				() -> manager.createGuest("John", "Doe", "not-an-email", "6912345678", "Greece",
						"DOC-123", false, "admin", false));

		when(guests.findByEmailIgnoreCase("existing@example.com"))
				.thenReturn(Optional.of(new Guest("Alice", "Smith", "existing@example.com", "123", "Greece", "D1")));
		assertThrows(IllegalArgumentException.class,
				() -> manager.createGuest("Bob", "Jones", "existing@example.com", "6912345678", "Greece",
						"D2", false, "admin", false));
	}

	@Test
	void marksInspectedRoomCleanAndRejectsUninspectedCleaning() {
		room.setClean(false);
		assertThrows(IllegalArgumentException.class, () -> manager.markRoomClean(1L, false, "housekeeping"));

		manager.markRoomClean(1L, true, "housekeeping");
		assertTrue(room.isClean());
		verify(rooms).save(room);
	}

	@Test
	void generatesManagementReportInTextAndCsvFormats() {
		Reservation active = reservation(ReservationStatus.CONFIRMED, new BigDecimal("160.00"));
		active.setCode("RSV-1");
		active.setCheckInDate(LocalDate.of(2027, 3, 10));
		active.setCheckOutDate(LocalDate.of(2027, 3, 12));

		Reservation cancelled = reservation(ReservationStatus.CANCELLED, new BigDecimal("160.00"));
		cancelled.setCode("RSV-2");
		cancelled.setCheckInDate(LocalDate.of(2027, 3, 11));
		cancelled.setCheckOutDate(LocalDate.of(2027, 3, 13));

		when(reservations.findAllByOrderByCheckInDateDesc()).thenReturn(List.of(cancelled, active));

		String textReport = manager.managementReport(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31),
				false, true, "TEXT");
		assertTrue(textReport.contains("Reservations: 1"));
		assertTrue(textReport.contains("Room nights: 2"));
		assertTrue(textReport.contains("Revenue: EUR 160.00"));
		assertTrue(textReport.contains("RSV-1"));
		assertFalse(textReport.contains("RSV-2"));

		String csvReport = manager.managementReport(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31),
				true, false, "CSV");
		assertTrue(csvReport.startsWith("code,guest,room,arrival,status,total\n"));
		assertTrue(csvReport.contains("RSV-1,Maria Doe,102,2027-03-10,CONFIRMED,160.00"));
		assertTrue(csvReport.contains("RSV-2,Maria Doe,102,2027-03-11,CANCELLED,160.00"));
	}

	private Reservation reservation(ReservationStatus status, BigDecimal total) {
		Reservation r = new Reservation();
		r.setGuest(guest);
		r.setRoom(room);
		r.setCode("RSV-X");
		r.setStatus(status);
		r.setPaymentStatus(PaymentStatus.UNPAID);
		r.setPaidAmount(BigDecimal.ZERO);
		r.setTotalAmount(total);
		r.setRoomAmount(total);
		r.setCheckInDate(LocalDate.now().plusDays(10));
		r.setCheckOutDate(LocalDate.now().plusDays(12));
		return r;
	}
}
