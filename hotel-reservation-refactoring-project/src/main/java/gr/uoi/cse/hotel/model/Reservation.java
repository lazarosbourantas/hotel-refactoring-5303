package gr.uoi.cse.hotel.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "reservations")
public class Reservation {

	private static final long FULL_FEE_THRESHOLD_DAYS = 1;
	private static final long HALF_FEE_THRESHOLD_DAYS = 3;
	private static final long SINGLE_NIGHT_FEE_THRESHOLD_DAYS = 7;
	private static final BigDecimal HALF_CANCELLATION_FEE_RATE = new BigDecimal("0.50");
	private static final int CURRENCY_SCALE = 2;
	private static final int MIN_DOCUMENT_NUMBER_LENGTH = 5;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(unique = true)
	private String code;

	@ManyToOne(optional = false)
	private Guest guest;

	@ManyToOne(optional = false)
	private Room room;

	private LocalDate checkInDate;
	private LocalDate checkOutDate;
	private int adults;
	private int children;

	@Enumerated(EnumType.STRING)
	private ReservationStatus status;

	@Enumerated(EnumType.STRING)
	private PaymentStatus paymentStatus;

	private boolean breakfast;
	private boolean parking;
	private boolean airportTransfer;
	private String specialRequests;
	private String source;

	private BigDecimal roomAmount;
	private BigDecimal extrasAmount;
	private BigDecimal discountAmount;
	private BigDecimal totalAmount;
	private BigDecimal paidAmount;

	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	private LocalDateTime actualCheckIn;
	private LocalDateTime actualCheckOut;

	public Reservation() {
	}

	public String getGuestEmail() {
		return guest.getEmail();
	}

	public String getGuestFullName() {
		return guest.getFullName();
	}

	public boolean isVipGuest() {
		return guest.isVip();
	}

	public String getRoomNumber() {
		return room.getNumber();
	}

	public long getStayNights() {
		return Duration.between(checkInDate.atStartOfDay(), checkOutDate.atStartOfDay()).toDays();
	}

	public boolean isCancelled() {
		return status == ReservationStatus.CANCELLED;
	}

	public boolean isUnpaidActive() {
		return paymentStatus != PaymentStatus.PAID && !isCancelled();
	}

	public boolean matchesQuery(String normalizedQuery) {
		return code.toLowerCase().contains(normalizedQuery)
				|| getGuestFullName().toLowerCase().contains(normalizedQuery)
				|| getGuestEmail().toLowerCase().contains(normalizedQuery)
				|| getRoomNumber().toLowerCase().contains(normalizedQuery);
	}

	public void ensureEditable() {
		if (status == ReservationStatus.CHECKED_OUT || status == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Completed or cancelled reservation cannot be edited");
		}
	}

	public void ensureCancellable() {
		if (status == ReservationStatus.CHECKED_IN || status == ReservationStatus.CHECKED_OUT) {
			throw new IllegalStateException("Checked-in or completed stay cannot be cancelled");
		}
		if (status == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Reservation is already cancelled");
		}
	}

	public BigDecimal calculateCancellationFee(LocalDate cancellationDate, boolean waiveFee) {
		if (waiveFee) {
			return BigDecimal.ZERO;
		}
		LocalDate referenceDate = cancellationDate != null ? cancellationDate : LocalDate.now();
		long daysUntilArrival = Duration.between(referenceDate.atStartOfDay(), checkInDate.atStartOfDay()).toDays();
		if (daysUntilArrival < FULL_FEE_THRESHOLD_DAYS) {
			return totalAmount != null ? totalAmount : BigDecimal.ZERO;
		}
		if (daysUntilArrival < HALF_FEE_THRESHOLD_DAYS) {
			return totalAmount != null ? totalAmount.multiply(HALF_CANCELLATION_FEE_RATE) : BigDecimal.ZERO;
		}
		if (daysUntilArrival < SINGLE_NIGHT_FEE_THRESHOLD_DAYS) {
			long stayNights = Math.max(1, getStayNights());
			return roomAmount != null
					? roomAmount.divide(BigDecimal.valueOf(stayNights), CURRENCY_SCALE, RoundingMode.HALF_UP)
					: BigDecimal.ZERO;
		}
		return BigDecimal.ZERO;
	}

	public BigDecimal calculateRefundableAmount(BigDecimal cancellationFee) {
		return paidAmount.subtract(cancellationFee).max(BigDecimal.ZERO);
	}

	public void markCancelled(LocalDateTime timestamp) {
		this.status = ReservationStatus.CANCELLED;
		this.updatedAt = timestamp;
	}

	public void recordPayment(BigDecimal amount) {
		this.paidAmount = this.paidAmount.add(amount);
		this.paymentStatus = this.paidAmount.compareTo(this.totalAmount) >= 0
				? PaymentStatus.PAID
				: PaymentStatus.PARTIALLY_PAID;
		if (this.status == ReservationStatus.PENDING) {
			this.status = ReservationStatus.CONFIRMED;
		}
	}

	public void recordRefund(BigDecimal refundAmount) {
		this.paidAmount = this.paidAmount.subtract(refundAmount);
		this.paymentStatus = PaymentStatus.REFUNDED;
	}

	public void checkIn(int actualAdults, int actualChildren, String documentNumber, boolean roomInspected,
			LocalDate today, LocalDateTime timestamp) {
		if (status != ReservationStatus.CONFIRMED) {
			throw new IllegalStateException("Only confirmed reservations can check in");
		}
		if (!today.equals(checkInDate)) {
			throw new IllegalStateException("Check-in is allowed only on arrival date");
		}
		if (actualAdults < 1 || !room.canAccommodate(actualAdults + actualChildren)) {
			throw new IllegalArgumentException("Invalid guest count");
		}
		if (documentNumber == null || documentNumber.trim().length() < MIN_DOCUMENT_NUMBER_LENGTH) {
			throw new IllegalArgumentException("Identity document is required");
		}
		if (!roomInspected || !room.isClean()) {
			throw new IllegalStateException("Room must be inspected and clean");
		}

		this.adults = actualAdults;
		this.children = actualChildren;
		this.guest.setDocumentNumber(documentNumber.trim());
		this.status = ReservationStatus.CHECKED_IN;
		this.actualCheckIn = timestamp;
		this.updatedAt = timestamp;
		this.room.markDirty();
	}

	public void ensureCheckedIn() {
		if (status != ReservationStatus.CHECKED_IN) {
			throw new IllegalStateException("Only checked-in reservations can check out");
		}
	}

	public void addIncidentalCharges(BigDecimal charges) {
		this.totalAmount = this.totalAmount.add(charges);
	}

	public BigDecimal outstandingBalance() {
		return this.totalAmount.subtract(this.paidAmount);
	}

	public void completeCheckOut(LocalDateTime timestamp) {
		this.status = ReservationStatus.CHECKED_OUT;
		this.actualCheckOut = timestamp;
		this.updatedAt = timestamp;
		this.room.markDirty();
		this.guest.recordCompletedStay(this.totalAmount);
	}

	public Long getId() {
		return id;
	}

	public String getCode() {
		return code;
	}

	public void setCode(String code) {
		this.code = code;
	}

	public Guest getGuest() {
		return guest;
	}

	public void setGuest(Guest guest) {
		this.guest = guest;
	}

	public Room getRoom() {
		return room;
	}

	public void setRoom(Room room) {
		this.room = room;
	}

	public LocalDate getCheckInDate() {
		return checkInDate;
	}

	public void setCheckInDate(LocalDate checkInDate) {
		this.checkInDate = checkInDate;
	}

	public LocalDate getCheckOutDate() {
		return checkOutDate;
	}

	public void setCheckOutDate(LocalDate checkOutDate) {
		this.checkOutDate = checkOutDate;
	}

	public int getAdults() {
		return adults;
	}

	public void setAdults(int adults) {
		this.adults = adults;
	}

	public int getChildren() {
		return children;
	}

	public void setChildren(int children) {
		this.children = children;
	}

	public ReservationStatus getStatus() {
		return status;
	}

	public void setStatus(ReservationStatus status) {
		this.status = status;
	}

	public PaymentStatus getPaymentStatus() {
		return paymentStatus;
	}

	public void setPaymentStatus(PaymentStatus paymentStatus) {
		this.paymentStatus = paymentStatus;
	}

	public boolean isBreakfast() {
		return breakfast;
	}

	public void setBreakfast(boolean breakfast) {
		this.breakfast = breakfast;
	}

	public boolean isParking() {
		return parking;
	}

	public void setParking(boolean parking) {
		this.parking = parking;
	}

	public boolean isAirportTransfer() {
		return airportTransfer;
	}

	public void setAirportTransfer(boolean airportTransfer) {
		this.airportTransfer = airportTransfer;
	}

	public String getSpecialRequests() {
		return specialRequests;
	}

	public void setSpecialRequests(String specialRequests) {
		this.specialRequests = specialRequests;
	}

	public String getSource() {
		return source;
	}

	public void setSource(String source) {
		this.source = source;
	}

	public BigDecimal getRoomAmount() {
		return roomAmount;
	}

	public void setRoomAmount(BigDecimal roomAmount) {
		this.roomAmount = roomAmount;
	}

	public BigDecimal getExtrasAmount() {
		return extrasAmount;
	}

	public void setExtrasAmount(BigDecimal extrasAmount) {
		this.extrasAmount = extrasAmount;
	}

	public BigDecimal getDiscountAmount() {
		return discountAmount;
	}

	public void setDiscountAmount(BigDecimal discountAmount) {
		this.discountAmount = discountAmount;
	}

	public BigDecimal getTotalAmount() {
		return totalAmount;
	}

	public void setTotalAmount(BigDecimal totalAmount) {
		this.totalAmount = totalAmount;
	}

	public BigDecimal getPaidAmount() {
		return paidAmount;
	}

	public void setPaidAmount(BigDecimal paidAmount) {
		this.paidAmount = paidAmount;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(LocalDateTime updatedAt) {
		this.updatedAt = updatedAt;
	}

	public LocalDateTime getActualCheckIn() {
		return actualCheckIn;
	}

	public void setActualCheckIn(LocalDateTime actualCheckIn) {
		this.actualCheckIn = actualCheckIn;
	}

	public LocalDateTime getActualCheckOut() {
		return actualCheckOut;
	}

	public void setActualCheckOut(LocalDateTime actualCheckOut) {
		this.actualCheckOut = actualCheckOut;
	}
}
