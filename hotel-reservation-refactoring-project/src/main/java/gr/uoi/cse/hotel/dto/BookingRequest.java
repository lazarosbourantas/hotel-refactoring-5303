package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;

public abstract class BookingRequest extends StayRequest {

	private String specialRequests;
	private String source;
	private String actor = "reception";

	protected BookingRequest() {
	}

	protected BookingRequest(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests, String source,
			String promoCode, String actor) {
		super(roomId, checkIn, checkOut, adults, children, breakfast, parking, airportTransfer, promoCode);
		this.specialRequests = specialRequests;
		this.source = source;
		this.actor = actor;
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

	public String getActor() {
		return actor;
	}

	public void setActor(String actor) {
		this.actor = actor;
	}
}
