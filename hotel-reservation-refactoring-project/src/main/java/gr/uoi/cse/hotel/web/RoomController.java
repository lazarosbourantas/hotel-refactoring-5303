package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.RoomCleaningRequest;
import gr.uoi.cse.hotel.service.RoomService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class RoomController {

	private final RoomService roomService;

	public RoomController(RoomService roomService) {
		this.roomService = roomService;
	}

	@PostMapping("/rooms/{id}/clean")
	public String markRoomClean(@PathVariable Long id, @ModelAttribute RoomCleaningRequest request,
			RedirectAttributes flash) {
		try {
			roomService.markRoomClean(id, request);
			flash.addFlashAttribute("message", "Room marked clean");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/";
	}
}
