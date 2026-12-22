package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.Payment;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.model.RoomType;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.GuestRepository;
import gr.uoi.cse.hotel.repository.PaymentRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StayServiceTest {

	private RoomRepository roomRepository;
	private GuestRepository guestRepository;
	private ReservationRepository reservationRepository;
	private PaymentRepository paymentRepository;
	private EventRepository eventRepository;
	private StayService stayService;

	private Room room;
	private Guest guest;

	@BeforeEach
	void setUp() {
		roomRepository = mock(RoomRepository.class);
		guestRepository = mock(GuestRepository.class);
		reservationRepository = mock(ReservationRepository.class);
		paymentRepository = mock(PaymentRepository.class);
		eventRepository = mock(EventRepository.class);

		NotificationService notificationService = new NotificationService();
		AuditService auditService = new AuditService(eventRepository);
		RoomService roomService = new RoomService(roomRepository, auditService);
		GuestService guestService = new GuestService(guestRepository, auditService, notificationService);
		PaymentService paymentService = new PaymentService(paymentRepository, reservationRepository, auditService,
				notificationService);
		stayService = new StayService(reservationRepository, roomService, guestService, paymentService,
				auditService, notificationService);

		room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");
		when(reservationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(guestRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(paymentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void allowsCheckInOnArrivalDateWhenRoomIsCleanAndInspected() {
		Reservation reservation = buildReservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		reservation.setCheckInDate(LocalDate.now());
		when(reservationRepository.findById(5L)).thenReturn(Optional.of(reservation));

		CheckInRequest request = new CheckInRequest(2, 0, "ID-12345", true, "welcome", "reception", true);
		Reservation checkedIn = stayService.checkIn(5L, request);

		assertEquals(ReservationStatus.CHECKED_IN, checkedIn.getStatus());
		assertFalse(room.isClean());
		assertNotNull(checkedIn.getActualCheckIn());
		assertEquals("ID-12345", guest.getDocumentNumber());
	}

	@Test
	void rejectsCheckInWhenRoomNotCleanOrInspected() {
		Reservation reservation = buildReservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		reservation.setCheckInDate(LocalDate.now());
		when(reservationRepository.findById(5L)).thenReturn(Optional.of(reservation));

		CheckInRequest request = new CheckInRequest(2, 0, "ID-12345", false, "not inspected", "reception", false);
		assertThrows(IllegalStateException.class, () -> stayService.checkIn(5L, request));
	}

	@Test
	void checkoutAddsChargesSettlesBalanceAndAwardsLoyaltyPoints() {
		Reservation reservation = buildReservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		reservation.setPaidAmount(new BigDecimal("200"));
		reservation.setPaymentStatus(PaymentStatus.PAID);
		when(reservationRepository.findById(5L)).thenReturn(Optional.of(reservation));

		CheckOutRequest request = new CheckOutRequest(new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"),
				"CARD", "OUT-1", "test", false);
		stayService.checkOut(5L, request);

		assertEquals(new BigDecimal("215"), reservation.getTotalAmount());
		assertEquals(new BigDecimal("215"), reservation.getPaidAmount());
		assertEquals(ReservationStatus.CHECKED_OUT, reservation.getStatus());
		assertEquals(1, guest.getStays());
		assertEquals(21, guest.getLoyaltyPoints());
	}

	@Test
	void cannotCancelCheckedInStay() {
		Reservation reservation = buildReservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		when(reservationRepository.findById(5L)).thenReturn(Optional.of(reservation));

		CancellationRequest request = new CancellationRequest("changed plans", false, true, "test", false);
		assertThrows(IllegalStateException.class, () -> stayService.cancelReservation(5L, request));
	}

	@Test
	void cancellationRequiresMeaningfulReason() {
		Reservation reservation = buildReservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		when(reservationRepository.findById(5L)).thenReturn(Optional.of(reservation));

		CancellationRequest request = new CancellationRequest("no", false, true, "test", false);
		assertThrows(IllegalArgumentException.class, () -> stayService.cancelReservation(5L, request));
	}

	@Test
	void waivesCancellationFeeAndIssuesFullRefundWhenRequested() {
		Reservation reservation = buildReservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		reservation.setCheckInDate(LocalDate.now());
		reservation.setPaidAmount(new BigDecimal("200.00"));
		when(reservationRepository.findById(5L)).thenReturn(Optional.of(reservation));

		CancellationRequest request = new CancellationRequest("emergency waiver", true, true, "manager", false);
		Reservation cancelled = stayService.cancelReservation(5L, request);

		assertEquals(ReservationStatus.CANCELLED, cancelled.getStatus());
		assertEquals(0, BigDecimal.ZERO.compareTo(cancelled.getPaidAmount()));
		assertEquals(PaymentStatus.REFUNDED, cancelled.getPaymentStatus());
		verify(paymentRepository).save(any(Payment.class));
	}

	private Reservation buildReservation(ReservationStatus status, BigDecimal total) {
		Reservation reservation = new Reservation();
		reservation.setGuest(guest);
		reservation.setRoom(room);
		reservation.setCode("RSV-X");
		reservation.setStatus(status);
		reservation.setPaymentStatus(PaymentStatus.UNPAID);
		reservation.setPaidAmount(BigDecimal.ZERO);
		reservation.setTotalAmount(total);
		reservation.setRoomAmount(total);
		reservation.setCheckInDate(LocalDate.now().plusDays(10));
		reservation.setCheckOutDate(LocalDate.now().plusDays(12));
		return reservation;
	}
}
