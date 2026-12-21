package gr.uoi.cse.hotel.dto;

import java.time.LocalDate;

public class UpdateReservationRequest extends BookingRequest {

	private boolean notifyGuest = true;

	public UpdateReservationRequest() {
	}

	public UpdateReservationRequest(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests, String source,
			String promoCode, String actor, boolean notifyGuest) {
		super(roomId, checkIn, checkOut, adults, children, breakfast, parking, airportTransfer, specialRequests, source,
				promoCode, actor);
		this.notifyGuest = notifyGuest;
	}

	public boolean isNotifyGuest() {
		return notifyGuest;
	}

	public void setNotifyGuest(boolean notifyGuest) {
		this.notifyGuest = notifyGuest;
	}
}
