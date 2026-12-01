package com.rushseat.data.mapper;

import com.rushseat.business.domain.model.Reservation;
import com.rushseat.business.domain.model.ReservationItem;
import com.rushseat.data.entity.ReservationEntity;
import com.rushseat.data.entity.ReservationItemEntity;

import java.util.List;

public final class ReservationMapper {
	private ReservationMapper() {}

	// INSERT
	public static ReservationEntity toEntity(Reservation reservation) {
		if (reservation == null) { return null; }

		ReservationEntity entity = new ReservationEntity(
				null, // new reservation meaning that the default id is null
				reservation.getUserId(),
				reservation.getEventId(),
				reservation.getStatus(),
				reservation.getExpiresAt(),
				reservation.getCreatedAt(),
				reservation.getUpdatedAt()
		);
		if (reservation != null) {
			reservation.getItems().stream()
					.map(ReservationMapper::toEntity)
					.forEach(entity::addItem);
		}

		return entity;
	}

	// UPDATE
	public static void updateEntity(Reservation reservation, ReservationEntity entity) {
		entity.updateFrom(
				reservation.getStatus(),
				reservation.getExpiresAt(),
				reservation.getUpdatedAt()
		);
	}

	public static Reservation toDomain(ReservationEntity reservationEntity) {
		if (reservationEntity == null) {
			return null;
		}

		List<ReservationItem> items = reservationEntity.getItems()
				.stream()
				.map(ReservationMapper::toDomain)
				.toList();

		return Reservation.reconstitute(
				reservationEntity.getId(),
				reservationEntity.getUserId(),
				reservationEntity.getEventId(),
				items,
				reservationEntity.getStatus(),
				reservationEntity.getCreatedAt(),
				reservationEntity.getUpdatedAt(),
				reservationEntity.getExpiresAt()
		);

	}

	private static ReservationItemEntity toEntity(ReservationItem reservationItem) {
		return new ReservationItemEntity(
				reservationItem.getTicketTypeId(),
				reservationItem.getQuantity(),
				reservationItem.getUnitPrice()
		);
	}

	private static ReservationItem toDomain(ReservationItemEntity reservationItemEntity) {
		return ReservationItem.reconstitute(
				reservationItemEntity.getId(),
				reservationItemEntity.getTicketTypeId(),
				reservationItemEntity.getQuantity(),
				reservationItemEntity.getUnitPrice()
		);
	}

}
