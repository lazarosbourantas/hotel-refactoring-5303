package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.ReservationRequest;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEvent;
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
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReservationServiceTest {

	private ReservationRepository reservationRepository;
	private EventRepository eventRepository;
	private NotificationService notificationService;
	private ReservationService reservationService;

	private Room room;
	private Guest guest;

	@BeforeEach
	void setUp() {
		RoomRepository roomRepository = mock(RoomRepository.class);
		GuestRepository guestRepository = mock(GuestRepository.class);
		reservationRepository = mock(ReservationRepository.class);
		PaymentRepository paymentRepository = mock(PaymentRepository.class);
		eventRepository = mock(EventRepository.class);

		PricingService pricingService = new PricingService();
		notificationService = new NotificationService();
		AuditService auditService = new AuditService(eventRepository);
		RoomService roomService = new RoomService(roomRepository, auditService);
		GuestService guestService = new GuestService(guestRepository, auditService, notificationService);
		PaymentService paymentService = new PaymentService(paymentRepository, reservationRepository, auditService,
				notificationService);
		reservationService = new ReservationService(reservationRepository, new ReservationValidator(), roomService,
				guestService, pricingService, paymentService, auditService, notificationService);

		room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");
		when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
		when(guestRepository.findById(1L)).thenReturn(Optional.of(guest));
		when(reservationRepository.overlapping(anyLong(), any(), any())).thenReturn(List.of());
		when(reservationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(paymentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void detectsOverlappingReservation() {
		when(reservationRepository.overlapping(anyLong(), any(), any())).thenReturn(List.of(new Reservation()));
		ReservationRequest request = new ReservationRequest(1L, 1L, LocalDate.now().plusDays(5),
				LocalDate.now().plusDays(7), 1, 0, false, false, false, null, "DIRECT", null,
				BigDecimal.ZERO, "CARD", "test", false);
		assertThrows(IllegalStateException.class, () -> reservationService.createReservation(request));
	}

	@Test
	void createsPendingReservationWithoutDeposit() {
		ReservationRequest request = new ReservationRequest(1L, 1L, LocalDate.now().plusDays(30),
				LocalDate.now().plusDays(32), 1, 0, false, false, false, "quiet", "DIRECT", null,
				BigDecimal.ZERO, "CARD", "test", true);
		Reservation result = reservationService.createReservation(request);
		assertEquals(ReservationStatus.PENDING, result.getStatus());
		assertEquals(PaymentStatus.UNPAID, result.getPaymentStatus());
		assertEquals(BigDecimal.ZERO, result.getPaidAmount());
		assertEquals(1, notificationService.outbox().size());
		verify(eventRepository).save(any(HotelEvent.class));
	}

	@Test
	void createsConfirmedReservationWhenDepositProvided() {
		ReservationRequest request = new ReservationRequest(1L, 1L, LocalDate.now().plusDays(15),
				LocalDate.now().plusDays(17), 2, 0, true, false, false, null, "DIRECT", null,
				new BigDecimal("50.00"), "CARD", "reception", false);

		Reservation created = reservationService.createReservation(request);
		assertEquals(ReservationStatus.CONFIRMED, created.getStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, created.getPaymentStatus());
		assertEquals(new BigDecimal("50.00"), created.getPaidAmount());
	}

	@Test
	void updatesEditableReservationAndRecalculatesPrice() {
		Reservation existing = new Reservation();
		existing.setCode("RSV-EDIT");
		existing.setGuest(guest);
		existing.setRoom(room);
		existing.setStatus(ReservationStatus.CONFIRMED);
		existing.setCheckInDate(LocalDate.now().plusDays(10));
		existing.setCheckOutDate(LocalDate.now().plusDays(12));
		existing.setTotalAmount(new BigDecimal("200.00"));
		when(reservationRepository.findById(9L)).thenReturn(Optional.of(existing));

		UpdateReservationRequest update = new UpdateReservationRequest(1L, LocalDate.now().plusDays(10),
				LocalDate.now().plusDays(13), 2, 0, true, true, false, "high floor", "AGENCY",
				null, "reception", true);
		Reservation updated = reservationService.updateReservation(9L, update);

		assertEquals("AGENCY", updated.getSource());
		assertEquals("high floor", updated.getSpecialRequests());
		assertEquals(1, notificationService.outbox().size());
	}

	@Test
	void rejectsInvalidBookingInputWithCombinedValidationMessages() {
		ReservationRequest invalid = new ReservationRequest(null, null, LocalDate.now().minusDays(1),
				LocalDate.now().minusDays(2), 0, -1, false, false, false, null, "UNKNOWN", null,
				BigDecimal.ZERO, "CARD", "reception", false);

		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> reservationService.createReservation(invalid));
		assertTrue(error.getMessage().contains("Guest is required"));
		assertTrue(error.getMessage().contains("Room is required"));
		assertTrue(error.getMessage().contains("Check-out must be after check-in"));
		assertTrue(error.getMessage().contains("Check-in cannot be in the past"));
		assertTrue(error.getMessage().contains("At least one adult is required"));
		assertTrue(error.getMessage().contains("A valid source is required"));
	}
}
