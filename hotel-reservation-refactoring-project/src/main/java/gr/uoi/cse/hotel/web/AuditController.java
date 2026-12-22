package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.AuditService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AuditController {

	private final AuditService auditService;

	public AuditController(AuditService auditService) {
		this.auditService = auditService;
	}

	@GetMapping("/events")
	public String showAuditEvents(Model model) {
		model.addAttribute("events", auditService.recentEvents());
		return "events";
	}
}
