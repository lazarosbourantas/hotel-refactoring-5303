package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.ReportRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.model.RoomType;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportServiceTest {

	private ReservationRepository reservationRepository;
	private EventRepository eventRepository;
	private ReportService reportService;

	@BeforeEach
	void setUp() {
		reservationRepository = mock(ReservationRepository.class);
		eventRepository = mock(EventRepository.class);
		reportService = new ReportService(reservationRepository, new AuditService(eventRepository));
	}

	@Test
	void rejectsReversedReportPeriod() {
		ReportRequest request = new ReportRequest(LocalDate.of(2027, 2, 2), LocalDate.of(2027, 2, 1),
				false, true, "TEXT");
		assertThrows(IllegalArgumentException.class, () -> reportService.generateManagementReport(request));
	}

	@Test
	void generatesTextAndCsvReportsExcludingCancelledByDefault() {
		Guest guest = new Guest("Maria", "Nikolaou", "maria@example.com", "123", "Greece", "AA1");
		Room room = new Room("101", RoomType.SINGLE, 1, new BigDecimal("80.00"));

		Reservation active = new Reservation();
		active.setCode("RSV-1");
		active.setGuest(guest);
		active.setRoom(room);
		active.setCheckInDate(LocalDate.of(2027, 3, 10));
		active.setCheckOutDate(LocalDate.of(2027, 3, 12));
		active.setStatus(ReservationStatus.CONFIRMED);
		active.setTotalAmount(new BigDecimal("160.00"));

		Reservation cancelled = new Reservation();
		cancelled.setCode("RSV-2");
		cancelled.setGuest(guest);
		cancelled.setRoom(room);
		cancelled.setCheckInDate(LocalDate.of(2027, 3, 11));
		cancelled.setCheckOutDate(LocalDate.of(2027, 3, 13));
		cancelled.setStatus(ReservationStatus.CANCELLED);
		cancelled.setTotalAmount(new BigDecimal("160.00"));

		when(reservationRepository.findAllByOrderByCheckInDateDesc()).thenReturn(List.of(cancelled, active));

		ReportRequest textRequest = new ReportRequest(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31),
				false, true, "TEXT");
		String textReport = reportService.generateManagementReport(textRequest);
		assertTrue(textReport.contains("Reservations: 1"));
		assertTrue(textReport.contains("Room nights: 2"));
		assertTrue(textReport.contains("Revenue: EUR 160.00"));
		assertTrue(textReport.contains("RSV-1"));
		assertFalse(textReport.contains("RSV-2"));

		ReportRequest csvRequest = new ReportRequest(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31),
				true, false, "CSV");
		String csvReport = reportService.generateManagementReport(csvRequest);
		assertTrue(csvReport.startsWith("code,guest,room,arrival,status,total\n"));
		assertTrue(csvReport.contains("RSV-1,Maria Nikolaou,101,2027-03-10,CONFIRMED,160.00"));
		assertTrue(csvReport.contains("RSV-2,Maria Nikolaou,101,2027-03-11,CANCELLED,160.00"));
		verify(eventRepository, times(2)).save(any(HotelEvent.class));
	}
}
