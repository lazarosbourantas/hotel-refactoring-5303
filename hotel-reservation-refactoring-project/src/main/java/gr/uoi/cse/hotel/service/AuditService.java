package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.repository.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class AuditService {

	private final EventRepository eventRepository;

	public AuditService(EventRepository eventRepository) {
		this.eventRepository = eventRepository;
	}

	public void recordEvent(String entityType, Long entityId, String action, String actor, String details) {
		eventRepository.save(new HotelEvent(entityType, entityId, action, actor, details, LocalDateTime.now()));
	}

	public List<HotelEvent> recentEvents() {
		return eventRepository.findTop100ByOrderByOccurredAtDesc();
	}
}
