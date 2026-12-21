package gr.uoi.cse.hotel.dto;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public class ReportRequest {

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate from;
	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate to;
	private boolean includeCancelled;
	private boolean details = true;
	private String format = "TEXT";

	public ReportRequest() {
	}

	public ReportRequest(LocalDate from, LocalDate to, boolean includeCancelled, boolean details, String format) {
		this.from = from;
		this.to = to;
		this.includeCancelled = includeCancelled;
		this.details = details;
		this.format = format;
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

	public boolean isIncludeCancelled() {
		return includeCancelled;
	}

	public void setIncludeCancelled(boolean includeCancelled) {
		this.includeCancelled = includeCancelled;
	}

	public boolean isDetails() {
		return details;
	}

	public void setDetails(boolean details) {
		this.details = details;
	}

	public String getFormat() {
		return format;
	}

	public void setFormat(String format) {
		this.format = format;
	}
}
