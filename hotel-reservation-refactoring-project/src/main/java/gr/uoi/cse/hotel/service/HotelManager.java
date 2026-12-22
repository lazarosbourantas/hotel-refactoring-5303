package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.CancellationRequest;
import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.dto.ReportRequest;
import gr.uoi.cse.hotel.dto.ReservationRequest;
import gr.uoi.cse.hotel.dto.ReservationSearchCriteria;
import gr.uoi.cse.hotel.dto.RoomCleaningRequest;
import gr.uoi.cse.hotel.dto.UpdateReservationRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.model.Payment;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.Room;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@Transactional
public class HotelManager {

	private final ReservationService reservationService;
	private final ReservationSearchService reservationSearchService;
	private final StayService stayService;
	private final QuoteService quoteService;
	private final PaymentService paymentService;
	private final GuestService guestService;
	private final RoomService roomService;
	private final ReportService reportService;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public HotelManager(ReservationService reservationService, ReservationSearchService reservationSearchService,
			StayService stayService, QuoteService quoteService, PaymentService paymentService,
			GuestService guestService, RoomService roomService, ReportService reportService,
			AuditService auditService, NotificationService notificationService) {
		this.reservationService = reservationService;
		this.reservationSearchService = reservationSearchService;
		this.stayService = stayService;
		this.quoteService = quoteService;
		this.paymentService = paymentService;
		this.guestService = guestService;
		this.roomService = roomService;
		this.reportService = reportService;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	public List<Reservation> searchReservations(ReservationSearchCriteria criteria) {
		return reservationSearchService.searchReservations(criteria);
	}

	public BigDecimal quoteReservation(QuoteRequest request) {
		return quoteService.quoteReservation(request);
	}

	public Reservation createReservation(ReservationRequest request) {
		return reservationService.createReservation(request);
	}

	public Reservation updateReservation(Long id, UpdateReservationRequest request) {
		return reservationService.updateReservation(id, request);
	}

	public Reservation cancelReservation(Long id, CancellationRequest request) {
		return stayService.cancelReservation(id, request);
	}

	public Reservation checkIn(Long id, CheckInRequest request) {
		return stayService.checkIn(id, request);
	}

	public Reservation checkOut(Long id, CheckOutRequest request) {
		return stayService.checkOut(id, request);
	}

	public Payment recordPayment(Long id, PaymentRequest request) {
		return paymentService.recordPayment(id, request);
	}

	public Guest createGuest(GuestRequest request) {
		return guestService.createGuest(request);
	}

	public Guest updateGuest(Long id, GuestRequest request) {
		return guestService.updateGuest(id, request);
	}

	public String managementReport(ReportRequest request) {
		return reportService.generateManagementReport(request);
	}

	public void markRoomClean(Long id, RoomCleaningRequest request) {
		roomService.markRoomClean(id, request);
	}

	public Reservation getReservation(Long id) {
		return reservationService.getReservation(id);
	}

	public Guest getGuest(Long id) {
		return guestService.getGuest(id);
	}

	public List<Room> allRooms() {
		return roomService.allRooms();
	}

	public List<Room> activeRooms() {
		return roomService.activeRooms();
	}

	public List<Guest> allGuests() {
		return guestService.allGuests();
	}

	public List<Reservation> allReservations() {
		return reservationSearchService.allReservations();
	}

	public List<Payment> payments(Long id) {
		return paymentService.findByReservationId(id);
	}

	public List<HotelEvent> events() {
		return auditService.recentEvents();
	}

	public List<String> outbox() {
		return notificationService.outbox();
	}

	public void clearOutbox() {
		notificationService.clearOutbox();
	}
}
