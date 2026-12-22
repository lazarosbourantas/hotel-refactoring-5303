package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.ReportRequest;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class ReportService {

	private static final String CSV_FORMAT = "CSV";
	private static final String REPORT_ACTOR = "manager";

	private final ReservationRepository reservationRepository;
	private final AuditService auditService;

	public ReportService(ReservationRepository reservationRepository, AuditService auditService) {
		this.reservationRepository = reservationRepository;
		this.auditService = auditService;
	}

	public String generateManagementReport(ReportRequest request) {
		validateReportPeriod(request);
		List<Reservation> matchingReservations = findReservationsInPeriod(request);
		auditService.recordEvent("REPORT", null, "GENERATED", REPORT_ACTOR,
				"period=" + request.getFrom() + "/" + request.getTo() + ", rows=" + matchingReservations.size());
		return isCsvFormat(request)
				? formatCsvReport(matchingReservations)
				: formatTextReport(request, matchingReservations);
	}

	private void validateReportPeriod(ReportRequest request) {
		if (request == null || request.getFrom() == null || request.getTo() == null
				|| request.getTo().isBefore(request.getFrom())) {
			throw new IllegalArgumentException("Invalid report dates");
		}
	}

	private List<Reservation> findReservationsInPeriod(ReportRequest request) {
		LocalDate from = request.getFrom();
		LocalDate to = request.getTo();
		return reservationRepository.findAllByOrderByCheckInDateDesc().stream()
				.filter(reservation -> isWithinPeriod(reservation, from, to))
				.filter(reservation -> request.isIncludeCancelled() || !reservation.isCancelled())
				.toList();
	}

	private boolean isWithinPeriod(Reservation reservation, LocalDate from, LocalDate to) {
		return !reservation.getCheckInDate().isBefore(from) && !reservation.getCheckInDate().isAfter(to);
	}

	private boolean isCsvFormat(ReportRequest request) {
		return CSV_FORMAT.equalsIgnoreCase(request.getFormat());
	}

	private String formatCsvReport(List<Reservation> reservations) {
		StringBuilder builder = new StringBuilder("code,guest,room,arrival,status,total\n");
		for (Reservation reservation : reservations) {
			builder.append(reservation.getCode()).append(',')
					.append(reservation.getGuestFullName()).append(',')
					.append(reservation.getRoomNumber()).append(',')
					.append(reservation.getCheckInDate()).append(',')
					.append(reservation.getStatus()).append(',')
					.append(reservation.getTotalAmount()).append('\n');
		}
		return builder.toString();
	}

	private String formatTextReport(ReportRequest request, List<Reservation> reservations) {
		StringBuilder builder = new StringBuilder();
		builder.append("HOTEL MANAGEMENT REPORT\nPeriod: ")
				.append(request.getFrom()).append(" - ").append(request.getTo())
				.append("\nReservations: ").append(reservations.size())
				.append("\nRoom nights: ").append(calculateTotalRoomNights(reservations))
				.append("\nRevenue: EUR ").append(calculateActiveRevenue(reservations)).append('\n');
		if (request.isDetails()) {
			appendTextReservationDetails(builder, reservations);
		}
		return builder.toString();
	}

	private void appendTextReservationDetails(StringBuilder builder, List<Reservation> reservations) {
		for (Reservation reservation : reservations) {
			builder.append(reservation.getCode()).append(" | ")
					.append(reservation.getGuestFullName()).append(" | room ")
					.append(reservation.getRoomNumber()).append(" | ")
					.append(reservation.getStatus()).append(" | EUR ")
					.append(reservation.getTotalAmount()).append('\n');
		}
	}

	private long calculateTotalRoomNights(List<Reservation> reservations) {
		return reservations.stream().mapToLong(Reservation::getStayNights).sum();
	}

	private BigDecimal calculateActiveRevenue(List<Reservation> reservations) {
		return reservations.stream()
				.filter(reservation -> !reservation.isCancelled())
				.map(Reservation::getTotalAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}
}
