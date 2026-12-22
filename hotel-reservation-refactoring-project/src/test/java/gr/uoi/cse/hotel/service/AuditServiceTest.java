package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditServiceTest {

	private EventRepository eventRepository;
	private AuditService auditService;

	@BeforeEach
	void setUp() {
		eventRepository = Mockito.mock(EventRepository.class);
		auditService = new AuditService(eventRepository);
	}

	@Test
	void recordsAuditEventWithTimestamp() {
		auditService.recordEvent("ROOM", 7L, "CLEANED", "housekeeping", "room=101");

		ArgumentCaptor<HotelEvent> captor = ArgumentCaptor.forClass(HotelEvent.class);
		verify(eventRepository).save(captor.capture());
		HotelEvent saved = captor.getValue();
		assertEquals("ROOM", saved.getEntityType());
		assertEquals(7L, saved.getEntityId());
		assertEquals("CLEANED", saved.getAction());
		assertEquals("housekeeping", saved.getActor());
		assertEquals("room=101", saved.getDetails());
		assertNotNull(saved.getOccurredAt());
	}

	@Test
	void retrievesRecentEventsOrderedByTimestamp() {
		when(eventRepository.findTop100ByOrderByOccurredAtDesc()).thenReturn(List.of(new HotelEvent()));
		assertEquals(1, auditService.recentEvents().size());
	}
}
