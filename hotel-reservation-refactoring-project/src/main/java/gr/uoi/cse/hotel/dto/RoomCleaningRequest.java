package gr.uoi.cse.hotel.dto;

public class RoomCleaningRequest {

	private boolean inspected;
	private String employee = "housekeeping";

	public RoomCleaningRequest() {
	}

	public RoomCleaningRequest(boolean inspected, String employee) {
		this.inspected = inspected;
		this.employee = employee;
	}

	public boolean isInspected() {
		return inspected;
	}

	public void setInspected(boolean inspected) {
		this.inspected = inspected;
	}

	public String getEmployee() {
		return employee;
	}

	public void setEmployee(String employee) {
		this.employee = employee;
	}
}
