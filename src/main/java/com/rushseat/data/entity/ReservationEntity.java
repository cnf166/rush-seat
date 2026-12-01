package com.rushseat.data.entity;

import com.rushseat.business.domain.enums.ReservationStatus;
import jakarta.persistence.*;
import lombok.Getter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Entity
@Table(name = "reservations")
public class ReservationEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "event_id", nullable = false)
	private Long eventId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private ReservationStatus status;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true)

	private List<ReservationItemEntity> items = new ArrayList<>();

	protected ReservationEntity() {
		// JPA
	}

	public ReservationEntity(Long id, Long userId, Long eventId, ReservationStatus status, Instant expiresAt, Instant createdAt, Instant updatedAt) {
		this.id = id;
		this.userId = userId;
		this.eventId = eventId;
		this.status = status;
		this.expiresAt = expiresAt;
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
	}

	public void addItem(ReservationItemEntity item) {
		if (item == null) {
			throw new IllegalArgumentException("Item cannot be null");
		}

		if (items.contains(item)) {
			return;
		}

		items.add(item);
		// item.setReservation(this);
	}

	public void removeItem(ReservationItemEntity item) {
		if (items.remove(item)) {
			// item.setReservation(null);
		}
	}

	public void updateFrom(ReservationStatus status, Instant expiresAt, Instant updatedAt) {
		this.status = status;
		this.expiresAt = expiresAt;
		this.updatedAt = updatedAt;
	}

}
