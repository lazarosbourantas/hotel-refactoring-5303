package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.RoomCleaningRequest;
import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.model.RoomType;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RoomServiceTest {

	private RoomRepository roomRepository;
	private EventRepository eventRepository;
	private RoomService roomService;

	@BeforeEach
	void setUp() {
		roomRepository = Mockito.mock(RoomRepository.class);
		eventRepository = Mockito.mock(EventRepository.class);
		roomService = new RoomService(roomRepository, new AuditService(eventRepository));
	}

	@Test
	void marksRoomCleanWhenInspected() {
		Room room = new Room("201", RoomType.SUITE, 3, new BigDecimal("180.00"));
		room.setClean(false);
		when(roomRepository.findById(10L)).thenReturn(Optional.of(room));

		roomService.markRoomClean(10L, new RoomCleaningRequest(true, "cleaner-1"));

		assertTrue(room.isClean());
		verify(roomRepository).save(room);
		verify(eventRepository).save(any(HotelEvent.class));
	}

	@Test
	void rejectsMarkingRoomCleanWithoutInspection() {
		Room room = new Room("201", RoomType.SUITE, 3, new BigDecimal("180.00"));
		when(roomRepository.findById(10L)).thenReturn(Optional.of(room));

		assertThrows(IllegalArgumentException.class,
				() -> roomService.markRoomClean(10L, new RoomCleaningRequest(false, "cleaner-1")));
	}
}
