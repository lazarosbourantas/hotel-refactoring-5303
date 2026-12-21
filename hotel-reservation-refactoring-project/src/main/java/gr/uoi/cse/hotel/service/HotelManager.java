package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.BookingRequest;
import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.dto.PaymentTransaction;
import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.dto.ReportRequest;
import gr.uoi.cse.hotel.dto.ReservationRequest;
import gr.uoi.cse.hotel.dto.ReservationSearchCriteria;
import gr.uoi.cse.hotel.dto.RoomCleaningRequest;
import gr.uoi.cse.hotel.dto.StayDetails;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.model.Payment;
import gr.uoi.cse.hotel.model.PaymentStatus;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.GuestRepository;
import gr.uoi.cse.hotel.repository.PaymentRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
@Transactional
public class HotelManager {

	private static final BigDecimal PEAK_SEASON_MULTIPLIER = new BigDecimal("1.40");
	private static final BigDecimal SHOULDER_SEASON_MULTIPLIER = new BigDecimal("1.20");
	private static final BigDecimal WEEKEND_MULTIPLIER = new BigDecimal("1.15");
	private static final BigDecimal BREAKFAST_DAILY_RATE = new BigDecimal("12");
	private static final BigDecimal PARKING_DAILY_RATE = new BigDecimal("8");
	private static final BigDecimal AIRPORT_TRANSFER_FEE = new BigDecimal("45");
	private static final BigDecimal VIP_DISCOUNT_RATE = new BigDecimal("0.10");
	private static final BigDecimal PROMO_DISCOUNT_RATE = new BigDecimal("0.10");
	private static final BigDecimal LONG_STAY_DISCOUNT_RATE = new BigDecimal("0.07");
	private static final String SUMMER_PROMO_CODE = "SUMMER10";
	private static final long LONG_STAY_MIN_NIGHTS = 7;
	private static final int CURRENCY_SCALE = 2;

	private static final BigDecimal HALF_CANCELLATION_RATE = new BigDecimal("0.50");
	private static final long FULL_FEE_DAYS_THRESHOLD = 1;
	private static final long HALF_FEE_DAYS_THRESHOLD = 3;
	private static final long ONE_NIGHT_FEE_DAYS_THRESHOLD = 7;
	private static final int LOYALTY_POINTS_DIVISOR = 10;

	private static final int MAX_SPECIAL_REQUESTS_LENGTH = 1000;
	private static final int MIN_REASON_LENGTH = 5;
	private static final int MIN_DOCUMENT_LENGTH = 5;
	private static final int MIN_NAME_LENGTH = 2;
	private static final String EMAIL_REGEX = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
	private static final String PHONE_REGEX = "[+0-9 ()-]{7,25}";
	private static final String FILTER_ALL = "ALL";
	private static final List<String> VALID_SOURCES = List.of("DIRECT", "PHONE", "BOOKING_SITE", "AGENCY");
	private static final List<String> VALID_PAYMENT_METHODS = List.of("CASH", "CARD", "BANK_TRANSFER");
	private static final DateTimeFormatter CODE_TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyMMddHHmmss");

	private final RoomRepository rooms;
	private final GuestRepository guests;
	private final ReservationRepository reservations;
	private final PaymentRepository payments;
	private final EventRepository events;
	private final List<String> outbox = new CopyOnWriteArrayList<>();

	public HotelManager(RoomRepository rooms, GuestRepository guests, ReservationRepository reservations,
			PaymentRepository payments, EventRepository events) {
		this.rooms = rooms;
		this.guests = guests;
		this.reservations = reservations;
		this.payments = payments;
		this.events = events;
	}

	public List<Reservation> searchReservations(ReservationSearchCriteria criteria) {
		ReservationSearchCriteria effectiveCriteria = criteria != null ? criteria : new ReservationSearchCriteria();
		return reservations.findAllByOrderByCheckInDateDesc().stream()
				.filter(reservation -> matchesSearchCriteria(reservation, effectiveCriteria))
				.toList();
	}

	public BigDecimal quoteReservation(QuoteRequest request) {
		validateQuoteInputs(request);
		Room room = getRoom(request.getRoomId());
		StayDetails stay = request.toStayDetails();
		if (stay.adults() < 1 || stay.totalGuests() > room.getCapacity()) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
		return calculatePrice(room, stay, request.isVip()).totalAmount();
	}

	public Reservation createReservation(ReservationRequest request) {
		validateNewReservationInputs(request);
		Guest guest = getGuest(request.getGuestId());
		StayDetails stay = request.toStayDetails();
		Room room = findAvailableRoom(request.getRoomId(), stay, null);
		PriceBreakdown price = calculatePrice(room, stay, guest.isVip());

		Reservation reservation = reservations.save(buildNewReservation(request, guest, room, price));
		recordDepositIfPresent(reservation, request);
		recordEvent("RESERVATION", reservation.getId(), "CREATED", request.getActor(),
				"room=" + room.getNumber() + ", total=" + price.totalAmount());
		if (request.isSendConfirmation()) {
			sendNotification(guest.getEmail(), "Reservation " + reservation.getCode(),
					"Stay " + request.getCheckIn() + " to " + request.getCheckOut() + ", total EUR "
							+ price.totalAmount());
		}
		return reservation;
	}

	public Reservation updateReservation(Long id, UpdateReservationRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Update request is required");
		}
		Reservation reservation = getReservation(id);
		validateUpdatedReservationInputs(request);
		ensureEditableReservation(reservation);

		StayDetails stay = request.toStayDetails();
		Room room = findAvailableRoom(request.getRoomId(), stay, id);
		PriceBreakdown price = calculatePrice(room, stay, reservation.getGuest().isVip());

		String changes = formatUpdateSummary(reservation, room, request, price);
		applyReservationFields(reservation, request, room, price);
		reservations.save(reservation);

		recordEvent("RESERVATION", id, "UPDATED", request.getActor(), changes);
		if (request.isNotifyGuest()) {
			sendNotification(reservation.getGuest().getEmail(), "Reservation updated", changes);
		}
		return reservation;
	}

	public Reservation cancelReservation(Long id, CancellationRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Cancellation request is required");
		}
		Reservation reservation = getReservation(id);
		validateCancellation(reservation, request.getReason());

		BigDecimal fee = calculateCancellationFee(reservation, request.isWaiveFee());
		BigDecimal refundAmount = reservation.getPaidAmount().subtract(fee).max(BigDecimal.ZERO);
		applyCancellationRefund(reservation, refundAmount, request.isRefund());

		reservation.setStatus(ReservationStatus.CANCELLED);
		reservation.setUpdatedAt(LocalDateTime.now());
		reservations.save(reservation);

		recordEvent("RESERVATION", id, "CANCELLED", request.getActor(),
				"reason=" + request.getReason().trim() + ", fee=" + fee + ", refund=" + refundAmount);
		if (request.isNotifyGuest()) {
			sendNotification(reservation.getGuest().getEmail(), "Reservation cancelled",
					"Cancellation fee EUR " + fee + ", refund EUR " + refundAmount);
		}
		return reservation;
	}

	public Reservation checkIn(Long id, CheckInRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Check-in request is required");
		}
		Reservation reservation = getReservation(id);
		validateCheckIn(reservation, request);

		applyCheckInState(reservation, request);
		reservations.save(reservation);
		guests.save(reservation.getGuest());
		rooms.save(reservation.getRoom());

		recordEvent("RESERVATION", id, "CHECKED_IN", request.getActor(),
				"guests=" + request.totalActualGuests() + ", notes=" + clean(request.getNotes()));
		if (request.isSendWelcome()) {
			sendNotification(reservation.getGuest().getEmail(), "Welcome",
					"Welcome to our hotel. Room " + reservation.getRoom().getNumber());
		}
		return reservation;
	}

	public Reservation checkOut(Long id, CheckOutRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Check-out request is required");
		}
		Reservation reservation = getReservation(id);
		validateCheckOut(reservation, request);

		BigDecimal extraCharges = request.getMinibar().add(request.getDamages()).add(request.getLateFee());
		reservation.setTotalAmount(reservation.getTotalAmount().add(extraCharges));
		settleRemainingBalance(reservation, request);

		applyCheckOutState(reservation);
		reservations.save(reservation);
		rooms.save(reservation.getRoom());
		guests.save(reservation.getGuest());

		recordEvent("RESERVATION", id, "CHECKED_OUT", request.getActor(),
				"extra charges=" + extraCharges + ", total=" + reservation.getTotalAmount());
		if (request.isEmailInvoice()) {
			sendNotification(reservation.getGuest().getEmail(), "Invoice " + reservation.getCode(),
					"Total EUR " + reservation.getTotalAmount() + ", paid EUR " + reservation.getPaidAmount());
		}
		return reservation;
	}

	public Payment recordPayment(Long id, PaymentRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Payment request is required");
		}
		Reservation reservation = getReservation(id);
		Payment payment = recordPaymentInternal(reservation, request.toTransaction());
		if (request.isSendReceipt()) {
			sendNotification(reservation.getGuest().getEmail(), "Payment receipt",
					"Received EUR " + request.getAmount() + " for " + reservation.getCode());
		}
		return payment;
	}

	public Guest createGuest(GuestRequest request) {
		validateGuestDetails(request, null);
		Guest guest = new Guest();
		applyGuestProfile(guest, request);
		guest = guests.save(guest);

		recordEvent("GUEST", guest.getId(), "CREATED", request.getActor(),
				"email=" + guest.getEmail() + ", vip=" + request.isVip());
		if (request.isSendWelcome()) {
			sendNotification(guest.getEmail(), "Welcome", "Welcome " + guest.getFirstName());
		}
		return guest;
	}

	public Guest updateGuest(Long id, GuestRequest request) {
		Guest guest = getGuest(id);
		validateGuestDetails(request, id);
		String changes = guest.getEmail() + "->" + request.getEmail();
		applyGuestProfile(guest, request);
		guests.save(guest);

		recordEvent("GUEST", id, "UPDATED", request.getActor(), changes);
		if (request.isSendNotice()) {
			sendNotification(guest.getEmail(), "Profile updated", "Your guest profile was updated");
		}
		return guest;
	}

	public String managementReport(ReportRequest request) {
		if (request == null || request.getFrom() == null || request.getTo() == null
				|| request.getTo().isBefore(request.getFrom())) {
			throw new IllegalArgumentException("Invalid report dates");
		}
		List<Reservation> reportReservations = filterReservationsForReport(request);
		String reportContent = "CSV".equalsIgnoreCase(request.getFormat())
				? formatCsvReport(reportReservations)
				: formatTextReport(request, reportReservations);

		recordEvent("REPORT", null, "GENERATED", "manager",
				"period=" + request.getFrom() + "/" + request.getTo() + ", rows=" + reportReservations.size());
		return reportContent;
	}

	public void markRoomClean(Long id, RoomCleaningRequest request) {
		Room room = getRoom(id);
		if (request == null || !request.isInspected()) {
			throw new IllegalArgumentException("Room inspection is required");
		}
		room.setClean(true);
		rooms.save(room);
		recordEvent("ROOM", id, "CLEANED", request.getEmployee(), "room=" + room.getNumber());
	}

	public Reservation getReservation(Long id) {
		return reservations.findById(id).orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
	}

	public Guest getGuest(Long id) {
		return guests.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));
	}

	public List<Room> allRooms() {
		return rooms.findAll();
	}

	public List<Room> activeRooms() {
		return rooms.findByActiveTrueOrderByNumber();
	}

	public List<Guest> allGuests() {
		return guests.findAllByOrderByLastNameAscFirstNameAsc();
	}

	public List<Reservation> allReservations() {
		return reservations.findAllByOrderByCheckInDateDesc();
	}

	public List<Payment> payments(Long id) {
		return payments.findByReservationIdOrderByPaidAt(id);
	}

	public List<HotelEvent> events() {
		return events.findTop100ByOrderByOccurredAtDesc();
	}

	public List<String> outbox() {
		return List.copyOf(outbox);
	}

	public void clearOutbox() {
		outbox.clear();
	}

	private Room getRoom(Long id) {
		return rooms.findById(id).orElseThrow(() -> new IllegalArgumentException("Room not found"));
	}

	private boolean matchesSearchCriteria(Reservation reservation, ReservationSearchCriteria criteria) {
		return matchesSearchQuery(reservation, criteria.getQuery())
				&& matchesStatus(reservation, criteria.getStatus())
				&& matchesDateWindow(reservation, criteria.getFrom(), criteria.getTo())
				&& matchesSource(reservation, criteria.getSource())
				&& (!criteria.isUnpaidOnly() || isUnpaidActive(reservation));
	}

	private boolean matchesSearchQuery(Reservation reservation, String query) {
		if (query == null || query.isBlank()) {
			return true;
		}
		String normalizedQuery = query.trim().toLowerCase();
		return reservation.getCode().toLowerCase().contains(normalizedQuery)
				|| reservation.getGuest().getFullName().toLowerCase().contains(normalizedQuery)
				|| reservation.getGuest().getEmail().toLowerCase().contains(normalizedQuery)
				|| reservation.getRoom().getNumber().toLowerCase().contains(normalizedQuery);
	}

	private boolean matchesStatus(Reservation reservation, String status) {
		if (status == null || status.isBlank() || status.equals(FILTER_ALL)) {
			return true;
		}
		return reservation.getStatus() == ReservationStatus.valueOf(status);
	}

	private boolean matchesDateWindow(Reservation reservation, LocalDate from, LocalDate to) {
		boolean matchesFrom = from == null || !reservation.getCheckOutDate().isBefore(from);
		boolean matchesTo = to == null || !reservation.getCheckInDate().isAfter(to);
		return matchesFrom && matchesTo;
	}

	private boolean matchesSource(Reservation reservation, String source) {
		if (source == null || source.isBlank() || source.equals(FILTER_ALL)) {
			return true;
		}
		return source.equalsIgnoreCase(reservation.getSource());
	}

	private boolean isUnpaidActive(Reservation reservation) {
		return reservation.getPaymentStatus() != PaymentStatus.PAID
				&& reservation.getStatus() != ReservationStatus.CANCELLED;
	}

	private void validateQuoteInputs(QuoteRequest request) {
		if (request == null || request.getRoomId() == null) {
			throw new IllegalArgumentException("Room is required");
		}
		if (request.getCheckIn() == null || request.getCheckOut() == null
				|| !request.getCheckOut().isAfter(request.getCheckIn())) {
			throw new IllegalArgumentException("Check-out must be after check-in");
		}
	}

	private PriceBreakdown calculatePrice(Room room, StayDetails stay, boolean vip) {
		BigDecimal roomAmount = calculateRoomAmount(room.getBasePrice(), stay);
		BigDecimal extrasAmount = calculateExtrasAmount(stay);
		BigDecimal subtotal = roomAmount.add(extrasAmount);
		BigDecimal discountAmount = calculateVipDiscount(subtotal, vip)
				.add(calculatePromoDiscount(roomAmount, stay.promoCode()))
				.add(calculateLongStayDiscount(roomAmount, stay.nights()));
		BigDecimal totalAmount = roundCurrency(subtotal.subtract(discountAmount));

		return new PriceBreakdown(
				roundCurrency(roomAmount),
				roundCurrency(extrasAmount),
				roundCurrency(discountAmount),
				totalAmount
		);
	}

	private long calculateNights(LocalDate checkIn, LocalDate checkOut) {
		return Duration.between(checkIn.atStartOfDay(), checkOut.atStartOfDay()).toDays();
	}

	private BigDecimal calculateRoomAmount(BigDecimal basePrice, StayDetails stay) {
		BigDecimal roomAmount = BigDecimal.ZERO;
		long nights = stay.nights();
		for (long night = 0; night < nights; night++) {
			roomAmount = roomAmount.add(calculateDailyRate(basePrice, stay.checkIn().plusDays(night)));
		}
		return roomAmount;
	}

	private BigDecimal calculateDailyRate(BigDecimal basePrice, LocalDate day) {
		BigDecimal rate = basePrice;
		int month = day.getMonthValue();
		if (isPeakSeason(month)) {
			rate = rate.multiply(PEAK_SEASON_MULTIPLIER);
		} else if (isShoulderSeason(month)) {
			rate = rate.multiply(SHOULDER_SEASON_MULTIPLIER);
		}
		if (isWeekendNight(day)) {
			rate = rate.multiply(WEEKEND_MULTIPLIER);
		}
		return rate;
	}

	private boolean isPeakSeason(int month) {
		return month == 7 || month == 8;
	}

	private boolean isShoulderSeason(int month) {
		return month == 6 || month == 9;
	}

	private boolean isWeekendNight(LocalDate day) {
		DayOfWeek dayOfWeek = day.getDayOfWeek();
		return dayOfWeek == DayOfWeek.FRIDAY || dayOfWeek == DayOfWeek.SATURDAY;
	}

	private BigDecimal calculateExtrasAmount(StayDetails stay) {
		long nights = stay.nights();
		BigDecimal extras = BigDecimal.ZERO;
		if (stay.breakfast()) {
			BigDecimal guestNights = BigDecimal.valueOf(stay.totalGuests() * nights);
			extras = extras.add(BREAKFAST_DAILY_RATE.multiply(guestNights));
		}
		if (stay.parking()) {
			extras = extras.add(PARKING_DAILY_RATE.multiply(BigDecimal.valueOf(nights)));
		}
		if (stay.airportTransfer()) {
			extras = extras.add(AIRPORT_TRANSFER_FEE);
		}
		return extras;
	}

	private BigDecimal calculateVipDiscount(BigDecimal subtotal, boolean vip) {
		return vip ? subtotal.multiply(VIP_DISCOUNT_RATE) : BigDecimal.ZERO;
	}

	private BigDecimal calculatePromoDiscount(BigDecimal roomAmount, String promoCode) {
		return SUMMER_PROMO_CODE.equalsIgnoreCase(promoCode)
				? roomAmount.multiply(PROMO_DISCOUNT_RATE)
				: BigDecimal.ZERO;
	}

	private BigDecimal calculateLongStayDiscount(BigDecimal roomAmount, long nights) {
		return nights >= LONG_STAY_MIN_NIGHTS
				? roomAmount.multiply(LONG_STAY_DISCOUNT_RATE)
				: BigDecimal.ZERO;
	}

	private BigDecimal roundCurrency(BigDecimal amount) {
		return amount.setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
	}

	private void validateNewReservationInputs(ReservationRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Reservation request is required");
		}
		List<String> errors = new ArrayList<>();
		if (request.getGuestId() == null) {
			errors.add("Guest is required");
		}
		collectBookingValidationErrors(request, errors);
		throwIfErrorsPresent(errors);
	}

	private void validateUpdatedReservationInputs(UpdateReservationRequest request) {
		List<String> errors = new ArrayList<>();
		collectBookingValidationErrors(request, errors);
		throwIfErrorsPresent(errors);
	}

	private void collectBookingValidationErrors(BookingRequest request, List<String> errors) {
		if (request.getRoomId() == null) {
			errors.add("Room is required");
		}
		LocalDate checkIn = request.getCheckIn();
		LocalDate checkOut = request.getCheckOut();
		if (checkIn == null) {
			errors.add("Check-in date is required");
		}
		if (checkOut == null) {
			errors.add("Check-out date is required");
		}
		if (checkIn != null && checkOut != null && !checkOut.isAfter(checkIn)) {
			errors.add("Check-out must be after check-in");
		}
		if (checkIn != null && checkIn.isBefore(LocalDate.now())) {
			errors.add("Check-in cannot be in the past");
		}
		if (request.getAdults() < 1) {
			errors.add("At least one adult is required");
		}
		if (request.getChildren() < 0) {
			errors.add("Children cannot be negative");
		}
		if (request.getSpecialRequests() != null
				&& request.getSpecialRequests().length() > MAX_SPECIAL_REQUESTS_LENGTH) {
			errors.add("Special requests must not exceed 1000 characters");
		}
		if (request.getSource() == null || !VALID_SOURCES.contains(request.getSource())) {
			errors.add("A valid source is required");
		}
	}

	private void throwIfErrorsPresent(List<String> errors) {
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
	}

	private void ensureEditableReservation(Reservation reservation) {
		if (reservation.getStatus() == ReservationStatus.CHECKED_OUT
				|| reservation.getStatus() == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Completed or cancelled reservation cannot be edited");
		}
	}

	private Room findAvailableRoom(Long roomId, StayDetails stay, Long excludedReservationId) {
		Room room = getRoom(roomId);
		if (!room.isActive()) {
			throw new IllegalStateException("Inactive room cannot be reserved");
		}
		if (stay.totalGuests() > room.getCapacity()) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
		boolean hasConflict = reservations.overlapping(roomId, stay.checkIn(), stay.checkOut()).stream()
				.anyMatch(existing -> excludedReservationId == null
						|| !Objects.equals(existing.getId(), excludedReservationId));
		if (hasConflict) {
			throw new IllegalStateException("Room is not available for these dates");
		}
		return room;
	}

	private Reservation buildNewReservation(ReservationRequest request, Guest guest, Room room, PriceBreakdown price) {
		Reservation reservation = new Reservation();
		applyReservationFields(reservation, request, room, price);
		LocalDateTime createdAt = reservation.getUpdatedAt();
		reservation.setCode("RSV-" + createdAt.format(CODE_TIMESTAMP_FORMAT) + "-" + (reservations.count() + 1));
		reservation.setGuest(guest);
		reservation.setPaidAmount(BigDecimal.ZERO);
		reservation.setPaymentStatus(PaymentStatus.UNPAID);
		reservation.setStatus(hasPositiveDeposit(request) ? ReservationStatus.CONFIRMED : ReservationStatus.PENDING);
		reservation.setCreatedAt(createdAt);
		return reservation;
	}

	private void applyReservationFields(Reservation reservation, BookingRequest request, Room room,
			PriceBreakdown price) {
		reservation.setRoom(room);
		reservation.setCheckInDate(request.getCheckIn());
		reservation.setCheckOutDate(request.getCheckOut());
		reservation.setAdults(request.getAdults());
		reservation.setChildren(request.getChildren());
		reservation.setBreakfast(request.isBreakfast());
		reservation.setParking(request.isParking());
		reservation.setAirportTransfer(request.isAirportTransfer());
		reservation.setSpecialRequests(clean(request.getSpecialRequests()));
		reservation.setSource(request.getSource());
		reservation.setRoomAmount(price.roomAmount());
		reservation.setExtrasAmount(price.extrasAmount());
		reservation.setDiscountAmount(price.discountAmount());
		reservation.setTotalAmount(price.totalAmount());
		reservation.setUpdatedAt(LocalDateTime.now());
	}

	private boolean hasPositiveDeposit(ReservationRequest request) {
		return request.getDeposit() != null && request.getDeposit().compareTo(BigDecimal.ZERO) > 0;
	}

	private void recordDepositIfPresent(Reservation reservation, ReservationRequest request) {
		if (hasPositiveDeposit(request)) {
			PaymentTransaction deposit = new PaymentTransaction(request.getDeposit(), request.getPaymentMethod(),
					"DEPOSIT-" + reservation.getCode(), request.getActor());
			recordPaymentInternal(reservation, deposit);
		}
	}

	private String formatUpdateSummary(Reservation reservation, Room newRoom, UpdateReservationRequest request,
			PriceBreakdown newPrice) {
		return "room=" + reservation.getRoom().getNumber() + "->" + newRoom.getNumber()
				+ ", dates=" + reservation.getCheckInDate() + "/" + reservation.getCheckOutDate()
				+ "->" + request.getCheckIn() + "/" + request.getCheckOut()
				+ ", total=" + reservation.getTotalAmount() + "->" + newPrice.totalAmount();
	}

	private void validateCancellation(Reservation reservation, String reason) {
		if (reservation.getStatus() == ReservationStatus.CHECKED_IN
				|| reservation.getStatus() == ReservationStatus.CHECKED_OUT) {
			throw new IllegalStateException("Checked-in or completed stay cannot be cancelled");
		}
		if (reservation.getStatus() == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Reservation is already cancelled");
		}
		if (reason == null || reason.trim().length() < MIN_REASON_LENGTH) {
			throw new IllegalArgumentException("Cancellation reason must have at least 5 characters");
		}
	}

	private BigDecimal calculateCancellationFee(Reservation reservation, boolean waiveFee) {
		if (waiveFee) {
			return BigDecimal.ZERO;
		}
		long daysUntilArrival = calculateNights(LocalDate.now(), reservation.getCheckInDate());
		if (daysUntilArrival < FULL_FEE_DAYS_THRESHOLD) {
			return reservation.getTotalAmount();
		}
		if (daysUntilArrival < HALF_FEE_DAYS_THRESHOLD) {
			return reservation.getTotalAmount().multiply(HALF_CANCELLATION_RATE);
		}
		if (daysUntilArrival < ONE_NIGHT_FEE_DAYS_THRESHOLD) {
			long stayNights = Math.max(1, calculateNights(reservation.getCheckInDate(), reservation.getCheckOutDate()));
			return reservation.getRoomAmount().divide(BigDecimal.valueOf(stayNights), CURRENCY_SCALE,
					RoundingMode.HALF_UP);
		}
		return BigDecimal.ZERO;
	}

	private void applyCancellationRefund(Reservation reservation, BigDecimal refundAmount, boolean refund) {
		if (refund && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
			payments.save(new Payment(reservation, refundAmount.negate(), "REFUND",
					"CANCEL-" + reservation.getCode(), LocalDateTime.now(), true));
			reservation.setPaidAmount(reservation.getPaidAmount().subtract(refundAmount));
			reservation.setPaymentStatus(PaymentStatus.REFUNDED);
		}
	}

	private void validateCheckIn(Reservation reservation, CheckInRequest request) {
		if (reservation.getStatus() != ReservationStatus.CONFIRMED) {
			throw new IllegalStateException("Only confirmed reservations can check in");
		}
		if (!LocalDate.now().equals(reservation.getCheckInDate())) {
			throw new IllegalStateException("Check-in is allowed only on arrival date");
		}
		if (request.getActualAdults() < 1 || request.totalActualGuests() > reservation.getRoom().getCapacity()) {
			throw new IllegalArgumentException("Invalid guest count");
		}
		if (request.getDocumentNumber() == null || request.getDocumentNumber().trim().length() < MIN_DOCUMENT_LENGTH) {
			throw new IllegalArgumentException("Identity document is required");
		}
		if (!request.isRoomInspected() || !reservation.getRoom().isClean()) {
			throw new IllegalStateException("Room must be inspected and clean");
		}
	}

	private void applyCheckInState(Reservation reservation, CheckInRequest request) {
		LocalDateTime now = LocalDateTime.now();
		reservation.setAdults(request.getActualAdults());
		reservation.setChildren(request.getActualChildren());
		reservation.getGuest().setDocumentNumber(request.getDocumentNumber().trim());
		reservation.setStatus(ReservationStatus.CHECKED_IN);
		reservation.setActualCheckIn(now);
		reservation.setUpdatedAt(now);
		reservation.getRoom().setClean(false);
	}

	private void validateCheckOut(Reservation reservation, CheckOutRequest request) {
		if (reservation.getStatus() != ReservationStatus.CHECKED_IN) {
			throw new IllegalStateException("Only checked-in reservations can check out");
		}
		if (isNegativeOrNull(request.getMinibar())
				|| isNegativeOrNull(request.getDamages())
				|| isNegativeOrNull(request.getLateFee())) {
			throw new IllegalArgumentException("Charges cannot be negative");
		}
	}

	private boolean isNegativeOrNull(BigDecimal amount) {
		return amount == null || amount.signum() < 0;
	}

	private void settleRemainingBalance(Reservation reservation, CheckOutRequest request) {
		BigDecimal balance = reservation.getTotalAmount().subtract(reservation.getPaidAmount());
		if (balance.signum() > 0) {
			PaymentTransaction settlement = new PaymentTransaction(balance, request.getPaymentMethod(),
					request.getPaymentReference(), request.getActor());
			recordPaymentInternal(reservation, settlement);
		}
	}

	private void applyCheckOutState(Reservation reservation) {
		LocalDateTime now = LocalDateTime.now();
		reservation.setStatus(ReservationStatus.CHECKED_OUT);
		reservation.setActualCheckOut(now);
		reservation.setUpdatedAt(now);
		reservation.getRoom().setClean(false);

		Guest guest = reservation.getGuest();
		guest.setStays(guest.getStays() + 1);
		guest.setLoyaltyPoints(
				guest.getLoyaltyPoints() + reservation.getTotalAmount().intValue() / LOYALTY_POINTS_DIVISOR);
	}

	private Payment recordPaymentInternal(Reservation reservation, PaymentTransaction transaction) {
		validatePaymentInputs(transaction);
		Payment payment = payments.save(new Payment(reservation, transaction.amount(), transaction.method(),
				transaction.reference().trim(), LocalDateTime.now(), false));
		reservation.setPaidAmount(reservation.getPaidAmount().add(transaction.amount()));
		reservation.setPaymentStatus(reservation.getPaidAmount().compareTo(reservation.getTotalAmount()) >= 0
				? PaymentStatus.PAID
				: PaymentStatus.PARTIALLY_PAID);
		if (reservation.getStatus() == ReservationStatus.PENDING) {
			reservation.setStatus(ReservationStatus.CONFIRMED);
		}
		reservations.save(reservation);
		recordEvent("PAYMENT", payment.getId(), "RECEIVED", transaction.actor(),
				"reservation=" + reservation.getCode() + ", amount=" + transaction.amount());
		return payment;
	}

	private void validatePaymentInputs(PaymentTransaction transaction) {
		if (transaction.amount() == null || transaction.amount().signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
		if (transaction.method() == null || !VALID_PAYMENT_METHODS.contains(transaction.method())) {
			throw new IllegalArgumentException("Invalid payment method");
		}
		if (transaction.reference() == null || transaction.reference().isBlank()) {
			throw new IllegalArgumentException("Payment reference is required");
		}
	}

	private void validateGuestDetails(GuestRequest request, Long currentGuestId) {
		if (request == null) {
			throw new IllegalArgumentException("Guest request is required");
		}
		List<String> errors = new ArrayList<>();
		if (request.getFirstName() == null || request.getFirstName().trim().length() < MIN_NAME_LENGTH) {
			errors.add("First name must contain at least 2 characters");
		}
		if (request.getLastName() == null || request.getLastName().trim().length() < MIN_NAME_LENGTH) {
			errors.add("Last name must contain at least 2 characters");
		}
		if (request.getEmail() == null || !request.getEmail().matches(EMAIL_REGEX)) {
			errors.add("Valid email is required");
		}
		if (isEmailAlreadyRegistered(request.getEmail(), currentGuestId)) {
			errors.add("Email already registered");
		}
		if (request.getPhone() != null && !request.getPhone().isBlank() && !request.getPhone().matches(PHONE_REGEX)) {
			errors.add("Invalid phone");
		}
		if (request.getCountry() == null || request.getCountry().isBlank()) {
			errors.add("Country is required");
		}
		throwIfErrorsPresent(errors);
	}

	private boolean isEmailAlreadyRegistered(String email, Long currentGuestId) {
		if (email == null) {
			return false;
		}
		Optional<Guest> existing = guests.findByEmailIgnoreCase(email.trim());
		return existing.isPresent()
				&& (currentGuestId == null || !Objects.equals(existing.get().getId(), currentGuestId));
	}

	private void applyGuestProfile(Guest guest, GuestRequest request) {
		guest.setFirstName(request.getFirstName().trim());
		guest.setLastName(request.getLastName().trim());
		guest.setEmail(request.getEmail().trim().toLowerCase());
		guest.setPhone(clean(request.getPhone()));
		guest.setCountry(request.getCountry().trim());
		guest.setDocumentNumber(clean(request.getDocumentNumber()));
		guest.setVip(request.isVip());
	}

	private List<Reservation> filterReservationsForReport(ReportRequest request) {
		return reservations.findAllByOrderByCheckInDateDesc().stream()
				.filter(r -> !r.getCheckInDate().isBefore(request.getFrom())
						&& !r.getCheckInDate().isAfter(request.getTo()))
				.filter(r -> request.isIncludeCancelled() || r.getStatus() != ReservationStatus.CANCELLED)
				.toList();
	}

	private String formatCsvReport(List<Reservation> reportReservations) {
		StringBuilder report = new StringBuilder("code,guest,room,arrival,status,total\n");
		for (Reservation reservation : reportReservations) {
			report.append(reservation.getCode()).append(',')
					.append(reservation.getGuest().getFullName()).append(',')
					.append(reservation.getRoom().getNumber()).append(',')
					.append(reservation.getCheckInDate()).append(',')
					.append(reservation.getStatus()).append(',')
					.append(reservation.getTotalAmount()).append('\n');
		}
		return report.toString();
	}

	private String formatTextReport(ReportRequest request, List<Reservation> reportReservations) {
		BigDecimal revenue = calculateActiveRevenue(reportReservations);
		long nights = calculateTotalNights(reportReservations);

		StringBuilder report = new StringBuilder();
		report.append("HOTEL MANAGEMENT REPORT\nPeriod: ").append(request.getFrom()).append(" - ")
				.append(request.getTo())
				.append("\nReservations: ").append(reportReservations.size())
				.append("\nRoom nights: ").append(nights)
				.append("\nRevenue: EUR ").append(revenue).append('\n');
		if (request.isDetails()) {
			for (Reservation reservation : reportReservations) {
				report.append(reservation.getCode()).append(" | ")
						.append(reservation.getGuest().getFullName()).append(" | room ")
						.append(reservation.getRoom().getNumber()).append(" | ")
						.append(reservation.getStatus()).append(" | EUR ")
						.append(reservation.getTotalAmount()).append('\n');
			}
		}
		return report.toString();
	}

	private BigDecimal calculateActiveRevenue(List<Reservation> reportReservations) {
		return reportReservations.stream()
				.filter(r -> r.getStatus() != ReservationStatus.CANCELLED)
				.map(Reservation::getTotalAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private long calculateTotalNights(List<Reservation> reportReservations) {
		return reportReservations.stream()
				.mapToLong(r -> calculateNights(r.getCheckInDate(), r.getCheckOutDate()))
				.sum();
	}

	private void recordEvent(String entityType, Long entityId, String action, String actor, String details) {
		events.save(new HotelEvent(entityType, entityId, action, actor, details, LocalDateTime.now()));
	}

	private void sendNotification(String recipientEmail, String subject, String body) {
		outbox.add("TO=" + recipientEmail + "|SUBJECT=" + subject + "|BODY=" + body);
	}

	private String clean(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
