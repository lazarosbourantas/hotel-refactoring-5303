package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.dto.PaymentTransaction;
import gr.uoi.cse.hotel.model.Payment;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.repository.PaymentRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@Transactional
public class PaymentService {

	private static final Set<String> SUPPORTED_PAYMENT_METHODS = Set.of("CASH", "CARD", "BANK_TRANSFER");
	private static final String REFUND_METHOD = "REFUND";

	private final PaymentRepository paymentRepository;
	private final ReservationRepository reservationRepository;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public PaymentService(PaymentRepository paymentRepository, ReservationRepository reservationRepository,
			AuditService auditService, NotificationService notificationService) {
		this.paymentRepository = paymentRepository;
		this.reservationRepository = reservationRepository;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	public Payment recordPayment(Long reservationId, PaymentRequest request) {
		Reservation reservation = reservationRepository.findById(reservationId)
				.orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
		return recordPayment(reservation, request);
	}

	public Payment recordPayment(Reservation reservation, PaymentRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Payment request is required");
		}
		Payment payment = applyPayment(reservation, request.toTransaction());
		if (request.isSendReceipt()) {
			notificationService.sendNotification(reservation.getGuestEmail(), "Payment receipt",
					"Received EUR " + request.getAmount() + " for " + reservation.getCode());
		}
		return payment;
	}

	public Payment applyPayment(Reservation reservation, PaymentTransaction transaction) {
		validateTransaction(transaction);
		Payment payment = paymentRepository.save(new Payment(reservation, transaction.amount(),
				transaction.method(), transaction.reference().trim(), LocalDateTime.now(), false));
		reservation.recordPayment(transaction.amount());
		reservationRepository.save(reservation);
		auditService.recordEvent("PAYMENT", payment.getId(), "RECEIVED", transaction.actor(),
				"reservation=" + reservation.getCode() + ", amount=" + transaction.amount());
		return payment;
	}

	public Payment recordRefund(Reservation reservation, BigDecimal refundAmount) {
		String refundReference = "CANCEL-" + reservation.getCode();
		Payment refund = paymentRepository.save(new Payment(reservation, refundAmount.negate(),
				REFUND_METHOD, refundReference, LocalDateTime.now(), true));
		reservation.recordRefund(refundAmount);
		return refund;
	}

	public List<Payment> findByReservationId(Long reservationId) {
		return paymentRepository.findByReservationIdOrderByPaidAt(reservationId);
	}

	private void validateTransaction(PaymentTransaction transaction) {
		if (transaction.amount() == null || transaction.amount().signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
		if (transaction.method() == null || !SUPPORTED_PAYMENT_METHODS.contains(transaction.method())) {
			throw new IllegalArgumentException("Invalid payment method");
		}
		if (transaction.reference() == null || transaction.reference().isBlank()) {
			throw new IllegalArgumentException("Payment reference is required");
		}
	}
}
