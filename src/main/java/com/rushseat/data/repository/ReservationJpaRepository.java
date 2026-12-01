package com.rushseat.data.repository;

import com.rushseat.business.domain.enums.ReservationStatus;
import com.rushseat.data.entity.ReservationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface ReservationJpaRepository extends JpaRepository<ReservationEntity, Long> {
	List<ReservationEntity> findAllByEventId(Long eventId);

	List<ReservationEntity> findAllByUserId(Long userId);

	List<ReservationEntity> findAllByStatusAndExpiresAtLessThanEqual(ReservationStatus status, Instant now);
}
