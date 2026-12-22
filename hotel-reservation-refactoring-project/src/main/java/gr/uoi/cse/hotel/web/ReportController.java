package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.ReportRequest;
import gr.uoi.cse.hotel.service.ReportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/reports")
public class ReportController {

	private static final String CSV_FORMAT = "CSV";

	private final ReportService reportService;

	public ReportController(ReportService reportService) {
		this.reportService = reportService;
	}

	@GetMapping
	public String showReportForm() {
		return "reports";
	}

	@GetMapping("/export")
	public ResponseEntity<String> exportReport(@ModelAttribute ReportRequest request) {
		String reportBody = reportService.generateManagementReport(request);
		String extension = CSV_FORMAT.equalsIgnoreCase(request.getFormat()) ? "csv" : "txt";
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment;filename=hotel-report." + extension)
				.contentType(MediaType.TEXT_PLAIN)
				.body(reportBody);
	}
}
