package com.rushseat.data.entity;

import jakarta.persistence.*;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Entity
@Table(name = "reservation_items")
public class ReservationItemEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "reservation_id", nullable = false)
	private ReservationEntity reservation;

	@Column(name = "ticket_type_id", nullable = false)
	private Long ticketTypeId;

	@Column(name = "quantity", nullable = false)
	private Integer quantity;

	@Column(name = "unit_price", nullable = false, precision = 15, scale = 0)
	private BigDecimal unitPrice;

	protected ReservationItemEntity() {
		// JPA
	}

	public ReservationItemEntity(Long ticketTypeId, Integer quantity, BigDecimal unitPrice) {
		this.ticketTypeId = ticketTypeId;
		this.quantity = quantity;
		this.unitPrice = unitPrice;
	}

	// set inverse side for hibernate
	void setReservation(ReservationEntity reservation) {
		this.reservation = reservation;
	}
}

