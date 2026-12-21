package gr.uoi.cse.hotel.dto;

public class CheckInRequest {

	private int actualAdults;
	private int actualChildren;
	private String documentNumber;
	private boolean roomInspected;
	private String notes;
	private String actor = "reception";
	private boolean sendWelcome = true;

	public CheckInRequest() {
	}

	public CheckInRequest(int actualAdults, int actualChildren, String documentNumber, boolean roomInspected,
			String notes, String actor, boolean sendWelcome) {
		this.actualAdults = actualAdults;
		this.actualChildren = actualChildren;
		this.documentNumber = documentNumber;
		this.roomInspected = roomInspected;
		this.notes = notes;
		this.actor = actor;
		this.sendWelcome = sendWelcome;
	}

	public int totalActualGuests() {
		return actualAdults + actualChildren;
	}

	public int getActualAdults() {
		return actualAdults;
	}

	public void setActualAdults(int actualAdults) {
		this.actualAdults = actualAdults;
	}

	public int getActualChildren() {
		return actualChildren;
	}

	public void setActualChildren(int actualChildren) {
		this.actualChildren = actualChildren;
	}

	public String getDocumentNumber() {
		return documentNumber;
	}

	public void setDocumentNumber(String documentNumber) {
		this.documentNumber = documentNumber;
	}

	public boolean isRoomInspected() {
		return roomInspected;
	}

	public void setRoomInspected(boolean roomInspected) {
		this.roomInspected = roomInspected;
	}

	public String getNotes() {
		return notes;
	}

	public void setNotes(String notes) {
		this.notes = notes;
	}

	public String getActor() {
		return actor;
	}

	public void setActor(String actor) {
		this.actor = actor;
	}

	public boolean isSendWelcome() {
		return sendWelcome;
	}

	public void setSendWelcome(boolean sendWelcome) {
		this.sendWelcome = sendWelcome;
	}
}
