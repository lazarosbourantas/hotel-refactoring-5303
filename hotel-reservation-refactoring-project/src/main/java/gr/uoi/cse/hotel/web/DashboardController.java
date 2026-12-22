package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.GuestService;
import gr.uoi.cse.hotel.service.ReservationSearchService;
import gr.uoi.cse.hotel.service.RoomService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

	private final ReservationSearchService reservationSearchService;
	private final RoomService roomService;
	private final GuestService guestService;

	public DashboardController(ReservationSearchService reservationSearchService, RoomService roomService,
			GuestService guestService) {
		this.reservationSearchService = reservationSearchService;
		this.roomService = roomService;
		this.guestService = guestService;
	}

	@GetMapping("/")
	public String dashboard(Model model) {
		model.addAttribute("reservations", reservationSearchService.allReservations());
		model.addAttribute("rooms", roomService.allRooms());
		model.addAttribute("guests", guestService.allGuests());
		return "dashboard";
	}
}
