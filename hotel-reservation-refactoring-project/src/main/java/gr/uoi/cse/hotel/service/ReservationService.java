package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.BookingRequest;
import gr.uoi.cse.hotel.dto.PaymentTransaction;
import gr.uoi.cse.hotel.dto.ReservationRequest;
import gr.uoi.cse.hotel.dto.StayDetails;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

@Service
@Transactional
public class ReservationService {

	private static final DateTimeFormatter RESERVATION_CODE_TIMESTAMP = DateTimeFormatter.ofPattern("yyMMddHHmmss");

	private final ReservationRepository reservationRepository;
	private final ReservationValidator reservationValidator;
	private final RoomService roomService;
	private final GuestService guestService;
	private final PricingService pricingService;
	private final PaymentService paymentService;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public ReservationService(ReservationRepository reservationRepository, ReservationValidator reservationValidator,
			RoomService roomService, GuestService guestService, PricingService pricingService,
			PaymentService paymentService, AuditService auditService, NotificationService notificationService) {
		this.reservationRepository = reservationRepository;
		this.reservationValidator = reservationValidator;
		this.roomService = roomService;
		this.guestService = guestService;
		this.pricingService = pricingService;
		this.paymentService = paymentService;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	public Reservation createReservation(ReservationRequest request) {
		reservationValidator.validateCreation(request);
		Guest guest = guestService.getGuest(request.getGuestId());
		StayDetails stay = request.toStayDetails();
		Room room = resolveAvailableRoom(request.getRoomId(), stay, null);
		PriceBreakdown price = pricingService.calculatePrice(room, stay, guest.isVip());

		Reservation reservation = reservationRepository.save(buildNewReservation(request, guest, room, price));
		recordDepositIfPresent(reservation, request);
		auditService.recordEvent("RESERVATION", reservation.getId(), "CREATED", request.getActor(),
				"room=" + room.getNumber() + ", total=" + price.totalAmount());
		notifyReservationCreated(reservation, request);
		return reservation;
	}

	public Reservation updateReservation(Long id, UpdateReservationRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Update request is required");
		}
		Reservation reservation = getReservation(id);
		reservationValidator.validateUpdate(request);
		reservation.ensureEditable();

		StayDetails stay = request.toStayDetails();
		Room room = resolveAvailableRoom(request.getRoomId(), stay, id);
		PriceBreakdown price = pricingService.calculatePrice(room, stay, reservation.isVipGuest());
		String changes = describeChanges(reservation, room, request, price);

		applyBookingFields(reservation, request, room, price, LocalDateTime.now());
		reservationRepository.save(reservation);
		auditService.recordEvent("RESERVATION", id, "UPDATED", request.getActor(), changes);
		if (request.isNotifyGuest()) {
			notificationService.sendNotification(reservation.getGuestEmail(), "Reservation updated", changes);
		}
		return reservation;
	}

	public Reservation getReservation(Long id) {
		return reservationRepository.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
	}

	private Room resolveAvailableRoom(Long roomId, StayDetails stay, Long excludedReservationId) {
		Room room = roomService.getRoom(roomId);
		room.ensureReservableFor(stay.totalGuests());
		if (hasOverlappingReservation(roomId, stay, excludedReservationId)) {
			throw new IllegalStateException("Room is not available for these dates");
		}
		return room;
	}

	private boolean hasOverlappingReservation(Long roomId, StayDetails stay, Long excludedReservationId) {
		return reservationRepository.overlapping(roomId, stay.checkIn(), stay.checkOut()).stream()
				.anyMatch(existing -> excludedReservationId == null
						|| !Objects.equals(existing.getId(), excludedReservationId));
	}

	private Reservation buildNewReservation(ReservationRequest request, Guest guest, Room room, PriceBreakdown price) {
		LocalDateTime now = LocalDateTime.now();
		Reservation reservation = new Reservation();
		reservation.setCode(generateReservationCode(now));
		reservation.setGuest(guest);
		applyBookingFields(reservation, request, room, price, now);
		reservation.setPaidAmount(BigDecimal.ZERO);
		reservation.setPaymentStatus(PaymentStatus.UNPAID);
		reservation.setStatus(hasPositiveDeposit(request) ? ReservationStatus.CONFIRMED : ReservationStatus.PENDING);
		reservation.setCreatedAt(now);
		return reservation;
	}

	private String generateReservationCode(LocalDateTime timestamp) {
		return "RSV-" + timestamp.format(RESERVATION_CODE_TIMESTAMP) + "-" + (reservationRepository.count() + 1);
	}

	private boolean hasPositiveDeposit(ReservationRequest request) {
		return request.getDeposit() != null && request.getDeposit().signum() > 0;
	}

	private void recordDepositIfPresent(Reservation reservation, ReservationRequest request) {
		if (hasPositiveDeposit(request)) {
			PaymentTransaction deposit = new PaymentTransaction(request.getDeposit(), request.getPaymentMethod(),
					"DEPOSIT-" + reservation.getCode(), request.getActor());
			paymentService.applyPayment(reservation, deposit);
		}
	}

	private void notifyReservationCreated(Reservation reservation, ReservationRequest request) {
		if (request.isSendConfirmation()) {
			notificationService.sendNotification(reservation.getGuestEmail(), "Reservation " + reservation.getCode(),
					"Stay " + request.getCheckIn() + " to " + request.getCheckOut() + ", total EUR "
							+ reservation.getTotalAmount());
		}
	}

	private String describeChanges(Reservation reservation, Room newRoom, UpdateReservationRequest request,
			PriceBreakdown newPrice) {
		return "room=" + reservation.getRoomNumber() + "->" + newRoom.getNumber()
				+ ", dates=" + reservation.getCheckInDate() + "/" + reservation.getCheckOutDate()
				+ "->" + request.getCheckIn() + "/" + request.getCheckOut()
				+ ", total=" + reservation.getTotalAmount() + "->" + newPrice.totalAmount();
	}

	private void applyBookingFields(Reservation reservation, BookingRequest request, Room room, PriceBreakdown price,
			LocalDateTime updatedAt) {
		reservation.setRoom(room);
		reservation.setCheckInDate(request.getCheckIn());
		reservation.setCheckOutDate(request.getCheckOut());
		reservation.setAdults(request.getAdults());
		reservation.setChildren(request.getChildren());
		reservation.setBreakfast(request.isBreakfast());
		reservation.setParking(request.isParking());
		reservation.setAirportTransfer(request.isAirportTransfer());
		reservation.setSpecialRequests(TextSanitizer.trimToNull(request.getSpecialRequests()));
		reservation.setSource(request.getSource());
		reservation.setRoomAmount(price.roomAmount());
		reservation.setExtrasAmount(price.extrasAmount());
		reservation.setDiscountAmount(price.discountAmount());
		reservation.setTotalAmount(price.totalAmount());
		reservation.setUpdatedAt(updatedAt);
	}
}
