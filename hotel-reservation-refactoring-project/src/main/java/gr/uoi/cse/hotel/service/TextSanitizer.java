package gr.uoi.cse.hotel.service;

public final class TextSanitizer {

	private TextSanitizer() {
	}

	public static String trimToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
