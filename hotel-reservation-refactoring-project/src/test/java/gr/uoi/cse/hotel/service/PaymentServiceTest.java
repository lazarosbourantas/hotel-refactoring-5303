package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.model.Payment;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.PaymentRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

	private PaymentRepository paymentRepository;
	private ReservationRepository reservationRepository;
	private EventRepository eventRepository;
	private NotificationService notificationService;
	private PaymentService paymentService;

	@BeforeEach
	void setUp() {
		paymentRepository = Mockito.mock(PaymentRepository.class);
		reservationRepository = Mockito.mock(ReservationRepository.class);
		eventRepository = Mockito.mock(EventRepository.class);
		notificationService = new NotificationService();
		paymentService = new PaymentService(paymentRepository, reservationRepository,
				new AuditService(eventRepository), notificationService);

		when(paymentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void partialPaymentConfirmsPendingReservation() {
		Guest guest = new Guest("Jane", "Doe", "jane@example.com", "123", "Greece", "DOC1");
		Reservation reservation = new Reservation();
		reservation.setCode("RSV-PARTIAL");
		reservation.setGuest(guest);
		reservation.setStatus(ReservationStatus.PENDING);
		reservation.setTotalAmount(new BigDecimal("200.00"));
		reservation.setPaidAmount(BigDecimal.ZERO);
		when(reservationRepository.findById(5L)).thenReturn(Optional.of(reservation));

		paymentService.recordPayment(5L, new PaymentRequest(new BigDecimal("50.00"), "CARD", "TX-1", "test", false));

		assertEquals(ReservationStatus.CONFIRMED, reservation.getStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, reservation.getPaymentStatus());
		assertEquals(new BigDecimal("50.00"), reservation.getPaidAmount());
	}

	@Test
	void fullPaymentMarksReservationPaidAndQueuesReceipt() {
		Guest guest = new Guest("Jane", "Doe", "jane@example.com", "123", "Greece", "DOC1");
		Reservation reservation = new Reservation();
		reservation.setCode("RSV-FULL");
		reservation.setGuest(guest);
		reservation.setStatus(ReservationStatus.CONFIRMED);
		reservation.setTotalAmount(new BigDecimal("200.00"));
		reservation.setPaidAmount(new BigDecimal("50.00"));
		when(reservationRepository.findById(5L)).thenReturn(Optional.of(reservation));

		Payment payment = paymentService.recordPayment(5L,
				new PaymentRequest(new BigDecimal("150.00"), "CASH", "RCPT-1", "cashier", true));

		assertNotNull(payment);
		assertEquals(new BigDecimal("200.00"), reservation.getPaidAmount());
		assertEquals(PaymentStatus.PAID, reservation.getPaymentStatus());
		verify(eventRepository).save(any(HotelEvent.class));
		assertEquals(1, notificationService.outbox().size());
	}

	@Test
	void rejectsNonPositivePaymentAmount() {
		Reservation reservation = new Reservation();
		PaymentRequest request = new PaymentRequest(BigDecimal.ZERO, "CASH", "REF", "user", false);
		assertThrows(IllegalArgumentException.class, () -> paymentService.recordPayment(reservation, request));
	}
}
