
package com.rushseat.data.adapter;

import com.rushseat.business.application.port.output.ReservationRepository;
import com.rushseat.business.domain.enums.ReservationStatus;
import com.rushseat.business.domain.model.Reservation;
import com.rushseat.business.domain.model.ReservationItem;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(
		replace = AutoConfigureTestDatabase.Replace.NONE
)
@Import(ReservationPersistenceAdapter.class)
class ReservationPersistenceAdapterTest {

	private static final Instant NOW =
			Instant.parse("2026-12-02T00:00:00Z");

	@Autowired
	private ReservationRepository reservationRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private EntityManager entityManager;

	// ==================================================
	// INSERT
	// ==================================================

	@Test
	void shouldSaveReservationWithMultipleItems() {
		Fixture fixture = createFixture();

		Reservation reservation = createReservation(
				fixture,
				NOW,
				NOW.plusSeconds(300)
		);

		Reservation saved = reservationRepository.save(reservation);

		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getStatus()).isEqualTo(ReservationStatus.HELD);
		assertThat(saved.getItems()).hasSize(2);
		assertThat(saved.getTotalAmount())
				.isEqualByComparingTo("350000");

		entityManager.flush();
		entityManager.clear();

		Reservation reloaded = reservationRepository
				.findById(saved.getId())
				.orElseThrow();

		assertThat(reloaded.getItems()).hasSize(2);

		assertThat(reloaded.getItems())
				.extracting(ReservationItem::getTicketTypeId)
				.containsExactlyInAnyOrder(
						fixture.ticketTypeId1(),
						fixture.ticketTypeId2()
				);

		assertThat(reloaded.getTotalAmount())
				.isEqualByComparingTo("350000");
	}

	// ==================================================
	// UPDATE
	// ==================================================

	@Test
	void shouldUpdateReservationWithoutChangingItems() {
		Fixture fixture = createFixture();

		Reservation original = reservationRepository.save(
				createReservation(
						fixture,
						NOW,
						NOW.plusSeconds(300)
				)
		);

		Instant newExpiresAt = NOW.plusSeconds(600);
		Instant newUpdatedAt = NOW.plusSeconds(10);

		Reservation updated = Reservation.reconstitute(
				original.getId(),
				original.getUserId(),
				original.getEventId(),
				original.getItems(),
				ReservationStatus.CONFIRMED,
				original.getCreatedAt(),
				newUpdatedAt,
				newExpiresAt
		);

		Reservation result = reservationRepository.save(updated);

		assertThat(result.getStatus())
				.isEqualTo(ReservationStatus.CONFIRMED);
		assertThat(result.getExpiresAt()).isEqualTo(newExpiresAt);
		assertThat(result.getUpdatedAt()).isEqualTo(newUpdatedAt);

		entityManager.flush();
		entityManager.clear();

		Reservation reloaded = reservationRepository
				.findById(original.getId())
				.orElseThrow();

		assertThat(reloaded.getStatus())
				.isEqualTo(ReservationStatus.CONFIRMED);
		assertThat(reloaded.getExpiresAt()).isEqualTo(newExpiresAt);
		assertThat(reloaded.getUpdatedAt()).isEqualTo(newUpdatedAt);

		// ReservationItems must remain unchanged.
		assertThat(reloaded.getItems()).hasSize(2);
		assertThat(reloaded.getTotalAmount())
				.isEqualByComparingTo("350000");

		assertThat(reloaded.getItems())
				.extracting(ReservationItem::getTicketTypeId)
				.containsExactlyInAnyOrder(
						fixture.ticketTypeId1(),
						fixture.ticketTypeId2()
				);
	}

	@Test
	void shouldThrowWhenUpdatingNonExistingReservation() {
		Fixture fixture = createFixture();

		Reservation reservation = Reservation.reconstitute(
				999999L,
				fixture.userId(),
				fixture.eventId(),
				List.of(
						ReservationItem.create(
								fixture.ticketTypeId1(),
								2,
								new BigDecimal("100000")
						)
				),
				ReservationStatus.CONFIRMED,
				NOW,
				NOW.plusSeconds(10),
				NOW.plusSeconds(600)
		);

		assertThatThrownBy(
				() -> reservationRepository.save(reservation)
		)
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Reservation not found");
	}

	// ==================================================
	// FIND
	// ==================================================

	@Test
	void shouldFindReservationById() {
		Fixture fixture = createFixture();

		Reservation saved = reservationRepository.save(
				createReservation(
						fixture,
						NOW,
						NOW.plusSeconds(300)
				)
		);

		entityManager.flush();
		entityManager.clear();

		var result = reservationRepository.findById(saved.getId());

		assertThat(result).isPresent();
		assertThat(result.get().getId()).isEqualTo(saved.getId());
	}

	@Test
	void shouldReturnEmptyWhenReservationDoesNotExist() {
		assertThat(reservationRepository.findById(999999L))
				.isEmpty();
	}

	@Test
	void shouldFindReservationsByUserIdAndEventId() {
		Fixture fixture1 = createFixture();
		Fixture fixture2 = createFixture();

		reservationRepository.save(
				createReservation(fixture1, NOW, NOW.plusSeconds(300))
		);

		reservationRepository.save(
				createReservation(fixture1, NOW, NOW.plusSeconds(300))
		);

		reservationRepository.save(
				createReservation(fixture2, NOW, NOW.plusSeconds(300))
		);

		entityManager.flush();
		entityManager.clear();

		List<Reservation> userReservations =
				reservationRepository.findAllByUserId(fixture1.userId());

		List<Reservation> eventReservations =
				reservationRepository.findAllByEventId(fixture1.eventId());

		assertThat(userReservations).hasSize(2);
		assertThat(eventReservations).hasSize(2);
	}

	// ==================================================
	// EXPIRED HELD RESERVATIONS
	// ==================================================

	@Test
	void shouldFindOnlyExpiredHeldReservations() {
		Fixture fixture = createFixture();

		// Expired HELD
		Reservation expiredHeld = reservationRepository.save(
				createReservation(
						fixture,
						NOW.minusSeconds(600),
						NOW
				)
		);

		// Future HELD
		reservationRepository.save(
				createReservation(
						fixture,
						NOW.minusSeconds(60),
						NOW.plusSeconds(300)
				)
		);

		// Expired but CONFIRMED
		Reservation confirmed = reservationRepository.save(
				createReservation(
						fixture,
						NOW.minusSeconds(600),
						NOW.minusSeconds(10)
				)
		);

		Reservation confirmedUpdated = Reservation.reconstitute(
				confirmed.getId(),
				confirmed.getUserId(),
				confirmed.getEventId(),
				confirmed.getItems(),
				ReservationStatus.CONFIRMED,
				confirmed.getCreatedAt(),
				NOW,
				confirmed.getExpiresAt()
		);

		reservationRepository.save(confirmedUpdated);

		entityManager.flush();
		entityManager.clear();

		List<Reservation> expiredReservations =
				reservationRepository.findExpiredHeldReservations(NOW);

		assertThat(expiredReservations)
				.extracting(Reservation::getId)
				.containsExactly(expiredHeld.getId());
	}

	// ==================================================
	// TEST FIXTURES
	// ==================================================

	private Reservation createReservation(
			Fixture fixture,
			Instant createdAt,
			Instant expiresAt
	) {
		List<ReservationItem> items = List.of(
				ReservationItem.create(
						fixture.ticketTypeId1(),
						2,
						new BigDecimal("100000")
				),
				ReservationItem.create(
						fixture.ticketTypeId2(),
						1,
						new BigDecimal("150000")
				)
		);

		return Reservation.create(
				fixture.userId(),
				fixture.eventId(),
				items,
				createdAt,
				expiresAt
		);
	}

	private Fixture createFixture() {
		Long userId = jdbcTemplate.queryForObject(
				"""
				INSERT INTO users (email, password_hash, role)
				VALUES (?, ?, 'CUSTOMER')
				RETURNING id
				""",
				Long.class,
				"test-" + UUID.randomUUID() + "@example.com",
				"hashed-password"
		);

		Long eventId = jdbcTemplate.queryForObject(
				"""
				INSERT INTO events (
					 created_by,
					 name,
					 description,
					 status,
					 starts_at,
					 ends_at,
					 created_at
				)
				VALUES (?, ?, ?, 'DRAFT', ?, ?, ?)
				RETURNING id
				""",
				Long.class,
				userId,
				"Test Event",
				"Integration test event",
				toTimestamp(NOW),
				toTimestamp(NOW.plusSeconds(86400)),
				toTimestamp(NOW)
		);

		Long ticketTypeId1 = createTicketType(
				eventId,
				"Standard",
				new BigDecimal("100000")
		);

		Long ticketTypeId2 = createTicketType(
				eventId,
				"VIP",
				new BigDecimal("150000")
		);

		return new Fixture(
				userId,
				eventId,
				ticketTypeId1,
				ticketTypeId2
		);
	}

	private Long createTicketType(
			Long eventId,
			String name,
			BigDecimal price
	) {
		return jdbcTemplate.queryForObject(
				"""
				INSERT INTO ticket_types (
					 event_id,
					 name,
					 description,
					 price,
					 total_quantity,
					 held_quantity,
					 sold_quantity,
					 created_at
				)
				VALUES (?, ?, ?, ?, 100, 0, 0, ?)
				RETURNING id
				""",
				Long.class,
				eventId,
				name,
				"Test ticket",
				price,
				toTimestamp(NOW)
		);
	}

	private Timestamp toTimestamp(Instant instant) {
		return Timestamp.from(instant);
	}

	private record Fixture(
			Long userId,
			Long eventId,
			Long ticketTypeId1,
			Long ticketTypeId2
	) {}
}
