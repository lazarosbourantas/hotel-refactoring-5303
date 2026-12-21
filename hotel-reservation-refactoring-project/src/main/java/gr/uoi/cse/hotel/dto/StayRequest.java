package gr.uoi.cse.hotel.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public abstract class StayRequest {

	private Long roomId;
	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate checkIn;
	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate checkOut;
	private int adults;
	private int children;
	private boolean breakfast;
	private boolean parking;
	private boolean airportTransfer;
	private String promoCode;

	protected StayRequest() {
	}

	protected StayRequest(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			boolean breakfast, boolean parking, boolean airportTransfer, String promoCode) {
		this.roomId = roomId;
		this.checkIn = checkIn;
		this.checkOut = checkOut;
		this.adults = adults;
		this.children = children;
		this.breakfast = breakfast;
		this.parking = parking;
		this.airportTransfer = airportTransfer;
		this.promoCode = promoCode;
	}

	public StayDetails toStayDetails() {
		return new StayDetails(checkIn, checkOut, adults, children, breakfast, parking, airportTransfer, promoCode);
	}

	public Long getRoomId() {
		return roomId;
	}

	public void setRoomId(Long roomId) {
		this.roomId = roomId;
	}

	public LocalDate getCheckIn() {
		return checkIn;
	}

	public void setCheckIn(LocalDate checkIn) {
		this.checkIn = checkIn;
	}

	public LocalDate getCheckOut() {
		return checkOut;
	}

	public void setCheckOut(LocalDate checkOut) {
		this.checkOut = checkOut;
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

	public String getPromoCode() {
		return promoCode;
	}

	public void setPromoCode(String promoCode) {
		this.promoCode = promoCode;
	}
}
