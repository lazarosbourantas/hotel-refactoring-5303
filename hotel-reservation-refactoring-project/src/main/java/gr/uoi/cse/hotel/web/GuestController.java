package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.service.GuestService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/guests")
public class GuestController {

	private final GuestService guestService;

	public GuestController(GuestService guestService) {
		this.guestService = guestService;
	}

	@GetMapping
	public String listGuests(Model model) {
		model.addAttribute("guests", guestService.allGuests());
		return "guests";
	}

	@GetMapping("/new")
	public String showCreateForm() {
		return "guest-form";
	}

	@GetMapping("/{id}/edit")
	public String showEditForm(@PathVariable Long id, Model model) {
		model.addAttribute("guest", guestService.getGuest(id));
		return "guest-form";
	}

	@PostMapping
	public String createGuest(@ModelAttribute GuestRequest request, RedirectAttributes flash) {
		try {
			guestService.createGuest(request);
			flash.addFlashAttribute("message", "Guest created");
			return "redirect:/guests";
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
			return "redirect:/guests/new";
		}
	}

	@PostMapping("/{id}")
	public String updateGuest(@PathVariable Long id, @ModelAttribute GuestRequest request, RedirectAttributes flash) {
		try {
			guestService.updateGuest(id, request);
			flash.addFlashAttribute("message", "Guest updated");
			return "redirect:/guests";
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
			return "redirect:/guests/" + id + "/edit";
		}
	}
}
