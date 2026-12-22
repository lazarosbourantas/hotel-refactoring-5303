package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.dto.PaymentTransaction;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@Transactional
public class StayService {

	private static final int MIN_CANCELLATION_REASON_LENGTH = 5;

	private final ReservationRepository reservationRepository;
	private final RoomService roomService;
	private final GuestService guestService;
	private final PaymentService paymentService;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public StayService(ReservationRepository reservationRepository, RoomService roomService,
			GuestService guestService, PaymentService paymentService,
			AuditService auditService, NotificationService notificationService) {
		this.reservationRepository = reservationRepository;
		this.roomService = roomService;
		this.guestService = guestService;
		this.paymentService = paymentService;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	public Reservation checkIn(Long reservationId, CheckInRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Check-in request is required");
		}
		Reservation reservation = getReservation(reservationId);
		reservation.checkIn(request.getActualAdults(), request.getActualChildren(), request.getDocumentNumber(),
				request.isRoomInspected(), LocalDate.now(), LocalDateTime.now());
		persistStayParticipants(reservation);

		auditService.recordEvent("RESERVATION", reservationId, "CHECKED_IN", request.getActor(),
				"guests=" + request.totalActualGuests() + ", notes=" + TextSanitizer.trimToNull(request.getNotes()));
		if (request.isSendWelcome()) {
			notificationService.sendNotification(reservation.getGuestEmail(), "Welcome",
					"Welcome to our hotel. Room " + reservation.getRoomNumber());
		}
		return reservation;
	}

	public Reservation checkOut(Long reservationId, CheckOutRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Check-out request is required");
		}
		Reservation reservation = getReservation(reservationId);
		reservation.ensureCheckedIn();
		BigDecimal charges = calculateIncidentalCharges(request);
		reservation.addIncidentalCharges(charges);
		settleOutstandingBalance(reservation, request);

		reservation.completeCheckOut(LocalDateTime.now());
		persistStayParticipants(reservation);

		auditService.recordEvent("RESERVATION", reservationId, "CHECKED_OUT", request.getActor(),
				"extra charges=" + charges + ", total=" + reservation.getTotalAmount());
		if (request.isEmailInvoice()) {
			notificationService.sendNotification(reservation.getGuestEmail(), "Invoice " + reservation.getCode(),
					"Total EUR " + reservation.getTotalAmount() + ", paid EUR " + reservation.getPaidAmount());
		}
		return reservation;
	}

	public Reservation cancelReservation(Long reservationId, CancellationRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Cancellation request is required");
		}
		Reservation reservation = getReservation(reservationId);
		reservation.ensureCancellable();
		validateCancellationReason(request.getReason());

		BigDecimal fee = reservation.calculateCancellationFee(LocalDate.now(), request.isWaiveFee());
		BigDecimal refundAmount = processRefundIfApplicable(reservation, fee, request.isRefund());

		reservation.markCancelled(LocalDateTime.now());
		reservationRepository.save(reservation);
		auditService.recordEvent("RESERVATION", reservationId, "CANCELLED", request.getActor(),
				"reason=" + request.getReason().trim() + ", fee=" + fee + ", refund=" + refundAmount);
		if (request.isNotifyGuest()) {
			notificationService.sendNotification(reservation.getGuestEmail(), "Reservation cancelled",
					"Cancellation fee EUR " + fee + ", refund EUR " + refundAmount);
		}
		return reservation;
	}

	private Reservation getReservation(Long reservationId) {
		return reservationRepository.findById(reservationId)
				.orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
	}

	private void persistStayParticipants(Reservation reservation) {
		reservationRepository.save(reservation);
		roomService.save(reservation.getRoom());
		guestService.save(reservation.getGuest());
	}

	private BigDecimal calculateIncidentalCharges(CheckOutRequest request) {
		if (isNegativeOrNull(request.getMinibar())
				|| isNegativeOrNull(request.getDamages())
				|| isNegativeOrNull(request.getLateFee())) {
			throw new IllegalArgumentException("Charges cannot be negative");
		}
		return request.getMinibar().add(request.getDamages()).add(request.getLateFee());
	}

	private boolean isNegativeOrNull(BigDecimal charge) {
		return charge == null || charge.signum() < 0;
	}

	private void settleOutstandingBalance(Reservation reservation, CheckOutRequest request) {
		BigDecimal balance = reservation.outstandingBalance();
		if (balance.signum() > 0) {
			PaymentTransaction settlement = new PaymentTransaction(balance, request.getPaymentMethod(),
					request.getPaymentReference(), request.getActor());
			paymentService.applyPayment(reservation, settlement);
		}
	}

	private void validateCancellationReason(String reason) {
		if (reason == null || reason.trim().length() < MIN_CANCELLATION_REASON_LENGTH) {
			throw new IllegalArgumentException("Cancellation reason must have at least 5 characters");
		}
	}

	private BigDecimal processRefundIfApplicable(Reservation reservation, BigDecimal fee, boolean issueRefund) {
		BigDecimal refundAmount = reservation.calculateRefundableAmount(fee);
		if (issueRefund && refundAmount.signum() > 0) {
			paymentService.recordRefund(reservation, refundAmount);
		}
		return refundAmount;
	}
}
