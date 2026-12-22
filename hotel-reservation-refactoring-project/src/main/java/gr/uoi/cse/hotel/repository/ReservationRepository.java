package gr.uoi.cse.hotel.repository;

import gr.uoi.cse.hotel.model.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

	Optional<Reservation> findByCode(String code);

	List<Reservation> findAllByOrderByCheckInDateDesc();

	@Query("""
			select r from Reservation r
			where r.room.id = :roomId
			  and r.status not in (
			      gr.uoi.cse.hotel.model.ReservationStatus.CANCELLED,
			      gr.uoi.cse.hotel.model.ReservationStatus.NO_SHOW
			  )
			  and r.checkInDate < :checkOut
			  and r.checkOutDate > :checkIn
			""")
	List<Reservation> overlapping(
			@Param("roomId") Long roomId,
			@Param("checkIn") LocalDate checkIn,
			@Param("checkOut") LocalDate checkOut);
}
