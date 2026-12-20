package gr.uoi.cse.hotel.service;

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
	private static final int BREAKFAST_DAILY_RATE = 12;
	private static final int PARKING_DAILY_RATE = 8;
	private static final BigDecimal AIRPORT_TRANSFER_FEE = new BigDecimal("45");
	private static final BigDecimal VIP_DISCOUNT_RATE = new BigDecimal("0.10");
	private static final BigDecimal PROMO_DISCOUNT_RATE = new BigDecimal("0.10");
	private static final BigDecimal LONG_STAY_DISCOUNT_RATE = new BigDecimal("0.07");
	private static final String SUMMER_PROMO_CODE = "SUMMER10";
	private static final long LONG_STAY_MIN_NIGHTS = 7;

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

	public List<Reservation> searchReservations(String query, String status, LocalDate from, LocalDate to,
			String source, boolean unpaidOnly) {
		return reservations.findAllByOrderByCheckInDateDesc().stream()
				.filter(reservation -> matchesSearchQuery(reservation, query))
				.filter(reservation -> matchesStatus(reservation, status))
				.filter(reservation -> from == null || !reservation.getCheckOutDate().isBefore(from))
				.filter(reservation -> to == null || !reservation.getCheckInDate().isAfter(to))
				.filter(reservation -> matchesSource(reservation, source))
				.filter(reservation -> !unpaidOnly || isUnpaidActive(reservation))
				.toList();
	}

	public BigDecimal quoteReservation(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			boolean breakfast, boolean parking, boolean transfer, String promoCode, boolean vip) {
		validateQuoteInputs(roomId, checkIn, checkOut);
		Room room = getRoom(roomId);
		int totalGuests = adults + children;
		if (adults < 1 || totalGuests > room.getCapacity()) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}

		long nights = calculateNights(checkIn, checkOut);
		BigDecimal roomAmount = calculateRoomAmount(room, checkIn, nights);
		BigDecimal extras = calculateExtrasAmount(nights, totalGuests, breakfast, parking, transfer);
		BigDecimal discount = calculateDiscountAmount(roomAmount.add(extras), roomAmount, vip, promoCode, nights);
		return calculateTotalAmount(roomAmount, extras, discount);
	}

	public Reservation createReservation(Long guestId, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, BigDecimal deposit, String paymentMethod, String actor,
			boolean sendConfirmation) {
		validateNewReservationInputs(guestId, roomId, checkIn, checkOut, adults, children, specialRequests, source);
		Guest guest = getGuest(guestId);
		int totalGuests = adults + children;
		Room room = findAvailableRoom(roomId, checkIn, checkOut, totalGuests, null);

		long nights = calculateNights(checkIn, checkOut);
		BigDecimal roomAmount = calculateRoomAmount(room, checkIn, nights);
		BigDecimal extras = calculateExtrasAmount(nights, totalGuests, breakfast, parking, airportTransfer);
		BigDecimal discount = calculateDiscountAmount(roomAmount.add(extras), roomAmount, guest.isVip(), promoCode, nights);
		BigDecimal total = calculateTotalAmount(roomAmount, extras, discount);

		LocalDateTime now = LocalDateTime.now();
		Reservation reservation = buildNewReservation(guest, room, checkIn, checkOut, adults, children,
				breakfast, parking, airportTransfer, specialRequests, source, roomAmount, extras, discount, total,
				deposit, now);
		reservation = reservations.save(reservation);

		if (hasPositiveDeposit(deposit)) {
			recordPaymentInternal(reservation, deposit, paymentMethod, "DEPOSIT-" + reservation.getCode(), actor);
		}
		recordEvent("RESERVATION", reservation.getId(), "CREATED", actor,
				"room=" + room.getNumber() + ", total=" + total);
		if (sendConfirmation) {
			sendNotification(guest.getEmail(), "Reservation " + reservation.getCode(),
					"Stay " + checkIn + " to " + checkOut + ", total EUR " + total);
		}
		return reservation;
	}

	public Reservation updateReservation(Long id, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, String actor, boolean notifyGuest) {
		Reservation reservation = getReservation(id);
		validateUpdatedReservationInputs(roomId, checkIn, checkOut, adults, children, specialRequests, source);
		ensureEditableReservation(reservation);

		int totalGuests = adults + children;
		Room room = findAvailableRoom(roomId, checkIn, checkOut, totalGuests, id);

		long nights = calculateNights(checkIn, checkOut);
		BigDecimal roomAmount = calculateRoomAmount(room, checkIn, nights);
		BigDecimal extras = calculateExtrasAmount(nights, totalGuests, breakfast, parking, airportTransfer);
		BigDecimal discount = calculateDiscountAmount(roomAmount.add(extras), roomAmount,
				reservation.getGuest().isVip(), promoCode, nights);
		BigDecimal total = calculateTotalAmount(roomAmount, extras, discount);

		String changes = formatUpdateSummary(reservation, room, checkIn, checkOut, total);
		applyReservationFields(reservation, room, checkIn, checkOut, adults, children, breakfast, parking,
				airportTransfer, specialRequests, source, roomAmount, extras, discount, total, LocalDateTime.now());
		reservations.save(reservation);

		recordEvent("RESERVATION", id, "UPDATED", actor, changes);
		if (notifyGuest) {
			sendNotification(reservation.getGuest().getEmail(), "Reservation updated", changes);
		}
		return reservation;
	}

	public Reservation cancelReservation(Long id, String reason, boolean waiveFee, boolean refund, String actor,
			boolean notifyGuest) {
		Reservation reservation = getReservation(id);
		validateCancellation(reservation, reason);

		BigDecimal fee = calculateCancellationFee(reservation, waiveFee);
		BigDecimal refundAmount = reservation.getPaidAmount().subtract(fee).max(BigDecimal.ZERO);
		applyCancellationRefund(reservation, refundAmount, refund);

		reservation.setStatus(ReservationStatus.CANCELLED);
		reservation.setUpdatedAt(LocalDateTime.now());
		reservations.save(reservation);

		recordEvent("RESERVATION", id, "CANCELLED", actor,
				"reason=" + reason.trim() + ", fee=" + fee + ", refund=" + refundAmount);
		if (notifyGuest) {
			sendNotification(reservation.getGuest().getEmail(), "Reservation cancelled",
					"Cancellation fee EUR " + fee + ", refund EUR " + refundAmount);
		}
		return reservation;
	}

	public Reservation checkIn(Long id, int actualAdults, int actualChildren, String documentNumber,
			boolean roomInspected, String notes, String actor, boolean sendWelcome) {
		Reservation reservation = getReservation(id);
		validateCheckIn(reservation, actualAdults, actualChildren, documentNumber, roomInspected);

		applyCheckInState(reservation, actualAdults, actualChildren, documentNumber.trim());
		reservations.save(reservation);
		guests.save(reservation.getGuest());
		rooms.save(reservation.getRoom());

		recordEvent("RESERVATION", id, "CHECKED_IN", actor,
				"guests=" + (actualAdults + actualChildren) + ", notes=" + clean(notes));
		if (sendWelcome) {
			sendNotification(reservation.getGuest().getEmail(), "Welcome",
					"Welcome to our hotel. Room " + reservation.getRoom().getNumber());
		}
		return reservation;
	}

	public Reservation checkOut(Long id, BigDecimal minibar, BigDecimal damages, BigDecimal lateFee,
			String paymentMethod, String paymentReference, String actor, boolean emailInvoice) {
		Reservation reservation = getReservation(id);
		validateCheckOut(reservation, minibar, damages, lateFee);

		BigDecimal extraCharges = minibar.add(damages).add(lateFee);
		reservation.setTotalAmount(reservation.getTotalAmount().add(extraCharges));
		settleRemainingBalance(reservation, paymentMethod, paymentReference, actor);

		applyCheckOutState(reservation);
		reservations.save(reservation);
		rooms.save(reservation.getRoom());
		guests.save(reservation.getGuest());

		recordEvent("RESERVATION", id, "CHECKED_OUT", actor,
				"extra charges=" + extraCharges + ", total=" + reservation.getTotalAmount());
		if (emailInvoice) {
			sendNotification(reservation.getGuest().getEmail(), "Invoice " + reservation.getCode(),
					"Total EUR " + reservation.getTotalAmount() + ", paid EUR " + reservation.getPaidAmount());
		}
		return reservation;
	}

	public Payment recordPayment(Long id, BigDecimal amount, String method, String reference, String actor,
			boolean sendReceipt) {
		Reservation reservation = getReservation(id);
		Payment payment = recordPaymentInternal(reservation, amount, method, reference, actor);
		if (sendReceipt) {
			sendNotification(reservation.getGuest().getEmail(), "Payment receipt",
					"Received EUR " + amount + " for " + reservation.getCode());
		}
		return payment;
	}

	public Guest createGuest(String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendWelcome) {
		validateGuestDetails(firstName, lastName, email, phone, country, null);
		Guest guest = new Guest();
		applyGuestProfile(guest, firstName, lastName, email, phone, country, documentNumber, vip);
		guest = guests.save(guest);

		recordEvent("GUEST", guest.getId(), "CREATED", actor, "email=" + guest.getEmail() + ", vip=" + vip);
		if (sendWelcome) {
			sendNotification(guest.getEmail(), "Welcome", "Welcome " + guest.getFirstName());
		}
		return guest;
	}

	public Guest updateGuest(Long id, String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendNotice) {
		Guest guest = getGuest(id);
		validateGuestDetails(firstName, lastName, email, phone, country, id);
		String changes = guest.getEmail() + "->" + email;
		applyGuestProfile(guest, firstName, lastName, email, phone, country, documentNumber, vip);
		guests.save(guest);

		recordEvent("GUEST", id, "UPDATED", actor, changes);
		if (sendNotice) {
			sendNotification(guest.getEmail(), "Profile updated", "Your guest profile was updated");
		}
		return guest;
	}

	public String managementReport(LocalDate from, LocalDate to, boolean includeCancelled, boolean details,
			String format) {
		if (from == null || to == null || to.isBefore(from)) {
			throw new IllegalArgumentException("Invalid report dates");
		}
		List<Reservation> reportReservations = filterReservationsForReport(from, to, includeCancelled);
		String reportContent = "CSV".equalsIgnoreCase(format)
				? formatCsvReport(reportReservations)
				: formatTextReport(from, to, reportReservations, details);

		recordEvent("REPORT", null, "GENERATED", "manager",
				"period=" + from + "/" + to + ", rows=" + reportReservations.size());
		return reportContent;
	}

	public void markRoomClean(Long id, boolean inspected, String employee) {
		Room room = getRoom(id);
		if (!inspected) {
			throw new IllegalArgumentException("Room inspection is required");
		}
		room.setClean(true);
		rooms.save(room);
		recordEvent("ROOM", id, "CLEANED", employee, "room=" + room.getNumber());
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

	private void validateQuoteInputs(Long roomId, LocalDate checkIn, LocalDate checkOut) {
		if (roomId == null) {
			throw new IllegalArgumentException("Room is required");
		}
		if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
			throw new IllegalArgumentException("Check-out must be after check-in");
		}
	}

	private long calculateNights(LocalDate checkIn, LocalDate checkOut) {
		return Duration.between(checkIn.atStartOfDay(), checkOut.atStartOfDay()).toDays();
	}

	private BigDecimal calculateRoomAmount(Room room, LocalDate checkIn, long nights) {
		BigDecimal roomAmount = BigDecimal.ZERO;
		for (long night = 0; night < nights; night++) {
			roomAmount = roomAmount.add(calculateDailyRate(room.getBasePrice(), checkIn.plusDays(night)));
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

	private BigDecimal calculateExtrasAmount(long nights, int totalGuests, boolean breakfast, boolean parking,
			boolean transfer) {
		BigDecimal extras = BigDecimal.ZERO;
		if (breakfast) {
			extras = extras.add(BigDecimal.valueOf(BREAKFAST_DAILY_RATE * totalGuests * nights));
		}
		if (parking) {
			extras = extras.add(BigDecimal.valueOf(PARKING_DAILY_RATE * nights));
		}
		if (transfer) {
			extras = extras.add(AIRPORT_TRANSFER_FEE);
		}
		return extras;
	}

	private BigDecimal calculateDiscountAmount(BigDecimal subtotal, BigDecimal roomAmount, boolean vip,
			String promoCode, long nights) {
		BigDecimal discount = BigDecimal.ZERO;
		if (vip) {
			discount = discount.add(subtotal.multiply(VIP_DISCOUNT_RATE));
		}
		if (SUMMER_PROMO_CODE.equalsIgnoreCase(promoCode)) {
			discount = discount.add(roomAmount.multiply(PROMO_DISCOUNT_RATE));
		}
		if (nights >= LONG_STAY_MIN_NIGHTS) {
			discount = discount.add(roomAmount.multiply(LONG_STAY_DISCOUNT_RATE));
		}
		return discount;
	}

	private BigDecimal calculateTotalAmount(BigDecimal roomAmount, BigDecimal extras, BigDecimal discount) {
		return roomAmount.add(extras).subtract(discount).setScale(2, RoundingMode.HALF_UP);
	}

	private void validateNewReservationInputs(Long guestId, Long roomId, LocalDate checkIn, LocalDate checkOut,
			int adults, int children, String specialRequests, String source) {
		List<String> errors = new ArrayList<>();
		if (guestId == null) {
			errors.add("Guest is required");
		}
		collectBookingValidationErrors(roomId, checkIn, checkOut, adults, children, specialRequests, source, errors);
		throwIfErrorsPresent(errors);
	}

	private void validateUpdatedReservationInputs(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, String specialRequests, String source) {
		List<String> errors = new ArrayList<>();
		collectBookingValidationErrors(roomId, checkIn, checkOut, adults, children, specialRequests, source, errors);
		throwIfErrorsPresent(errors);
	}

	private void collectBookingValidationErrors(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, String specialRequests, String source, List<String> errors) {
		if (roomId == null) {
			errors.add("Room is required");
		}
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
		if (adults < 1) {
			errors.add("At least one adult is required");
		}
		if (children < 0) {
			errors.add("Children cannot be negative");
		}
		if (specialRequests != null && specialRequests.length() > MAX_SPECIAL_REQUESTS_LENGTH) {
			errors.add("Special requests must not exceed 1000 characters");
		}
		if (source == null || !VALID_SOURCES.contains(source)) {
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

	private Room findAvailableRoom(Long roomId, LocalDate checkIn, LocalDate checkOut, int totalGuests,
			Long excludedReservationId) {
		Room room = getRoom(roomId);
		if (!room.isActive()) {
			throw new IllegalStateException("Inactive room cannot be reserved");
		}
		if (totalGuests > room.getCapacity()) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
		boolean hasConflict = reservations.overlapping(roomId, checkIn, checkOut).stream()
				.anyMatch(existing -> excludedReservationId == null
						|| !Objects.equals(existing.getId(), excludedReservationId));
		if (hasConflict) {
			throw new IllegalStateException("Room is not available for these dates");
		}
		return room;
	}

	private Reservation buildNewReservation(Guest guest, Room room, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, BigDecimal roomAmount, BigDecimal extras, BigDecimal discount, BigDecimal total,
			BigDecimal deposit, LocalDateTime now) {
		Reservation reservation = new Reservation();
		reservation.setCode("RSV-" + now.format(CODE_TIMESTAMP_FORMAT) + "-" + (reservations.count() + 1));
		reservation.setGuest(guest);
		applyReservationFields(reservation, room, checkIn, checkOut, adults, children, breakfast, parking,
				airportTransfer, specialRequests, source, roomAmount, extras, discount, total, now);
		reservation.setPaidAmount(BigDecimal.ZERO);
		reservation.setPaymentStatus(PaymentStatus.UNPAID);
		reservation.setStatus(hasPositiveDeposit(deposit) ? ReservationStatus.CONFIRMED : ReservationStatus.PENDING);
		reservation.setCreatedAt(now);
		return reservation;
	}

	private void applyReservationFields(Reservation reservation, Room room, LocalDate checkIn, LocalDate checkOut,
			int adults, int children, boolean breakfast, boolean parking, boolean airportTransfer,
			String specialRequests, String source, BigDecimal roomAmount, BigDecimal extras, BigDecimal discount,
			BigDecimal total, LocalDateTime updatedAt) {
		reservation.setRoom(room);
		reservation.setCheckInDate(checkIn);
		reservation.setCheckOutDate(checkOut);
		reservation.setAdults(adults);
		reservation.setChildren(children);
		reservation.setBreakfast(breakfast);
		reservation.setParking(parking);
		reservation.setAirportTransfer(airportTransfer);
		reservation.setSpecialRequests(clean(specialRequests));
		reservation.setSource(source);
		reservation.setRoomAmount(roomAmount.setScale(2, RoundingMode.HALF_UP));
		reservation.setExtrasAmount(extras);
		reservation.setDiscountAmount(discount.setScale(2, RoundingMode.HALF_UP));
		reservation.setTotalAmount(total);
		reservation.setUpdatedAt(updatedAt);
	}

	private boolean hasPositiveDeposit(BigDecimal deposit) {
		return deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0;
	}

	private String formatUpdateSummary(Reservation reservation, Room newRoom, LocalDate checkIn, LocalDate checkOut,
			BigDecimal newTotal) {
		return "room=" + reservation.getRoom().getNumber() + "->" + newRoom.getNumber()
				+ ", dates=" + reservation.getCheckInDate() + "/" + reservation.getCheckOutDate()
				+ "->" + checkIn + "/" + checkOut
				+ ", total=" + reservation.getTotalAmount() + "->" + newTotal;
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
			return reservation.getRoomAmount().divide(BigDecimal.valueOf(stayNights), 2, RoundingMode.HALF_UP);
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

	private void validateCheckIn(Reservation reservation, int actualAdults, int actualChildren, String documentNumber,
			boolean roomInspected) {
		if (reservation.getStatus() != ReservationStatus.CONFIRMED) {
			throw new IllegalStateException("Only confirmed reservations can check in");
		}
		if (!LocalDate.now().equals(reservation.getCheckInDate())) {
			throw new IllegalStateException("Check-in is allowed only on arrival date");
		}
		if (actualAdults < 1 || actualAdults + actualChildren > reservation.getRoom().getCapacity()) {
			throw new IllegalArgumentException("Invalid guest count");
		}
		if (documentNumber == null || documentNumber.trim().length() < MIN_DOCUMENT_LENGTH) {
			throw new IllegalArgumentException("Identity document is required");
		}
		if (!roomInspected || !reservation.getRoom().isClean()) {
			throw new IllegalStateException("Room must be inspected and clean");
		}
	}

	private void applyCheckInState(Reservation reservation, int actualAdults, int actualChildren,
			String trimmedDocument) {
		LocalDateTime now = LocalDateTime.now();
		reservation.setAdults(actualAdults);
		reservation.setChildren(actualChildren);
		reservation.getGuest().setDocumentNumber(trimmedDocument);
		reservation.setStatus(ReservationStatus.CHECKED_IN);
		reservation.setActualCheckIn(now);
		reservation.setUpdatedAt(now);
		reservation.getRoom().setClean(false);
	}

	private void validateCheckOut(Reservation reservation, BigDecimal minibar, BigDecimal damages, BigDecimal lateFee) {
		if (reservation.getStatus() != ReservationStatus.CHECKED_IN) {
			throw new IllegalStateException("Only checked-in reservations can check out");
		}
		if (isNegativeOrNull(minibar) || isNegativeOrNull(damages) || isNegativeOrNull(lateFee)) {
			throw new IllegalArgumentException("Charges cannot be negative");
		}
	}

	private boolean isNegativeOrNull(BigDecimal amount) {
		return amount == null || amount.signum() < 0;
	}

	private void settleRemainingBalance(Reservation reservation, String paymentMethod, String paymentReference,
			String actor) {
		BigDecimal balance = reservation.getTotalAmount().subtract(reservation.getPaidAmount());
		if (balance.signum() > 0) {
			recordPaymentInternal(reservation, balance, paymentMethod, paymentReference, actor);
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
		guest.setLoyaltyPoints(guest.getLoyaltyPoints() + reservation.getTotalAmount().intValue() / LOYALTY_POINTS_DIVISOR);
	}

	private Payment recordPaymentInternal(Reservation reservation, BigDecimal amount, String method, String reference,
			String actor) {
		validatePaymentInputs(amount, method, reference);
		Payment payment = payments.save(
				new Payment(reservation, amount, method, reference.trim(), LocalDateTime.now(), false));
		reservation.setPaidAmount(reservation.getPaidAmount().add(amount));
		reservation.setPaymentStatus(reservation.getPaidAmount().compareTo(reservation.getTotalAmount()) >= 0
				? PaymentStatus.PAID
				: PaymentStatus.PARTIALLY_PAID);
		if (reservation.getStatus() == ReservationStatus.PENDING) {
			reservation.setStatus(ReservationStatus.CONFIRMED);
		}
		reservations.save(reservation);
		recordEvent("PAYMENT", payment.getId(), "RECEIVED", actor,
				"reservation=" + reservation.getCode() + ", amount=" + amount);
		return payment;
	}

	private void validatePaymentInputs(BigDecimal amount, String method, String reference) {
		if (amount == null || amount.signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
		if (method == null || !VALID_PAYMENT_METHODS.contains(method)) {
			throw new IllegalArgumentException("Invalid payment method");
		}
		if (reference == null || reference.isBlank()) {
			throw new IllegalArgumentException("Payment reference is required");
		}
	}

	private void validateGuestDetails(String firstName, String lastName, String email, String phone, String country,
			Long currentGuestId) {
		List<String> errors = new ArrayList<>();
		if (firstName == null || firstName.trim().length() < MIN_NAME_LENGTH) {
			errors.add("First name must contain at least 2 characters");
		}
		if (lastName == null || lastName.trim().length() < MIN_NAME_LENGTH) {
			errors.add("Last name must contain at least 2 characters");
		}
		if (email == null || !email.matches(EMAIL_REGEX)) {
			errors.add("Valid email is required");
		}
		if (isEmailAlreadyRegistered(email, currentGuestId)) {
			errors.add("Email already registered");
		}
		if (phone != null && !phone.isBlank() && !phone.matches(PHONE_REGEX)) {
			errors.add("Invalid phone");
		}
		if (country == null || country.isBlank()) {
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

	private void applyGuestProfile(Guest guest, String firstName, String lastName, String email, String phone,
			String country, String documentNumber, boolean vip) {
		guest.setFirstName(firstName.trim());
		guest.setLastName(lastName.trim());
		guest.setEmail(email.trim().toLowerCase());
		guest.setPhone(clean(phone));
		guest.setCountry(country.trim());
		guest.setDocumentNumber(clean(documentNumber));
		guest.setVip(vip);
	}

	private List<Reservation> filterReservationsForReport(LocalDate from, LocalDate to, boolean includeCancelled) {
		return reservations.findAllByOrderByCheckInDateDesc().stream()
				.filter(r -> !r.getCheckInDate().isBefore(from) && !r.getCheckInDate().isAfter(to))
				.filter(r -> includeCancelled || r.getStatus() != ReservationStatus.CANCELLED)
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

	private String formatTextReport(LocalDate from, LocalDate to, List<Reservation> reportReservations,
			boolean details) {
		BigDecimal revenue = calculateActiveRevenue(reportReservations);
		long nights = calculateTotalNights(reportReservations);

		StringBuilder report = new StringBuilder();
		report.append("HOTEL MANAGEMENT REPORT\nPeriod: ").append(from).append(" - ").append(to)
				.append("\nReservations: ").append(reportReservations.size())
				.append("\nRoom nights: ").append(nights)
				.append("\nRevenue: EUR ").append(revenue).append('\n');
		if (details) {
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
