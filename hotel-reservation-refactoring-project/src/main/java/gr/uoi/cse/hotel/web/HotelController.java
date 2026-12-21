package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.dto.ReportRequest;
import gr.uoi.cse.hotel.dto.ReservationRequest;
import gr.uoi.cse.hotel.dto.ReservationSearchCriteria;
import gr.uoi.cse.hotel.dto.RoomCleaningRequest;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.service.HotelManager;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class HotelController {

	private final HotelManager manager;

	public HotelController(HotelManager manager) {
		this.manager = manager;
	}

	@GetMapping("/")
	public String dashboard(Model model) {
		model.addAttribute("reservations", manager.allReservations());
		model.addAttribute("rooms", manager.allRooms());
		model.addAttribute("guests", manager.allGuests());
		return "dashboard";
	}

	@GetMapping("/reservations")
	public String reservations(@ModelAttribute ReservationSearchCriteria criteria, Model model) {
		model.addAttribute("reservations", manager.searchReservations(criteria));
		model.addAttribute("statuses", ReservationStatus.values());
		return "reservations";
	}

	@GetMapping("/reservations/new")
	public String newReservation(Model model) {
		addReservationChoices(model);
		return "reservation-form";
	}

	@PostMapping("/reservations")
	public String create(@ModelAttribute ReservationRequest request, RedirectAttributes flash) {
		try {
			Reservation created = manager.createReservation(request);
			flash.addFlashAttribute("message", "Reservation " + created.getCode() + " created");
			return "redirect:/reservations/" + created.getId();
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
			return "redirect:/reservations/new";
		}
	}

	@GetMapping("/reservations/{id}")
	public String reservation(@PathVariable Long id, Model model) {
		model.addAttribute("reservation", manager.getReservation(id));
		model.addAttribute("payments", manager.payments(id));
		return "reservation-detail";
	}

	@GetMapping("/reservations/{id}/edit")
	public String edit(@PathVariable Long id, Model model) {
		model.addAttribute("reservation", manager.getReservation(id));
		addReservationChoices(model);
		return "reservation-form";
	}

	@PostMapping("/reservations/{id}")
	public String update(@PathVariable Long id, @ModelAttribute UpdateReservationRequest request,
			RedirectAttributes flash) {
		try {
			manager.updateReservation(id, request);
			flash.addFlashAttribute("message", "Reservation updated");
			return "redirect:/reservations/" + id;
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
			return "redirect:/reservations/" + id + "/edit";
		}
	}

	@PostMapping("/reservations/{id}/cancel")
	public String cancel(@PathVariable Long id, @ModelAttribute CancellationRequest request,
			RedirectAttributes flash) {
		try {
			manager.cancelReservation(id, request);
			flash.addFlashAttribute("message", "Reservation cancelled");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + id;
	}

	@PostMapping("/reservations/{id}/check-in")
	public String checkIn(@PathVariable Long id, @ModelAttribute CheckInRequest request,
			RedirectAttributes flash) {
		try {
			manager.checkIn(id, request);
			flash.addFlashAttribute("message", "Guest checked in");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + id;
	}

	@PostMapping("/reservations/{id}/check-out")
	public String checkOut(@PathVariable Long id, @ModelAttribute CheckOutRequest request,
			RedirectAttributes flash) {
		try {
			manager.checkOut(id, request);
			flash.addFlashAttribute("message", "Guest checked out");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + id;
	}

	@PostMapping("/reservations/{id}/payments")
	public String payment(@PathVariable Long id, @ModelAttribute PaymentRequest request,
			RedirectAttributes flash) {
		try {
			manager.recordPayment(id, request);
			flash.addFlashAttribute("message", "Payment recorded");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + id;
	}

	@GetMapping("/quote")
	public String quote(@ModelAttribute QuoteRequest request, Model model) {
		model.addAttribute("rooms", manager.activeRooms());
		if (request.getRoomId() != null) {
			try {
				model.addAttribute("quote", manager.quoteReservation(request));
			} catch (RuntimeException ex) {
				model.addAttribute("error", ex.getMessage());
			}
		}
		return "quote";
	}

	@GetMapping("/guests")
	public String guests(Model model) {
		model.addAttribute("guests", manager.allGuests());
		return "guests";
	}

	@GetMapping("/guests/new")
	public String newGuest() {
		return "guest-form";
	}

	@GetMapping("/guests/{id}/edit")
	public String editGuest(@PathVariable Long id, Model model) {
		model.addAttribute("guest", manager.getGuest(id));
		return "guest-form";
	}

	@PostMapping("/guests")
	public String createGuest(@ModelAttribute GuestRequest request, RedirectAttributes flash) {
		try {
			manager.createGuest(request);
			flash.addFlashAttribute("message", "Guest created");
			return "redirect:/guests";
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
			return "redirect:/guests/new";
		}
	}

	@PostMapping("/guests/{id}")
	public String updateGuest(@PathVariable Long id, @ModelAttribute GuestRequest request,
			RedirectAttributes flash) {
		try {
			manager.updateGuest(id, request);
			flash.addFlashAttribute("message", "Guest updated");
			return "redirect:/guests";
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
			return "redirect:/guests/" + id + "/edit";
		}
	}

	@PostMapping("/rooms/{id}/clean")
	public String clean(@PathVariable Long id, @ModelAttribute RoomCleaningRequest request,
			RedirectAttributes flash) {
		try {
			manager.markRoomClean(id, request);
			flash.addFlashAttribute("message", "Room marked clean");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/";
	}

	@GetMapping("/reports")
	public String reports() {
		return "reports";
	}

	@GetMapping("/reports/export")
	public ResponseEntity<String> report(@ModelAttribute ReportRequest request) {
		String data = manager.managementReport(request);
		String extension = "CSV".equalsIgnoreCase(request.getFormat()) ? "csv" : "txt";
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment;filename=hotel-report." + extension)
				.contentType(MediaType.TEXT_PLAIN)
				.body(data);
	}

	@GetMapping("/events")
	public String events(Model model) {
		model.addAttribute("events", manager.events());
		return "events";
	}

	@GetMapping("/outbox")
	public String outbox(Model model) {
		model.addAttribute("messages", manager.outbox());
		return "outbox";
	}

	@PostMapping("/outbox/clear")
	public String clear() {
		manager.clearOutbox();
		return "redirect:/outbox";
	}

	private void addReservationChoices(Model model) {
		model.addAttribute("rooms", manager.activeRooms());
		model.addAttribute("guests", manager.allGuests());
	}
}
