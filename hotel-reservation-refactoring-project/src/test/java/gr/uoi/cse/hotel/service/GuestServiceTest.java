package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.GuestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GuestServiceTest {

	private GuestRepository guestRepository;
	private EventRepository eventRepository;
	private NotificationService notificationService;
	private GuestService guestService;

	@BeforeEach
	void setUp() {
		guestRepository = Mockito.mock(GuestRepository.class);
		eventRepository = Mockito.mock(EventRepository.class);
		notificationService = new NotificationService();
		guestService = new GuestService(guestRepository, new AuditService(eventRepository), notificationService);

		when(guestRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void createsGuestSuccessfully() {
		GuestRequest req = new GuestRequest("John", "Doe", "john@example.com", "6912345678", "Greece",
				"DOC123", true, "admin", true);

		Guest guest = guestService.createGuest(req);

		assertNotNull(guest);
		assertEquals("John", guest.getFirstName());
		assertEquals("Doe", guest.getLastName());
		assertEquals("john@example.com", guest.getEmail());
		assertTrue(guest.isVip());
		verify(eventRepository).save(any(HotelEvent.class));
		assertEquals(1, notificationService.outbox().size());
	}

	@Test
	void rejectsGuestWithDuplicateEmail() {
		when(guestRepository.findByEmailIgnoreCase("existing@example.com"))
				.thenReturn(Optional.of(new Guest("Alice", "Smith", "existing@example.com", "123", "Greece", "D1")));

		GuestRequest req = new GuestRequest("Bob", "Jones", "existing@example.com", "456", "Greece",
				"D2", false, "admin", false);

		IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
				() -> guestService.createGuest(req));
		assertTrue(ex.getMessage().contains("already registered"));
	}

	@Test
	void rejectsInvalidEmailFormat() {
		GuestRequest request = new GuestRequest("John", "Doe", "not-an-email", "6912345678", "Greece",
				"DOC-123", false, "admin", false);
		assertThrows(IllegalArgumentException.class, () -> guestService.createGuest(request));
	}
}
