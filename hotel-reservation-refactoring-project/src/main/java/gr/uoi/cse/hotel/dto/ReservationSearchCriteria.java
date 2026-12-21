package gr.uoi.cse.hotel.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public class ReservationSearchCriteria {

	private String query;
	private String status = "ALL";
	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate from;
	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate to;
	private String source = "ALL";
	private boolean unpaidOnly;

	public ReservationSearchCriteria() {
	}

	public ReservationSearchCriteria(String query, String status, LocalDate from, LocalDate to, String source,
			boolean unpaidOnly) {
		this.query = query;
		this.status = status;
		this.from = from;
		this.to = to;
		this.source = source;
		this.unpaidOnly = unpaidOnly;
	}

	public String getQuery() {
		return query;
	}

	public void setQuery(String query) {
		this.query = query;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public LocalDate getFrom() {
		return from;
	}

	public void setFrom(LocalDate from) {
		this.from = from;
	}

	public LocalDate getTo() {
		return to;
	}

	public void setTo(LocalDate to) {
		this.to = to;
	}

	public String getSource() {
		return source;
	}

	public void setSource(String source) {
		this.source = source;
	}

	public boolean isUnpaidOnly() {
		return unpaidOnly;
	}

	public void setUnpaidOnly(boolean unpaidOnly) {
		this.unpaidOnly = unpaidOnly;
	}
}
