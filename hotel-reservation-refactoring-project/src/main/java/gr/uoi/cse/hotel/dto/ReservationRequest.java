package gr.uoi.cse.hotel.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public class ReservationRequest extends BookingRequest {

	private Long guestId;
	private BigDecimal deposit = BigDecimal.ZERO;
	private String paymentMethod = "CARD";
	private boolean sendConfirmation = true;

	public ReservationRequest() {
	}

	public ReservationRequest(Long guestId, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, BigDecimal deposit, String paymentMethod, String actor,
			boolean sendConfirmation) {
		super(roomId, checkIn, checkOut, adults, children, breakfast, parking, airportTransfer, specialRequests, source,
				promoCode, actor);
		this.guestId = guestId;
		this.deposit = deposit;
		this.paymentMethod = paymentMethod;
		this.sendConfirmation = sendConfirmation;
	}

	public Long getGuestId() {
		return guestId;
	}

	public void setGuestId(Long guestId) {
		this.guestId = guestId;
	}

	public BigDecimal getDeposit() {
		return deposit;
	}

	public void setDeposit(BigDecimal deposit) {
		this.deposit = deposit;
	}

	public String getPaymentMethod() {
		return paymentMethod;
	}

	public void setPaymentMethod(String paymentMethod) {
		this.paymentMethod = paymentMethod;
	}

	public boolean isSendConfirmation() {
		return sendConfirmation;
	}

	public void setSendConfirmation(boolean sendConfirmation) {
		this.sendConfirmation = sendConfirmation;
	}
}
