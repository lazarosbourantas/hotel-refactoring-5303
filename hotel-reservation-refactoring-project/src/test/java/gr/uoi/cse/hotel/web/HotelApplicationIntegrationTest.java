package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.repository.GuestRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HotelApplicationIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RoomRepository roomRepository;

	@Autowired
	private GuestRepository guestRepository;

	@Autowired
	private ReservationRepository reservationRepository;

	@Test
	void rendersDashboardWithSeededDemoData() throws Exception {
		mockMvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(view().name("dashboard"))
				.andExpect(model().attributeExists("reservations", "rooms", "guests"))
				.andExpect(content().string(containsString("Hotel Operations")));
	}

	@Test
	void completesFullReservationCheckInCheckOutAndReportingWorkflow() throws Exception {
		Guest guest = guestRepository.findAll().get(0);
		Room cleanRoom = roomRepository.findByNumber("102").orElseThrow();
		LocalDate arrival = LocalDate.now();
		LocalDate departure = arrival.plusDays(2);

		mockMvc.perform(post("/reservations")
						.param("guestId", guest.getId().toString())
						.param("roomId", cleanRoom.getId().toString())
						.param("checkIn", arrival.toString())
						.param("checkOut", departure.toString())
						.param("adults", "2")
						.param("children", "0")
						.param("breakfast", "true")
						.param("source", "DIRECT")
						.param("deposit", "50.00")
						.param("paymentMethod", "CARD"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrlPattern("/reservations/*"))
				.andExpect(flash().attributeExists("message"));

		Reservation created = reservationRepository.findAllByOrderByCheckInDateDesc().get(0);
		assertEquals(ReservationStatus.CONFIRMED, created.getStatus());

		mockMvc.perform(get("/reservations/" + created.getId()))
				.andExpect(status().isOk())
				.andExpect(view().name("reservation-detail"))
				.andExpect(content().string(containsString(created.getCode())));

		mockMvc.perform(post("/reservations/" + created.getId() + "/check-in")
						.param("actualAdults", "2")
						.param("actualChildren", "0")
						.param("documentNumber", "ID998877")
						.param("roomInspected", "true")
						.param("notes", "early arrival"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/reservations/" + created.getId()))
				.andExpect(flash().attribute("message", "Guest checked in"));

		assertEquals(ReservationStatus.CHECKED_IN, reservationRepository.findById(created.getId()).orElseThrow().getStatus());
		assertFalse(roomRepository.findById(cleanRoom.getId()).orElseThrow().isClean());

		mockMvc.perform(post("/reservations/" + created.getId() + "/check-out")
						.param("minibar", "15.00")
						.param("damages", "0")
						.param("lateFee", "0")
						.param("paymentMethod", "CARD")
						.param("paymentReference", "CHKOUT-1"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/reservations/" + created.getId()))
				.andExpect(flash().attribute("message", "Guest checked out"));

		assertEquals(ReservationStatus.CHECKED_OUT, reservationRepository.findById(created.getId()).orElseThrow().getStatus());

		mockMvc.perform(get("/reports/export")
						.param("from", arrival.minusDays(1).toString())
						.param("to", arrival.plusDays(1).toString())
						.param("format", "CSV"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment;filename=hotel-report.csv"))
				.andExpect(content().string(containsString("code,guest,room,arrival,status,total")))
				.andExpect(content().string(containsString(created.getCode())));

		mockMvc.perform(get("/events"))
				.andExpect(status().isOk())
				.andExpect(view().name("events"))
				.andExpect(content().string(containsString("CHECKED_OUT")));

		mockMvc.perform(get("/outbox"))
				.andExpect(status().isOk())
				.andExpect(view().name("outbox"))
				.andExpect(content().string(containsString(guest.getEmail())));

		mockMvc.perform(post("/outbox/clear"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/outbox"));
	}

	@Test
	void supportsReservationEditingPaymentAndCancellationFlows() throws Exception {
		Guest guest = guestRepository.findAll().get(1);
		Room room = roomRepository.findByNumber("201").orElseThrow();
		LocalDate arrival = LocalDate.now().plusDays(10);
		LocalDate departure = arrival.plusDays(3);

		mockMvc.perform(post("/reservations")
						.param("guestId", guest.getId().toString())
						.param("roomId", room.getId().toString())
						.param("checkIn", arrival.toString())
						.param("checkOut", departure.toString())
						.param("adults", "2")
						.param("source", "PHONE")
						.param("deposit", "0"))
				.andExpect(status().is3xxRedirection());

		Reservation created = reservationRepository.findAllByOrderByCheckInDateDesc().get(0);
		assertEquals(ReservationStatus.PENDING, created.getStatus());

		mockMvc.perform(get("/reservations/" + created.getId() + "/edit"))
				.andExpect(status().isOk())
				.andExpect(view().name("reservation-form"));

		mockMvc.perform(post("/reservations/" + created.getId())
						.param("roomId", room.getId().toString())
						.param("checkIn", arrival.plusDays(1).toString())
						.param("checkOut", departure.plusDays(1).toString())
						.param("adults", "3")
						.param("parking", "true")
						.param("source", "AGENCY"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/reservations/" + created.getId()))
				.andExpect(flash().attribute("message", "Reservation updated"));

		mockMvc.perform(post("/reservations/" + created.getId() + "/payments")
						.param("amount", "100.00")
						.param("method", "CASH")
						.param("reference", "CASH-01"))
				.andExpect(status().is3xxRedirection())
				.andExpect(flash().attribute("message", "Payment recorded"));

		mockMvc.perform(post("/reservations/" + created.getId() + "/cancel")
						.param("reason", "Guest changed travel plans")
						.param("waiveFee", "false")
						.param("refund", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(flash().attribute("message", "Reservation cancelled"));

		assertEquals(ReservationStatus.CANCELLED, reservationRepository.findById(created.getId()).orElseThrow().getStatus());
	}

	@Test
	void supportsQuoteGuestsSearchAndRoomHousekeepingEndpoints() throws Exception {
		Room dirtyRoom = roomRepository.findByNumber("202").orElseThrow();

		mockMvc.perform(get("/quote")
						.param("roomId", dirtyRoom.getId().toString())
						.param("checkIn", "2027-07-05")
						.param("checkOut", "2027-07-07")
						.param("adults", "2")
						.param("transfer", "true")
						.param("promoCode", "SUMMER10"))
				.andExpect(status().isOk())
				.andExpect(view().name("quote"))
				.andExpect(model().attributeExists("quote"));

		mockMvc.perform(post("/rooms/" + dirtyRoom.getId() + "/clean")
						.param("inspected", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/"))
				.andExpect(flash().attribute("message", "Room marked clean"));
		assertTrue(roomRepository.findById(dirtyRoom.getId()).orElseThrow().isClean());

		mockMvc.perform(get("/guests/new"))
				.andExpect(status().isOk())
				.andExpect(view().name("guest-form"));

		mockMvc.perform(post("/guests")
						.param("firstName", "Nikos")
						.param("lastName", "Papadopoulos")
						.param("email", "nikos@example.com")
						.param("phone", "+30 6971234567")
						.param("country", "Greece")
						.param("vip", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/guests"))
				.andExpect(flash().attribute("message", "Guest created"));

		Guest createdGuest = guestRepository.findByEmailIgnoreCase("nikos@example.com").orElseThrow();

		mockMvc.perform(get("/guests/" + createdGuest.getId() + "/edit"))
				.andExpect(status().isOk())
				.andExpect(view().name("guest-form"));

		mockMvc.perform(post("/guests/" + createdGuest.getId())
						.param("firstName", "Nikolaos")
						.param("lastName", "Papadopoulos")
						.param("email", "nikos@example.com")
						.param("country", "Greece"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/guests"))
				.andExpect(flash().attribute("message", "Guest updated"));

		mockMvc.perform(get("/reservations")
						.param("query", "RSV")
						.param("status", "ALL")
						.param("source", "ALL"))
				.andExpect(status().isOk())
				.andExpect(view().name("reservations"));

		mockMvc.perform(get("/reports"))
				.andExpect(status().isOk())
				.andExpect(view().name("reports"));
	}
}
