package gr.uoi.cse.hotel.dto;

import java.math.BigDecimal;

public class CheckOutRequest {

	private BigDecimal minibar = BigDecimal.ZERO;
	private BigDecimal damages = BigDecimal.ZERO;
	private BigDecimal lateFee = BigDecimal.ZERO;
	private String paymentMethod = "CARD";
	private String paymentReference;
	private String actor = "reception";
	private boolean emailInvoice = true;

	public CheckOutRequest() {
	}

	public CheckOutRequest(BigDecimal minibar, BigDecimal damages, BigDecimal lateFee, String paymentMethod,
			String paymentReference, String actor, boolean emailInvoice) {
		this.minibar = minibar;
		this.damages = damages;
		this.lateFee = lateFee;
		this.paymentMethod = paymentMethod;
		this.paymentReference = paymentReference;
		this.actor = actor;
		this.emailInvoice = emailInvoice;
	}

	public BigDecimal getMinibar() {
		return minibar;
	}

	public void setMinibar(BigDecimal minibar) {
		this.minibar = minibar;
	}

	public BigDecimal getDamages() {
		return damages;
	}

	public void setDamages(BigDecimal damages) {
		this.damages = damages;
	}

	public BigDecimal getLateFee() {
		return lateFee;
	}

	public void setLateFee(BigDecimal lateFee) {
		this.lateFee = lateFee;
	}

	public String getPaymentMethod() {
		return paymentMethod;
	}

	public void setPaymentMethod(String paymentMethod) {
		this.paymentMethod = paymentMethod;
	}

	public String getPaymentReference() {
		return paymentReference;
	}

	public void setPaymentReference(String paymentReference) {
		this.paymentReference = paymentReference;
	}

	public String getActor() {
		return actor;
	}

	public void setActor(String actor) {
		this.actor = actor;
	}

	public boolean isEmailInvoice() {
		return emailInvoice;
	}

	public void setEmailInvoice(boolean emailInvoice) {
		this.emailInvoice = emailInvoice;
	}
}
