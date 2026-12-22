package gr.uoi.cse.hotel.service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class NotificationService {

	private final List<String> outbox = new CopyOnWriteArrayList<>();

	public void sendNotification(String recipientEmail, String subject, String body) {
		outbox.add("TO=" + recipientEmail + "|SUBJECT=" + subject + "|BODY=" + body);
	}

	public List<String> outbox() {
		return List.copyOf(outbox);
	}

	public void clearOutbox() {
		outbox.clear();
	}
}
