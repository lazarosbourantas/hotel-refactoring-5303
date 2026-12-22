package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.StayDetails;
import gr.uoi.cse.hotel.model.Room;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;

@Service
public class PricingService {

	private static final BigDecimal PEAK_SEASON_MULTIPLIER = new BigDecimal("1.40");
	private static final BigDecimal SHOULDER_SEASON_MULTIPLIER = new BigDecimal("1.20");
	private static final BigDecimal WEEKEND_MULTIPLIER = new BigDecimal("1.15");
	private static final BigDecimal BREAKFAST_RATE_PER_GUEST_PER_NIGHT = new BigDecimal("12");
	private static final BigDecimal PARKING_RATE_PER_NIGHT = new BigDecimal("8");
	private static final BigDecimal AIRPORT_TRANSFER_FEE = new BigDecimal("45");
	private static final BigDecimal VIP_DISCOUNT_RATE = new BigDecimal("0.10");
	private static final BigDecimal PROMO_DISCOUNT_RATE = new BigDecimal("0.10");
	private static final BigDecimal EXTENDED_STAY_DISCOUNT_RATE = new BigDecimal("0.07");
	private static final String SUMMER_PROMO_CODE = "SUMMER10";
	private static final long EXTENDED_STAY_MIN_NIGHTS = 7;
	private static final int CURRENCY_SCALE = 2;

	public PriceBreakdown calculatePrice(Room room, StayDetails stay, boolean vipGuest) {
		BigDecimal roomAmount = calculateRoomAmount(room.getBasePrice(), stay);
		BigDecimal extrasAmount = calculateExtrasAmount(stay);
		BigDecimal subtotal = roomAmount.add(extrasAmount);
		BigDecimal discountAmount = calculateVipDiscount(subtotal, vipGuest)
				.add(calculatePromoDiscount(roomAmount, stay.promoCode()))
				.add(calculateExtendedStayDiscount(roomAmount, stay.nights()));
		BigDecimal totalAmount = roundCurrency(subtotal.subtract(discountAmount));

		return new PriceBreakdown(
				roundCurrency(roomAmount),
				roundCurrency(extrasAmount),
				roundCurrency(discountAmount),
				totalAmount
		);
	}

	private BigDecimal calculateRoomAmount(BigDecimal basePrice, StayDetails stay) {
		BigDecimal total = BigDecimal.ZERO;
		long nights = stay.nights();
		for (long nightIndex = 0; nightIndex < nights; nightIndex++) {
			total = total.add(calculateNightlyRate(basePrice, stay.checkIn().plusDays(nightIndex)));
		}
		return total;
	}

	private BigDecimal calculateNightlyRate(BigDecimal basePrice, LocalDate stayDate) {
		BigDecimal nightlyRate = applySeasonalMultiplier(basePrice, stayDate.getMonth());
		if (isWeekendNight(stayDate)) {
			nightlyRate = nightlyRate.multiply(WEEKEND_MULTIPLIER);
		}
		return nightlyRate;
	}

	private BigDecimal applySeasonalMultiplier(BigDecimal basePrice, Month month) {
		if (month == Month.JULY || month == Month.AUGUST) {
			return basePrice.multiply(PEAK_SEASON_MULTIPLIER);
		}
		if (month == Month.JUNE || month == Month.SEPTEMBER) {
			return basePrice.multiply(SHOULDER_SEASON_MULTIPLIER);
		}
		return basePrice;
	}

	private boolean isWeekendNight(LocalDate stayDate) {
		DayOfWeek dayOfWeek = stayDate.getDayOfWeek();
		return dayOfWeek == DayOfWeek.FRIDAY || dayOfWeek == DayOfWeek.SATURDAY;
	}

	private BigDecimal calculateExtrasAmount(StayDetails stay) {
		long nights = stay.nights();
		BigDecimal extras = BigDecimal.ZERO;
		if (stay.breakfast()) {
			BigDecimal guestNights = BigDecimal.valueOf(stay.totalGuests() * nights);
			extras = extras.add(BREAKFAST_RATE_PER_GUEST_PER_NIGHT.multiply(guestNights));
		}
		if (stay.parking()) {
			extras = extras.add(PARKING_RATE_PER_NIGHT.multiply(BigDecimal.valueOf(nights)));
		}
		if (stay.airportTransfer()) {
			extras = extras.add(AIRPORT_TRANSFER_FEE);
		}
		return extras;
	}

	private BigDecimal calculateVipDiscount(BigDecimal subtotal, boolean vipGuest) {
		return vipGuest ? subtotal.multiply(VIP_DISCOUNT_RATE) : BigDecimal.ZERO;
	}

	private BigDecimal calculatePromoDiscount(BigDecimal roomAmount, String promoCode) {
		return SUMMER_PROMO_CODE.equalsIgnoreCase(promoCode)
				? roomAmount.multiply(PROMO_DISCOUNT_RATE)
				: BigDecimal.ZERO;
	}

	private BigDecimal calculateExtendedStayDiscount(BigDecimal roomAmount, long nights) {
		return nights >= EXTENDED_STAY_MIN_NIGHTS
				? roomAmount.multiply(EXTENDED_STAY_DISCOUNT_RATE)
				: BigDecimal.ZERO;
	}

	private BigDecimal roundCurrency(BigDecimal amount) {
		return amount.setScale(CURRENCY_SCALE, RoundingMode.HALF_UP);
	}
}
