package gr.uoi.cse.hotel.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "rooms")
public class Room {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(unique = true, nullable = false)
	private String number;

	@Enumerated(EnumType.STRING)
	private RoomType type;

	private int capacity;
	private BigDecimal basePrice;
	private boolean active = true;
	private boolean clean = true;

	public Room() {
	}

	public Room(String number, RoomType type, int capacity, BigDecimal basePrice) {
		this.number = number;
		this.type = type;
		this.capacity = capacity;
		this.basePrice = basePrice;
	}

	public void ensureReservableFor(int totalGuests) {
		if (!active) {
			throw new IllegalStateException("Inactive room cannot be reserved");
		}
		if (!canAccommodate(totalGuests)) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
	}

	public boolean canAccommodate(int totalGuests) {
		return totalGuests <= capacity;
	}

	public void markClean() {
		this.clean = true;
	}

	public void markDirty() {
		this.clean = false;
	}

	public Long getId() {
		return id;
	}

	public String getNumber() {
		return number;
	}

	public void setNumber(String number) {
		this.number = number;
	}

	public RoomType getType() {
		return type;
	}

	public void setType(RoomType type) {
		this.type = type;
	}

	public int getCapacity() {
		return capacity;
	}

	public void setCapacity(int capacity) {
		this.capacity = capacity;
	}

	public BigDecimal getBasePrice() {
		return basePrice;
	}

	public void setBasePrice(BigDecimal basePrice) {
		this.basePrice = basePrice;
	}

	public boolean isActive() {
		return active;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public boolean isClean() {
		return clean;
	}

	public void setClean(boolean clean) {
		this.clean = clean;
	}
}
