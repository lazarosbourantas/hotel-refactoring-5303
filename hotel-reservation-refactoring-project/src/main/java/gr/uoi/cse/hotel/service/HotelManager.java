package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Cohesive application service and facade orchestrating hotel reservation workflows.
 * Application Service & Facade orchestrating hotel reservation workflows.
 *
 * <p><b>REFACTORING SUMMARY:</b>
 * <ul>
 *   <li><b>CS-01 (Large Class / God Class) -> RF-04:</b> Decomposed from a 669-LOC monolithic service
 *       into dedicated domain services ({@link PricingService}, {@link GuestService}, {@link PaymentService},
 *       {@link RoomService}, {@link NotificationService}, {@link ReportService}). HotelManager now acts as
 *       a cohesive facade.</li>
 *   <li><b>CS-02 (Duplicate Code) -> RF-01:</b> 35 lines of duplicated seasonal/weekend/extra/discount
 *       arithmetic were extracted into {@link PricingService} returning an immutable {@link PriceBreakdown}.</li>
 *   <li><b>CS-03 (Long Parameter List) -> RF-02:</b> Replaced parameter lists of up to 16 arguments
 *       with typed Parameter Objects ({@link ReservationRequest}, {@link UpdateReservationRequest}, {@link QuoteRequest}).</li>
 *   <li><b>CS-04 (Long Method) -> RF-03:</b> Decomposed 100+ line methods into clear, intention-revealing
 *       private helpers ({@code validateDatesAndOccupancy}, {@code validateAndGetRoom}, {@code buildReservationEntity}).</li>
 *   <li><b>CS-05 (Feature Envy / Anemic Model) -> RF-05:</b> Moved cancellation fee calculation to
 *       {@link Reservation#calculateCancellationFee} and loyalty point accumulation to {@link Guest#recordCompletedStay}.</li>
 * </ul>
 */
@Service
@Transactional
public class HotelManager {

	private final ReservationRepository reservations;
	private final EventRepository events;
	private final PricingService pricingService;
	private final RoomService roomService;
	private final GuestService guestService;
	private final PaymentService paymentService;
	private final NotificationService notificationService;
	private final ReportService reportService;

	public HotelManager(RoomRepository r, GuestRepository g, ReservationRepository b, PaymentRepository p,
			EventRepository e) {
		this(r, g, b, p, e, new PricingService());
	}

	public HotelManager(RoomRepository r, GuestRepository g, ReservationRepository b, PaymentRepository p,
			EventRepository e, PricingService ps) {
		this.reservations = b;
		this.events = e;
		this.pricingService = ps;
		this.notificationService = new NotificationService();
		this.roomService = new RoomService(r, e);
		this.guestService = new GuestService(g, e, this.notificationService);
		this.paymentService = new PaymentService(p, b, e, this.notificationService);
		this.reportService = new ReportService(b, e);
	}

	public HotelManager(ReservationRepository reservations, EventRepository events, PricingService pricingService,
			RoomService roomService, GuestService guestService, PaymentService paymentService,
			NotificationService notificationService, ReportService reportService) {
		this.reservations = reservations;
		this.events = events;
		this.pricingService = pricingService;
		this.roomService = roomService;
		this.guestService = guestService;
		this.paymentService = paymentService;
		this.notificationService = notificationService;
		this.reportService = reportService;
	}

	public List<Reservation> searchReservations(String query, String status, LocalDate from, LocalDate to,
			String source, boolean unpaidOnly) {

		List<Reservation> result = new ArrayList<>(reservations.findAllByOrderByCheckInDateDesc());

		if (query != null && !query.isBlank()) {
			String q = query.trim().toLowerCase();
			result = result.stream()
					.filter(x -> x.getCode().toLowerCase().contains(q)
							|| x.getGuest().getFullName().toLowerCase().contains(q)
							|| x.getGuest().getEmail().toLowerCase().contains(q)
							|| x.getRoom().getNumber().toLowerCase().contains(q))
					.toList();
		}

		if (status != null && !status.isBlank() && !status.equals("ALL")) {
			ReservationStatus s = ReservationStatus.valueOf(status);
			result = result.stream().filter(x -> x.getStatus() == s).toList();
		}

		if (from != null)
			result = result.stream().filter(x -> !x.getCheckOutDate().isBefore(from)).toList();

		if (to != null)
			result = result.stream().filter(x -> !x.getCheckInDate().isAfter(to)).toList();

		if (source != null && !source.isBlank() && !source.equals("ALL"))
			result = result.stream().filter(x -> source.equalsIgnoreCase(x.getSource())).toList();

		if (unpaidOnly)
			result = result.stream().filter(
					x -> x.getPaymentStatus() != PaymentStatus.PAID && x.getStatus() != ReservationStatus.CANCELLED)
					.toList();

		return result;
	}

	/**
	 * Calculates estimated booking quotation.
	 * Refactoring applied:
	 * - RF-01 (CS-02): Delegated pricing arithmetic to PricingService.
	 * - RF-02 (CS-03): Replaced 10 individual arguments with QuoteRequest parameter object.
	 */
	public BigDecimal quoteReservation(QuoteRequest req) {
		if (req == null)
			throw new IllegalArgumentException("Quote request is required");
		if (req.getRoomId() == null)
			throw new IllegalArgumentException("Room is required");

		if (req.getCheckIn() == null || req.getCheckOut() == null || !req.getCheckOut().isAfter(req.getCheckIn()))
			throw new IllegalArgumentException("Check-out must be after check-in");

		Room room = roomService.getRoom(req.getRoomId());

		if (req.getAdults() < 1 || req.getAdults() + req.getChildren() > room.getCapacity())
			throw new IllegalArgumentException("Guest count exceeds room capacity");

		PriceBreakdown breakdown = pricingService.calculatePrice(room, req.getCheckIn(), req.getCheckOut(),
				req.getAdults(), req.getChildren(), req.isBreakfast(), req.isParking(), req.isTransfer(),
				req.getPromoCode(), req.isVip());
		return breakdown.totalAmount();
	}

	public BigDecimal quoteReservation(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			boolean breakfast, boolean parking, boolean transfer, String promoCode, boolean vip) {
		return quoteReservation(new QuoteRequest(roomId, checkIn, checkOut, adults, children, breakfast, parking,
				transfer, promoCode, vip));
	}

	/**
	 * Creates a new hotel reservation.
	 * Refactoring applied:
	 * - RF-01 (CS-02): Delegated pricing arithmetic to PricingService.
	 * - RF-02 (CS-03): Replaced 16 parameters with ReservationRequest parameter object.
	 * - RF-03 (CS-04): Decomposed long method (122 LOC -> 30 LOC) using private helper methods.
	 * - RF-04 (CS-01): Delegated guest, room, payment, and notification operations to specialized services.
	 */
	public Reservation createReservation(ReservationRequest req) {
		if (req == null)
			throw new IllegalArgumentException("Reservation request is required");

		List<String> errors = new ArrayList<>();
		if (req.getGuestId() == null)
			errors.add("Guest is required");
		if (req.getRoomId() == null)
			errors.add("Room is required");
		validateDatesAndOccupancy(req.getCheckIn(), req.getCheckOut(), req.getAdults(), req.getChildren(),
				req.getSpecialRequests(), req.getSource(), errors);
		if (!errors.isEmpty())
			throw new IllegalArgumentException(String.join("; ", errors));

		Guest guest = guestService.getGuest(req.getGuestId());
		Room room = validateAndGetRoom(req.getRoomId(), req.getCheckIn(), req.getCheckOut(),
				req.getAdults() + req.getChildren(), null);

		PriceBreakdown price = pricingService.calculatePrice(room, req.getCheckIn(), req.getCheckOut(), req.getAdults(),
				req.getChildren(), req.isBreakfast(), req.isParking(), req.isAirportTransfer(), req.getPromoCode(),
				guest.isVip());

		LocalDateTime now = LocalDateTime.now();
		Reservation r = buildReservationEntity(req, guest, room, price, now);
		r = reservations.save(r);

		if (req.getDeposit() != null && req.getDeposit().compareTo(BigDecimal.ZERO) > 0)
			paymentService.recordPaymentInternal(r, req.getDeposit(), req.getPaymentMethod(),
					"DEPOSIT-" + r.getCode(), req.getActor());

		recordAuditEvent("RESERVATION", r.getId(), "CREATED", req.getActor(),
				"room=" + room.getNumber() + ", total=" + price.totalAmount());

		if (req.isSendConfirmation())
			notificationService.sendNotification(guest.getEmail(), "Reservation " + r.getCode(),
					"Stay " + req.getCheckIn() + " to " + req.getCheckOut() + ", total EUR " + price.totalAmount());

		return r;
	}

	public Reservation createReservation(Long guestId, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, BigDecimal deposit, String paymentMethod, String actor,
			boolean sendConfirmation) {
		return createReservation(new ReservationRequest(guestId, roomId, checkIn, checkOut, adults, children,
				breakfast, parking, airportTransfer, specialRequests, source, promoCode, deposit, paymentMethod,
				actor, sendConfirmation));
	}

	/**
	 * Updates stay criteria and recalculates pricing for an existing reservation.
	 * Refactoring applied:
	 * - RF-01 (CS-02): Delegated pricing arithmetic to PricingService.
	 * - RF-02 (CS-03): Replaced 14 parameters with UpdateReservationRequest parameter object.
	 * - RF-03 (CS-04): Decomposed long method using shared validation and room availability helpers.
	 */
	public Reservation updateReservation(Long id, UpdateReservationRequest req) {
		if (req == null)
			throw new IllegalArgumentException("Update request is required");

		Reservation r = getReservation(id);
		if (r.getStatus() == ReservationStatus.CHECKED_OUT || r.getStatus() == ReservationStatus.CANCELLED)
			throw new IllegalStateException("Completed or cancelled reservation cannot be edited");

		List<String> errors = new ArrayList<>();
		if (req.getRoomId() == null)
			errors.add("Room is required");
		validateDatesAndOccupancy(req.getCheckIn(), req.getCheckOut(), req.getAdults(), req.getChildren(),
				req.getSpecialRequests(), req.getSource(), errors);
		if (!errors.isEmpty())
			throw new IllegalArgumentException(String.join("; ", errors));

		Room room = validateAndGetRoom(req.getRoomId(), req.getCheckIn(), req.getCheckOut(),
				req.getAdults() + req.getChildren(), id);

		PriceBreakdown price = pricingService.calculatePrice(room, req.getCheckIn(), req.getCheckOut(), req.getAdults(),
				req.getChildren(), req.isBreakfast(), req.isParking(), req.isAirportTransfer(), req.getPromoCode(),
				r.getGuest().isVip());

		String changes = "room=" + r.getRoom().getNumber() + "->" + room.getNumber() + ", dates=" + r.getCheckInDate()
				+ "/" + r.getCheckOutDate() + "->" + req.getCheckIn() + "/" + req.getCheckOut() + ", total=" + r.getTotalAmount() + "->"
				+ price.totalAmount();

		r.setRoom(room);
		r.setCheckInDate(req.getCheckIn());
		r.setCheckOutDate(req.getCheckOut());
		r.setAdults(req.getAdults());
		r.setChildren(req.getChildren());
		r.setBreakfast(req.isBreakfast());
		r.setParking(req.isParking());
		r.setAirportTransfer(req.isAirportTransfer());
		r.setSpecialRequests(clean(req.getSpecialRequests()));
		r.setSource(req.getSource());
		r.setRoomAmount(price.roomAmount());
		r.setExtrasAmount(price.extrasAmount());
		r.setDiscountAmount(price.discountAmount());
		r.setTotalAmount(price.totalAmount());
		r.setUpdatedAt(LocalDateTime.now());
		reservations.save(r);

		recordAuditEvent("RESERVATION", id, "UPDATED", req.getActor(), changes);
		if (req.isNotifyGuest())
			notificationService.sendNotification(r.getGuest().getEmail(), "Reservation updated", changes);
		return r;
	}

	public Reservation updateReservation(Long id, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, String actor, boolean notifyGuest) {
		return updateReservation(id, new UpdateReservationRequest(roomId, checkIn, checkOut, adults, children,
				breakfast, parking, airportTransfer, specialRequests, source, promoCode, actor, notifyGuest));
	}

	/**
	 * Cancels a reservation, computes cancellation fees, and processes refunds.
	 * Refactoring applied:
	 * - RF-05 (CS-05): Moved cancellation fee tier calculation directly into Reservation entity.
	 * - RF-04 (CS-01): Delegated refund persistence and notification queueing to specialized services.
	 */
	public Reservation cancelReservation(Long id, String reason, boolean waiveFee, boolean refund, String actor,
			boolean notifyGuest) {

		Reservation r = getReservation(id);
		if (r.getStatus() == ReservationStatus.CHECKED_IN || r.getStatus() == ReservationStatus.CHECKED_OUT)
			throw new IllegalStateException("Checked-in or completed stay cannot be cancelled");
		if (r.getStatus() == ReservationStatus.CANCELLED)
			throw new IllegalStateException("Reservation is already cancelled");
		if (reason == null || reason.trim().length() < 5)
			throw new IllegalArgumentException("Cancellation reason must have at least 5 characters");

		BigDecimal fee = r.calculateCancellationFee(LocalDate.now(), waiveFee);
		BigDecimal refundAmount = r.getPaidAmount().subtract(fee).max(BigDecimal.ZERO);

		if (refund && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
			paymentService.recordRefund(r, refundAmount, "CANCEL-" + r.getCode());
		}

		r.setStatus(ReservationStatus.CANCELLED);
		r.setUpdatedAt(LocalDateTime.now());
		reservations.save(r);

		recordAuditEvent("RESERVATION", id, "CANCELLED", actor,
				"reason=" + reason.trim() + ", fee=" + fee + ", refund=" + refundAmount);
		if (notifyGuest)
			notificationService.sendNotification(r.getGuest().getEmail(), "Reservation cancelled",
					"Cancellation fee EUR " + fee + ", refund EUR " + refundAmount);
		return r;
	}

	public Reservation checkIn(Long id, int actualAdults, int actualChildren, String documentNumber,
			boolean roomInspected, String notes, String actor, boolean sendWelcome) {

		Reservation r = getReservation(id);
		if (r.getStatus() != ReservationStatus.CONFIRMED)
			throw new IllegalStateException("Only confirmed reservations can check in");
		if (!LocalDate.now().equals(r.getCheckInDate()))
			throw new IllegalStateException("Check-in is allowed only on arrival date");
		if (actualAdults < 1 || actualAdults + actualChildren > r.getRoom().getCapacity())
			throw new IllegalArgumentException("Invalid guest count");
		if (documentNumber == null || documentNumber.trim().length() < 5)
			throw new IllegalArgumentException("Identity document is required");
		if (!roomInspected || !r.getRoom().isClean())
			throw new IllegalStateException("Room must be inspected and clean");

		r.setAdults(actualAdults);
		r.setChildren(actualChildren);
		r.getGuest().setDocumentNumber(documentNumber.trim());
		r.setStatus(ReservationStatus.CHECKED_IN);
		r.setActualCheckIn(LocalDateTime.now());
		r.setUpdatedAt(LocalDateTime.now());
		r.getRoom().setClean(false);
		reservations.save(r);
		guestService.save(r.getGuest());
		roomService.save(r.getRoom());

		recordAuditEvent("RESERVATION", id, "CHECKED_IN", actor,
				"guests=" + (actualAdults + actualChildren) + ", notes=" + clean(notes));
		if (sendWelcome)
			notificationService.sendNotification(r.getGuest().getEmail(), "Welcome",
					"Welcome to our hotel. Room " + r.getRoom().getNumber());
		return r;
	}

	/**
	 * Settles incidental charges and checks out guest.
	 * Refactoring applied:
	 * - RF-05 (CS-05): Moved loyalty points and stay increment logic into Guest entity (recordCompletedStay).
	 * - RF-04 (CS-01): Delegated payment recording and notifications to specialized services.
	 */
	public Reservation checkOut(Long id, BigDecimal minibar, BigDecimal damages, BigDecimal lateFee,
			String paymentMethod, String paymentReference, String actor, boolean emailInvoice) {

		Reservation r = getReservation(id);
		if (r.getStatus() != ReservationStatus.CHECKED_IN)
			throw new IllegalStateException("Only checked-in reservations can check out");
		if (minibar == null || minibar.signum() < 0 || damages == null || damages.signum() < 0 || lateFee == null
				|| lateFee.signum() < 0)
			throw new IllegalArgumentException("Charges cannot be negative");

		BigDecimal charges = minibar.add(damages).add(lateFee);
		r.setTotalAmount(r.getTotalAmount().add(charges));
		BigDecimal balance = r.getTotalAmount().subtract(r.getPaidAmount());
		if (balance.signum() > 0)
			paymentService.recordPaymentInternal(r, balance, paymentMethod, paymentReference, actor);

		r.setStatus(ReservationStatus.CHECKED_OUT);
		r.setActualCheckOut(LocalDateTime.now());
		r.setUpdatedAt(LocalDateTime.now());
		r.getRoom().setClean(false);
		r.getGuest().recordCompletedStay(r.getTotalAmount());
		reservations.save(r);
		roomService.save(r.getRoom());
		guestService.save(r.getGuest());

		recordAuditEvent("RESERVATION", id, "CHECKED_OUT", actor,
				"extra charges=" + charges + ", total=" + r.getTotalAmount());
		if (emailInvoice)
			notificationService.sendNotification(r.getGuest().getEmail(), "Invoice " + r.getCode(),
					"Total EUR " + r.getTotalAmount() + ", paid EUR " + r.getPaidAmount());
		return r;
	}

	public Payment recordPayment(Long id, BigDecimal amount, String method, String reference, String actor,
			boolean sendReceipt) {
		Reservation r = getReservation(id);
		return paymentService.recordPayment(r, amount, method, reference, actor, sendReceipt);
	}

	public Guest createGuest(GuestRequest req) {
		return guestService.createGuest(req);
	}

	public Guest createGuest(String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendWelcome) {
		return guestService.createGuest(new GuestRequest(firstName, lastName, email, phone, country,
				documentNumber, vip, actor, sendWelcome));
	}

	public Guest updateGuest(Long id, GuestRequest req) {
		return guestService.updateGuest(id, req);
	}

	public Guest updateGuest(Long id, String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendNotice) {
		GuestRequest req = new GuestRequest(firstName, lastName, email, phone, country, documentNumber, vip, actor,
				sendNotice);
		return guestService.updateGuest(id, req);
	}

	public String managementReport(LocalDate from, LocalDate to, boolean includeCancelled, boolean details,
			String format) {
		return reportService.generateManagementReport(from, to, includeCancelled, details, format);
	}

	public void markRoomClean(Long id, boolean inspected, String employee) {
		roomService.markRoomClean(id, inspected, employee);
	}

	public Reservation getReservation(Long id) {
		return reservations.findById(id).orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
	}

	public Guest getGuest(Long id) {
		return guestService.getGuest(id);
	}

	public List<Room> allRooms() {
		return roomService.allRooms();
	}

	public List<Room> activeRooms() {
		return roomService.activeRooms();
	}

	public List<Guest> allGuests() {
		return guestService.allGuests();
	}

	public List<Reservation> allReservations() {
		return reservations.findAllByOrderByCheckInDateDesc();
	}

	public List<Payment> payments(Long id) {
		return paymentService.findByReservationId(id);
	}

	public List<HotelEvent> events() {
		return events.findTop100ByOrderByOccurredAtDesc();
	}

	public List<String> outbox() {
		return notificationService.outbox();
	}

	public void clearOutbox() {
		notificationService.clearOutbox();
	}

	private void validateDatesAndOccupancy(LocalDate checkIn, LocalDate checkOut, int adults, int children,
			String specialRequests, String source, List<String> errors) {
		if (checkIn == null)
			errors.add("Check-in date is required");
		if (checkOut == null)
			errors.add("Check-out date is required");

		if (checkIn != null && checkOut != null && !checkOut.isAfter(checkIn))
			errors.add("Check-out must be after check-in");

		if (checkIn != null && checkIn.isBefore(LocalDate.now()))
			errors.add("Check-in cannot be in the past");

		if (adults < 1)
			errors.add("At least one adult is required");
		if (children < 0)
			errors.add("Children cannot be negative");

		if (specialRequests != null && specialRequests.length() > 1000)
			errors.add("Special requests must not exceed 1000 characters");

		if (source == null || !List.of("DIRECT", "PHONE", "BOOKING_SITE", "AGENCY").contains(source))
			errors.add("A valid source is required");
	}

	private Room validateAndGetRoom(Long roomId, LocalDate checkIn, LocalDate checkOut, int totalGuests,
			Long excludeReservationId) {
		Room room = roomService.getRoom(roomId);
		if (!room.isActive())
			throw new IllegalStateException("Inactive room cannot be reserved");
		if (totalGuests > room.getCapacity())
			throw new IllegalArgumentException("Guest count exceeds room capacity");

		List<Reservation> overlapping = reservations.overlapping(roomId, checkIn, checkOut);
		if (excludeReservationId != null) {
			overlapping = overlapping.stream().filter(x -> !x.getId().equals(excludeReservationId)).toList();
		}
		if (!overlapping.isEmpty())
			throw new IllegalStateException("Room is not available for these dates");

		return room;
	}

	private Reservation buildReservationEntity(ReservationRequest req, Guest guest, Room room, PriceBreakdown price,
			LocalDateTime now) {
		Reservation r = new Reservation();
		r.setCode("RSV-" + now.format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + "-" + (reservations.count() + 1));
		r.setGuest(guest);
		r.setRoom(room);
		r.setCheckInDate(req.getCheckIn());
		r.setCheckOutDate(req.getCheckOut());
		r.setAdults(req.getAdults());
		r.setChildren(req.getChildren());
		r.setBreakfast(req.isBreakfast());
		r.setParking(req.isParking());
		r.setAirportTransfer(req.isAirportTransfer());
		r.setSpecialRequests(clean(req.getSpecialRequests()));
		r.setSource(req.getSource());
		r.setRoomAmount(price.roomAmount());
		r.setExtrasAmount(price.extrasAmount());
		r.setDiscountAmount(price.discountAmount());
		r.setTotalAmount(price.totalAmount());
		r.setPaidAmount(BigDecimal.ZERO);
		r.setPaymentStatus(PaymentStatus.UNPAID);
		r.setStatus(req.getDeposit() != null && req.getDeposit().compareTo(BigDecimal.ZERO) > 0 ? ReservationStatus.CONFIRMED
				: ReservationStatus.PENDING);
		r.setCreatedAt(now);
		r.setUpdatedAt(now);
		return r;
	}

	private void recordAuditEvent(String entityType, Long entityId, String action, String actor, String details) {
		events.save(new HotelEvent(entityType, entityId, action, actor, details, LocalDateTime.now()));
	}

	private String clean(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}
