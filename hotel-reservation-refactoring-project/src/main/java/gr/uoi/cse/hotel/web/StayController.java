package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.service.PaymentService;
import gr.uoi.cse.hotel.service.StayService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/reservations/{id}")
public class StayController {

	private final StayService stayService;
	private final PaymentService paymentService;

	public StayController(StayService stayService, PaymentService paymentService) {
		this.stayService = stayService;
		this.paymentService = paymentService;
	}

	@PostMapping("/cancel")
	public String cancelReservation(@PathVariable Long id, @ModelAttribute CancellationRequest request,
			RedirectAttributes flash) {
		try {
			stayService.cancelReservation(id, request);
			flash.addFlashAttribute("message", "Reservation cancelled");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + id;
	}

	@PostMapping("/check-in")
	public String checkIn(@PathVariable Long id, @ModelAttribute CheckInRequest request,
			RedirectAttributes flash) {
		try {
			stayService.checkIn(id, request);
			flash.addFlashAttribute("message", "Guest checked in");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + id;
	}

	@PostMapping("/check-out")
	public String checkOut(@PathVariable Long id, @ModelAttribute CheckOutRequest request,
			RedirectAttributes flash) {
		try {
			stayService.checkOut(id, request);
			flash.addFlashAttribute("message", "Guest checked out");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + id;
	}

	@PostMapping("/payments")
	public String recordPayment(@PathVariable Long id, @ModelAttribute PaymentRequest request,
			RedirectAttributes flash) {
		try {
			paymentService.recordPayment(id, request);
			flash.addFlashAttribute("message", "Payment recorded");
		} catch (RuntimeException ex) {
			flash.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + id;
	}
}
