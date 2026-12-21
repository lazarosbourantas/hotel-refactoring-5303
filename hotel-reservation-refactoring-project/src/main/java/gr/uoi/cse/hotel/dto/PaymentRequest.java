package gr.uoi.cse.hotel.dto;

import java.math.BigDecimal;

public class PaymentRequest {

	private BigDecimal amount;
	private String method;
	private String reference;
	private String actor = "reception";
	private boolean sendReceipt = true;

	public PaymentRequest() {
	}

	public PaymentRequest(BigDecimal amount, String method, String reference, String actor, boolean sendReceipt) {
		this.amount = amount;
		this.method = method;
		this.reference = reference;
		this.actor = actor;
		this.sendReceipt = sendReceipt;
	}

	public PaymentTransaction toTransaction() {
		return new PaymentTransaction(amount, method, reference, actor);
	}

	public BigDecimal getAmount() {
		return amount;
	}

	public void setAmount(BigDecimal amount) {
		this.amount = amount;
	}

	public String getMethod() {
		return method;
	}

	public void setMethod(String method) {
		this.method = method;
	}

	public String getReference() {
		return reference;
	}

	public void setReference(String reference) {
		this.reference = reference;
	}

	public String getActor() {
		return actor;
	}

	public void setActor(String actor) {
		this.actor = actor;
	}

	public boolean isSendReceipt() {
		return sendReceipt;
	}

	public void setSendReceipt(boolean sendReceipt) {
		this.sendReceipt = sendReceipt;
	}
}
