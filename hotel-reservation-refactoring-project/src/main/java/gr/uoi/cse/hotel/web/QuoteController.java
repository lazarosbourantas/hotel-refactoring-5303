package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.service.QuoteService;
import gr.uoi.cse.hotel.service.RoomService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;

@Controller
public class QuoteController {

	private final QuoteService quoteService;
	private final RoomService roomService;

	public QuoteController(QuoteService quoteService, RoomService roomService) {
		this.quoteService = quoteService;
		this.roomService = roomService;
	}

	@GetMapping("/quote")
	public String showQuote(@ModelAttribute QuoteRequest request, Model model) {
		model.addAttribute("rooms", roomService.activeRooms());
		if (request.getRoomId() != null) {
			try {
				model.addAttribute("quote", quoteService.quoteReservation(request));
			} catch (RuntimeException ex) {
				model.addAttribute("error", ex.getMessage());
			}
		}
		return "quote";
	}
}
