package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.ReservationRequest;
import gr.uoi.cse.hotel.dto.ReservationSearchCriteria;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.service.GuestService;
import gr.uoi.cse.hotel.service.PaymentService;
import gr.uoi.cse.hotel.service.ReservationSearchService;
import gr.uoi.cse.hotel.service.ReservationService;
import gr.uoi.cse.hotel.service.RoomService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/reservations")
public class ReservationController {

	private final ReservationService reservationService;
	private final ReservationSearchService reservationSearchService;
	private final RoomService roomService;
	private final GuestService guestService;
	private final PaymentService paymentService;

	public ReservationController(ReservationService reservationService,
			ReservationSearchService reservationSearchService, RoomService roomService,
			GuestService guestService, PaymentService paymentService) {
		this.reservationService = reservationService;
		this.reservationSearchService = reservationSearchService;
		this.roomService = roomService;
		this.guestService = guestService;
		this.paymentService = paymentService;
	}

	@GetMapping
	public String listReservations(@ModelAttribute ReservationSearchCriteria criteria, Model model) {
		model.addAttribute("reservations", reservationSearchService.searchReservations(criteria));
		model.addAttribute("statuses", ReservationStatus.values());
		return "reservations";
	}

	@GetMapping("/new")
	public String showCreateForm(Model model) {
		populateFormChoices(model);
		return "reservation-form";
	}

	@PostMapping
	public String createReservation(@ModelAttribute ReservationRequest request, RedirectAttributes flash) {
		try {
			Reservation created = reservationService.createReservation(request);
			flash.addFlashAttribute("message", "Reservation " + created.getCode() + " created");
			return "redirect:/reservations/" + created.getId();
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
			return "redirect:/reservations/new";
		}
	}

	@GetMapping("/{id}")
	public String showReservationDetail(@PathVariable Long id, Model model) {
		model.addAttribute("reservation", reservationService.getReservation(id));
		model.addAttribute("payments", paymentService.findByReservationId(id));
		return "reservation-detail";
	}

	@GetMapping("/{id}/edit")
	public String showEditForm(@PathVariable Long id, Model model) {
		model.addAttribute("reservation", reservationService.getReservation(id));
		populateFormChoices(model);
		return "reservation-form";
	}

	@PostMapping("/{id}")
	public String updateReservation(@PathVariable Long id, @ModelAttribute UpdateReservationRequest request,
			RedirectAttributes flash) {
		try {
			reservationService.updateReservation(id, request);
			flash.addFlashAttribute("message", "Reservation updated");
			return "redirect:/reservations/" + id;
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
			return "redirect:/reservations/" + id + "/edit";
		}
	}

	private void populateFormChoices(Model model) {
		model.addAttribute("rooms", roomService.activeRooms());
		model.addAttribute("guests", guestService.allGuests());
	}
}
