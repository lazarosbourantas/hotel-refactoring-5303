package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.StayDetails;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.model.RoomType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PricingServiceTest {

	private PricingService pricingService;
	private Room room;

	@BeforeEach
	void setUp() {
		pricingService = new PricingService();
		room = new Room("101", RoomType.DOUBLE, 2, new BigDecimal("100.00"));
	}

	@Test
	void calculatesBasePriceOnStandardWeekdays() {
		StayDetails stay = new StayDetails(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				2, 0, false, false, false, null);
		PriceBreakdown breakdown = pricingService.calculatePrice(room, stay, false);

		assertEquals(new BigDecimal("200.00"), breakdown.roomAmount());
		assertEquals(new BigDecimal("0.00"), breakdown.extrasAmount());
		assertEquals(new BigDecimal("0.00"), breakdown.discountAmount());
		assertEquals(new BigDecimal("200.00"), breakdown.totalAmount());
	}

	@Test
	void appliesWeekendSurchargeForFridayAndSaturday() {
		StayDetails stay = new StayDetails(LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 7),
				2, 0, false, false, false, null);
		PriceBreakdown breakdown = pricingService.calculatePrice(room, stay, false);

		assertEquals(new BigDecimal("230.00"), breakdown.roomAmount());
		assertEquals(new BigDecimal("230.00"), breakdown.totalAmount());
	}

	@Test
	void appliesSummerPeakMultiplierAndExtras() {
		StayDetails stay = new StayDetails(LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 7),
				2, 0, true, true, true, null);
		PriceBreakdown breakdown = pricingService.calculatePrice(room, stay, false);

		assertEquals(new BigDecimal("280.00"), breakdown.roomAmount());
		assertEquals(new BigDecimal("109.00"), breakdown.extrasAmount());
		assertEquals(new BigDecimal("389.00"), breakdown.totalAmount());
	}

	@Test
	void appliesVipAndPromoDiscounts() {
		StayDetails stay = new StayDetails(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				1, 0, false, false, false, "SUMMER10");
		PriceBreakdown breakdown = pricingService.calculatePrice(room, stay, true);

		assertEquals(new BigDecimal("200.00"), breakdown.roomAmount());
		assertEquals(new BigDecimal("40.00"), breakdown.discountAmount());
		assertEquals(new BigDecimal("160.00"), breakdown.totalAmount());
	}
}
