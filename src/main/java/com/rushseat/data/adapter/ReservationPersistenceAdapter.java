package com.rushseat.data.adapter;

import com.rushseat.business.application.port.output.ReservationRepository;
import com.rushseat.business.domain.enums.ReservationStatus;
import com.rushseat.business.domain.model.Reservation;
import com.rushseat.data.entity.ReservationEntity;
import com.rushseat.data.mapper.ReservationMapper;
import com.rushseat.data.repository.ReservationJpaRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class ReservationPersistenceAdapter implements ReservationRepository {
	private final ReservationJpaRepository reservationJpaRepository;

	public  ReservationPersistenceAdapter(ReservationJpaRepository reservationJpaRepository) {
		this.reservationJpaRepository = reservationJpaRepository;
	}

	@Override
	@Transactional
	public Reservation save(Reservation reservation) {
		ReservationEntity savedEntity;

		if (reservation.getId() == null) {
			// INSERT flow
			ReservationEntity newEntity = ReservationMapper.toEntity(reservation);
			savedEntity = reservationJpaRepository.save(newEntity);
		} else {
			// UPDATE flow (change directly through load managed entity)
			ReservationEntity existedEntity = reservationJpaRepository.findById(reservation.getId())
					.orElseThrow(() -> new IllegalStateException("Reservation not found: " + reservation.getId()));
			ReservationMapper.updateEntity(reservation, existedEntity);
			savedEntity = existedEntity;
		}

		return ReservationMapper.toDomain(savedEntity);
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<Reservation> findById(Long id) {
		return reservationJpaRepository.findById(id).
				map(ReservationMapper::toDomain);
	}

	@Override
	@Transactional(readOnly = true)
	public List<Reservation> findAllByEventId(Long eventId) {
		return reservationJpaRepository.findAllByEventId(eventId)
				.stream()
				.map(ReservationMapper::toDomain)
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<Reservation> findAllByUserId(Long userId) {
		return reservationJpaRepository.findAllByUserId(userId)
				.stream()
				.map(ReservationMapper::toDomain)
				.toList();
	}

	@Override
	@Transactional(readOnly = true) // skip dirty checking
	public List<Reservation> findExpiredHeldReservations(Instant now) {
		return reservationJpaRepository.findAllByStatusAndExpiresAtLessThanEqual(ReservationStatus.HELD, now)
				.stream()
				.map(ReservationMapper::toDomain)
				.toList();
	}
}
