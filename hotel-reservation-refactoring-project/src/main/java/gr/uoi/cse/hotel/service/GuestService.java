package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.repository.GuestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@Transactional
public class GuestService {

	private static final int MIN_NAME_LENGTH = 2;
	private static final String EMAIL_PATTERN = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
	private static final String PHONE_PATTERN = "[+0-9 ()-]{7,25}";

	private final GuestRepository guestRepository;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public GuestService(GuestRepository guestRepository, AuditService auditService,
			NotificationService notificationService) {
		this.guestRepository = guestRepository;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	public Guest createGuest(GuestRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Guest request is required");
		}
		validateGuestRequest(request, null);
		Guest guest = new Guest();
		applyProfileFields(guest, request);
		guest = guestRepository.save(guest);
		auditService.recordEvent("GUEST", guest.getId(), "CREATED", request.getActor(),
				"email=" + guest.getEmail() + ", vip=" + request.isVip());
		if (request.isSendWelcome()) {
			notificationService.sendNotification(guest.getEmail(), "Welcome", "Welcome " + guest.getFirstName());
		}
		return guest;
	}

	public Guest updateGuest(Long id, GuestRequest request) {
		if (request == null) {
			throw new IllegalArgumentException("Guest request is required");
		}
		Guest guest = getGuest(id);
		validateGuestRequest(request, id);
		String emailChange = guest.getEmail() + "->" + request.getEmail();
		applyProfileFields(guest, request);
		guestRepository.save(guest);
		auditService.recordEvent("GUEST", id, "UPDATED", request.getActor(), emailChange);
		if (request.isSendNotice()) {
			notificationService.sendNotification(guest.getEmail(), "Profile updated", "Your guest profile was updated");
		}
		return guest;
	}

	public Guest getGuest(Long id) {
		return guestRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));
	}

	public List<Guest> allGuests() {
		return guestRepository.findAllByOrderByLastNameAscFirstNameAsc();
	}

	public void save(Guest guest) {
		guestRepository.save(guest);
	}

	private void applyProfileFields(Guest guest, GuestRequest request) {
		guest.setFirstName(request.getFirstName().trim());
		guest.setLastName(request.getLastName().trim());
		guest.setEmail(request.getEmail().trim().toLowerCase());
		guest.setPhone(TextSanitizer.trimToNull(request.getPhone()));
		guest.setCountry(request.getCountry().trim());
		guest.setDocumentNumber(TextSanitizer.trimToNull(request.getDocumentNumber()));
		guest.setVip(request.isVip());
	}

	private void validateGuestRequest(GuestRequest request, Long existingId) {
		List<String> errors = new ArrayList<>();
		if (request.getFirstName() == null || request.getFirstName().trim().length() < MIN_NAME_LENGTH) {
			errors.add("First name must contain at least 2 characters");
		}
		if (request.getLastName() == null || request.getLastName().trim().length() < MIN_NAME_LENGTH) {
			errors.add("Last name must contain at least 2 characters");
		}
		if (request.getEmail() == null || !request.getEmail().matches(EMAIL_PATTERN)) {
			errors.add("Valid email is required");
		}
		if (isDuplicateEmail(request.getEmail(), existingId)) {
			errors.add("Email already registered");
		}
		if (request.getPhone() != null && !request.getPhone().isBlank() && !request.getPhone().matches(PHONE_PATTERN)) {
			errors.add("Invalid phone");
		}
		if (request.getCountry() == null || request.getCountry().isBlank()) {
			errors.add("Country is required");
		}
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
	}

	private boolean isDuplicateEmail(String email, Long existingId) {
		if (email == null) {
			return false;
		}
		Optional<Guest> existingGuest = guestRepository.findByEmailIgnoreCase(email.trim());
		return existingGuest.isPresent()
				&& (existingId == null || !Objects.equals(existingGuest.get().getId(), existingId));
	}
}
