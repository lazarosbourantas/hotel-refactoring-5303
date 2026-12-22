package gr.uoi.cse.hotel.repository;

import gr.uoi.cse.hotel.model.Room;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {

	List<Room> findByActiveTrueOrderByNumber();

	Optional<Room> findByNumber(String number);
}
