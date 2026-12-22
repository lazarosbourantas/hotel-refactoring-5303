package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.NotificationService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/outbox")
public class OutboxController {

	private final NotificationService notificationService;

	public OutboxController(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@GetMapping
	public String showOutbox(Model model) {
		model.addAttribute("messages", notificationService.outbox());
		return "outbox";
	}

	@PostMapping("/clear")
	public String clearOutbox() {
		notificationService.clearOutbox();
		return "redirect:/outbox";
	}
}
