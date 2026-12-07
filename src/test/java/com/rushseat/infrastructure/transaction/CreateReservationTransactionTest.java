
package com.rushseat.infrastructure.transaction;

import com.rushseat.business.application.port.input.reservation.CreateReservationUseCase;
import com.rushseat.business.application.usecase.reservation.CreateReservationCommand;
import com.rushseat.business.application.usecase.reservation.ReservationItemRequest;
import com.rushseat.business.application.port.output.ReservationRepository;
import com.rushseat.business.domain.model.Reservation;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CreateReservationTransactionTest {

	@Autowired
	private CreateReservationUseCase createReservationUseCase;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private EntityManager entityManager;

	@MockitoSpyBean
	private ReservationRepository reservationRepository;

	private Long userId;
	private Long eventId;
	private Long ticketTypeId;

	private String testEmail;

	@BeforeEach
	void setUp() {
		testEmail = "rollback-test-" + UUID.randomUUID() + "@example.com";

		userId = insertUser();
		eventId = insertEvent(userId);
		ticketTypeId = insertTicketType(eventId);
	}

	@AfterEach
	void tearDown() {
		cleanup();
	}

	@Test
	void shouldRollbackAllChangesWhenReservationSaveFails() {

		// Arrange
		int requestedQuantity = 2;

		int initialHeldQuantity = getHeldQuantity(ticketTypeId);
		int initialSoldQuantity = getSoldQuantity(ticketTypeId);

		assertThat(initialHeldQuantity).isZero();
		assertThat(initialSoldQuantity).isZero();

		assertThat(countReservations()).isZero();
		assertThat(countReservationItems()).isZero();

		/*
		 * Allow the real repository save operation to execute.
		 * Flush SQL statements to the database, then deliberately
		 * throw an exception to simulate a failure.
		 *
		 * The transaction should roll back both:
		 * 1. TicketType inventory update
		 * 2. Reservation and ReservationItem inserts
		 */
		doAnswer(invocation -> {
			Reservation savedReservation =
					(Reservation) invocation.callRealMethod();

			entityManager.flush();

			throw new IllegalStateException(
					"Simulated failure after reservation save"
			);

		}).when(reservationRepository).save(any(Reservation.class));

		CreateReservationCommand command =
				new CreateReservationCommand(
						userId,
						eventId,
						List.of(
								new ReservationItemRequest(
										ticketTypeId,
										requestedQuantity
								)
						)
				);

		// Act & Assert
		assertThatThrownBy(
				() -> createReservationUseCase.execute(command)
		)
				.isInstanceOf(RuntimeException.class)
				.hasMessageContaining(
						"Simulated failure after reservation save"
				);

		// Assert: TicketType inventory must be rolled back
		assertThat(getHeldQuantity(ticketTypeId))
				.isEqualTo(initialHeldQuantity);

		assertThat(getSoldQuantity(ticketTypeId))
				.isEqualTo(initialSoldQuantity);

		// Assert: Reservation must not remain in database
		assertThat(countReservations()).isZero();

		// Assert: ReservationItem must not remain in database
		assertThat(countReservationItems()).isZero();
	}

	// --------------------------------------------------
	// Fixture creation
	// --------------------------------------------------

	private Long insertUser() {
		String sql = """
                INSERT INTO users (
                    email,
                    password_hash,
                    role,
                    created_at
                )
                VALUES (?, ?, ?, ?)
                RETURNING id
                """;

		return jdbcTemplate.queryForObject(
				sql,
				Long.class,
				testEmail,
				"test-password-hash",
				"CUSTOMER",
				Timestamp.from(Instant.now())
		);
	}

	private Long insertEvent(Long createdBy) {
		Instant now = Instant.now();

		String sql = """
                INSERT INTO events (
                    created_by,
                    name,
                    description,
                    status,
                    starts_at,
                    ends_at
                )
                VALUES (?, ?, ?, ?, ?, ?)
                RETURNING id
                """;

		return jdbcTemplate.queryForObject(
				sql,
				Long.class,
				createdBy,
				"Rollback Test Event",
				"Event used for transaction rollback testing",
				"PUBLISHED",
				Timestamp.from(now.minusSeconds(3600)),
				Timestamp.from(now.plusSeconds(3600))
		);
	}

	private Long insertTicketType(Long eventId) {
		String sql = """
                INSERT INTO ticket_types (
                    event_id,
                    name,
                    description,
                    price,
                    total_quantity,
                    held_quantity,
                    sold_quantity
                )
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """;

		return jdbcTemplate.queryForObject(
				sql,
				Long.class,
				eventId,
				"Standard",
				"Standard ticket for rollback testing",
				100000,
				10,
				0,
				0
		);
	}

	// --------------------------------------------------
	// Database assertions
	// --------------------------------------------------

	private int getHeldQuantity(Long ticketTypeId) {
		String sql = """
                SELECT held_quantity
                FROM ticket_types
                WHERE id = ?
                """;

		return jdbcTemplate.queryForObject(
				sql,
				Integer.class,
				ticketTypeId
		);
	}

	private int getSoldQuantity(Long ticketTypeId) {
		String sql = """
                SELECT sold_quantity
                FROM ticket_types
                WHERE id = ?
                """;

		return jdbcTemplate.queryForObject(
				sql,
				Integer.class,
				ticketTypeId
		);
	}

	private int countReservations() {
		String sql = """
                SELECT COUNT(*)
                FROM reservations
                WHERE user_id = ?
                  AND event_id = ?
                """;

		return jdbcTemplate.queryForObject(
				sql,
				Integer.class,
				userId,
				eventId
		);
	}

	private int countReservationItems() {
		String sql = """
                SELECT COUNT(*)
                FROM reservation_items ri
                JOIN reservations r
                    ON r.id = ri.reservation_id
                WHERE r.user_id = ?
                  AND r.event_id = ?
                """;

		return jdbcTemplate.queryForObject(
				sql,
				Integer.class,
				userId,
				eventId
		);
	}

	// --------------------------------------------------
	// Cleanup
	// --------------------------------------------------

	private void cleanup() {
		if (userId == null) {
			return;
		}

		// Delete ReservationItems first
		jdbcTemplate.update(
				"""
				DELETE FROM reservation_items
				WHERE reservation_id IN (
					 SELECT id
					 FROM reservations
					 WHERE user_id = ?
						 OR event_id = ?
				)
				""",
				userId,
				eventId
		);

		// Delete Reservations
		jdbcTemplate.update(
				"""
				DELETE FROM reservations
				WHERE user_id = ?
					OR event_id = ?
				""",
				userId,
				eventId
		);

		// Delete TicketTypes
		if (eventId != null) {
			jdbcTemplate.update(
					"""
					DELETE FROM ticket_types
					WHERE event_id = ?
					""",
					eventId
			);

			// Delete Event
			jdbcTemplate.update(
					"""
					DELETE FROM events
					WHERE id = ?
					""",
					eventId
			);
		}

		// Delete User
		jdbcTemplate.update(
				"""
				DELETE FROM users
				WHERE id = ?
				""",
				userId
		);
	}
}
