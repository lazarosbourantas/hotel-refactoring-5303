package gr.uoi.cse.hotel.dto;

public class CancellationRequest {

	private String reason;
	private boolean waiveFee;
	private boolean refund = true;
	private String actor = "reception";
	private boolean notifyGuest = true;

	public CancellationRequest() {
	}

	public CancellationRequest(String reason, boolean waiveFee, boolean refund, String actor, boolean notifyGuest) {
		this.reason = reason;
		this.waiveFee = waiveFee;
		this.refund = refund;
		this.actor = actor;
		this.notifyGuest = notifyGuest;
	}

	public String getReason() {
		return reason;
	}

	public void setReason(String reason) {
		this.reason = reason;
	}

	public boolean isWaiveFee() {
		return waiveFee;
	}

	public void setWaiveFee(boolean waiveFee) {
		this.waiveFee = waiveFee;
	}

	public boolean isRefund() {
		return refund;
	}

	public void setRefund(boolean refund) {
		this.refund = refund;
	}

	public String getActor() {
		return actor;
	}

	public void setActor(String actor) {
		this.actor = actor;
	}

	public boolean isNotifyGuest() {
		return notifyGuest;
	}

	public void setNotifyGuest(boolean notifyGuest) {
		this.notifyGuest = notifyGuest;
	}
}
