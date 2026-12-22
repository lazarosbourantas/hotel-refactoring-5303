package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.RoomCleaningRequest;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class RoomService {

	private final RoomRepository roomRepository;
	private final AuditService auditService;

	public RoomService(RoomRepository roomRepository, AuditService auditService) {
		this.roomRepository = roomRepository;
		this.auditService = auditService;
	}

	public void markRoomClean(Long id, RoomCleaningRequest request) {
		Room room = getRoom(id);
		if (request == null || !request.isInspected()) {
			throw new IllegalArgumentException("Room inspection is required");
		}
		room.markClean();
		roomRepository.save(room);
		auditService.recordEvent("ROOM", id, "CLEANED", request.getEmployee(), "room=" + room.getNumber());
	}

	public Room getRoom(Long id) {
		return roomRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Room not found"));
	}

	public List<Room> allRooms() {
		return roomRepository.findAll();
	}

	public List<Room> activeRooms() {
		return roomRepository.findByActiveTrueOrderByNumber();
	}

	public void save(Room room) {
		roomRepository.save(room);
	}
}
