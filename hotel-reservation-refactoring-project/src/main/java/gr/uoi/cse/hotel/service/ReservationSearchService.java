package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.ReservationSearchCriteria;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ReservationSearchService {

	private static final String FILTER_ALL = "ALL";

	private final ReservationRepository reservationRepository;

	public ReservationSearchService(ReservationRepository reservationRepository) {
		this.reservationRepository = reservationRepository;
	}

	public List<Reservation> allReservations() {
		return reservationRepository.findAllByOrderByCheckInDateDesc();
	}

	public List<Reservation> searchReservations(ReservationSearchCriteria criteria) {
		ReservationSearchCriteria effective = criteria != null ? criteria : new ReservationSearchCriteria();
		return allReservations().stream()
				.filter(reservation -> matchesQueryFilter(reservation, effective.getQuery()))
				.filter(reservation -> matchesStatusFilter(reservation, effective.getStatus()))
				.filter(reservation -> matchesFromDateFilter(reservation, effective.getFrom()))
				.filter(reservation -> matchesToDateFilter(reservation, effective.getTo()))
				.filter(reservation -> matchesSourceFilter(reservation, effective.getSource()))
				.filter(reservation -> !effective.isUnpaidOnly() || reservation.isUnpaidActive())
				.toList();
	}

	private boolean matchesQueryFilter(Reservation reservation, String query) {
		return query == null || query.isBlank() || reservation.matchesQuery(query.trim().toLowerCase());
	}

	private boolean matchesStatusFilter(Reservation reservation, String status) {
		if (status == null || status.isBlank() || status.equals(FILTER_ALL)) {
			return true;
		}
		return reservation.getStatus() == ReservationStatus.valueOf(status);
	}

	private boolean matchesFromDateFilter(Reservation reservation, LocalDate from) {
		return from == null || !reservation.getCheckOutDate().isBefore(from);
	}

	private boolean matchesToDateFilter(Reservation reservation, LocalDate to) {
		return to == null || !reservation.getCheckInDate().isAfter(to);
	}

	private boolean matchesSourceFilter(Reservation reservation, String source) {
		return source == null || source.isBlank() || source.equals(FILTER_ALL)
				|| source.equalsIgnoreCase(reservation.getSource());
	}
}
