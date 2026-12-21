package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;

public class QuoteRequest extends StayRequest {

	private boolean vip;

	public QuoteRequest() {
		setAdults(1);
	}

	public QuoteRequest(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			boolean breakfast, boolean parking, boolean transfer, String promoCode, boolean vip) {
		super(roomId, checkIn, checkOut, adults, children, breakfast, parking, transfer, promoCode);
		this.vip = vip;
	}

	public boolean isTransfer() {
		return isAirportTransfer();
	}

	public void setTransfer(boolean transfer) {
		setAirportTransfer(transfer);
	}

	public boolean isVip() {
		return vip;
	}

	public void setVip(boolean vip) {
		this.vip = vip;
	}
}
