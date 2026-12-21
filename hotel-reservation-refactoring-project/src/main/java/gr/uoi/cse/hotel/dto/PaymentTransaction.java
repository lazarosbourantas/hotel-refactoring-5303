package gr.uoi.cse.hotel.dto;

import java.math.BigDecimal;

public record PaymentTransaction(
		BigDecimal amount,
		String method,
		String reference,
		String actor
) {
}
