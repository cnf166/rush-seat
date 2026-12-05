package com.rushseat.business.application.usecase.reservation;

import com.rushseat.business.application.port.output.EventRepository;
import com.rushseat.business.application.port.output.ReservationRepository;
import com.rushseat.business.application.port.output.TicketTypeRepository;
import com.rushseat.business.application.port.output.UserRepository;
import com.rushseat.business.domain.enums.EventStatus;
import com.rushseat.business.domain.enums.ReservationStatus;
import com.rushseat.business.domain.enums.UserRole;
import com.rushseat.business.domain.model.Event;
import com.rushseat.business.domain.model.Reservation;
import com.rushseat.business.domain.model.TicketType;
import com.rushseat.business.domain.model.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CreateReservationServiceTest {

	private static final Long USER_ID = 1L;
	private static final Long EVENT_ID = 10L;

	private static final Instant NOW =
			Instant.parse("2026-12-04T10:00:00Z");

	private static final Instant CREATED_AT =
			Instant.parse("2026-12-01T08:00:00Z");

	private static final Clock CLOCK =
			Clock.fixed(NOW, ZoneOffset.UTC);

	@Mock
	private UserRepository userRepository;

	@Mock
	private EventRepository eventRepository;

	@Mock
	private TicketTypeRepository ticketTypeRepository;

	@Mock
	private ReservationRepository reservationRepository;

	private CreateReservationService service;

	@BeforeEach
	void setUp() {
		service = new CreateReservationService(
				userRepository,
				eventRepository,
				ticketTypeRepository,
				reservationRepository,
				CLOCK
		);
	}

	// --------------------------------------------------
	// Command validation
	// --------------------------------------------------

	@Test
	void execute_shouldRejectNullCommand() {
		assertThatThrownBy(() -> service.execute(null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("must not be null");

		verifyNoInteractions(
				userRepository,
				eventRepository,
				ticketTypeRepository,
				reservationRepository
		);
	}

	@Test
	void execute_shouldRejectEmptyItems() {
		CreateReservationCommand command =
				new CreateReservationCommand(
						USER_ID,
						EVENT_ID,
						List.of()
				);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("at least one item");

		verifyNoInteractions(
				userRepository,
				eventRepository,
				ticketTypeRepository,
				reservationRepository
		);
	}

	@Test
	void execute_shouldRejectDuplicateTicketTypeIds() {
		CreateReservationCommand command =
				new CreateReservationCommand(
						USER_ID,
						EVENT_ID,
						List.of(
								new ReservationItemRequest(101L, 2),
								new ReservationItemRequest(101L, 3)
						)
				);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("Duplicate ticketTypeId ");

		verifyNoInteractions(
				userRepository,
				eventRepository,
				ticketTypeRepository,
				reservationRepository
		);
	}

	@Test
	void execute_shouldRejectInvalidQuantity() {
		CreateReservationCommand command =
				new CreateReservationCommand(
						USER_ID,
						EVENT_ID,
						List.of(
								new ReservationItemRequest(101L, 0)
						)
				);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("quantity");

		verifyNoInteractions(
				userRepository,
				eventRepository,
				ticketTypeRepository,
				reservationRepository
		);
	}

	// --------------------------------------------------
	// User validation
	// --------------------------------------------------

	@Test
	void execute_shouldRejectMissingUser() {
		when(userRepository.findById(USER_ID))
				.thenReturn(Optional.empty());

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2)
		);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("User not found");

		verifyNoInteractions(
				eventRepository,
				ticketTypeRepository,
				reservationRepository
		);
	}

	@Test
	void execute_shouldRejectNonCustomerUser() {
		User organizer = createUser(UserRole.ORGANIZER);

		when(userRepository.findById(USER_ID))
				.thenReturn(Optional.of(organizer));

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2)
		);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Only customers");

		verifyNoInteractions(
				eventRepository,
				ticketTypeRepository,
				reservationRepository
		);
	}

	// --------------------------------------------------
	// Event validation
	// --------------------------------------------------

	@Test
	void execute_shouldRejectMissingEvent() {
		stubCustomer();

		when(eventRepository.findById(EVENT_ID))
				.thenReturn(Optional.empty());

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2)
		);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Event not found");

		verifyNoInteractions(
				ticketTypeRepository,
				reservationRepository
		);
	}

	@Test
	void execute_shouldRejectEventNotAcceptingReservations() {
		stubCustomer();

		Event draftEvent = createEvent(EventStatus.DRAFT);

		when(eventRepository.findById(EVENT_ID))
				.thenReturn(Optional.of(draftEvent));

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2)
		);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("not accepting reservations");

		verifyNoInteractions(
				ticketTypeRepository,
				reservationRepository
		);
	}

	// --------------------------------------------------
	// TicketType validation
	// --------------------------------------------------

	@Test
	void execute_shouldRejectMissingTicketType() {
		TicketType vip = createTicketType(
				101L,
				EVENT_ID,
				"VIP",
				new BigDecimal("500000"),
				100,
				0,
				0
		);

		stubValidContext(vip);

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2),
				new ReservationItemRequest(102L, 1)
		);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("do not exist");

		verify(ticketTypeRepository, never()).save(any());
		verifyNoInteractions(reservationRepository);
	}

	@Test
	void execute_shouldRejectTicketTypeFromAnotherEvent() {
		TicketType ticketType = createTicketType(
				101L,
				999L,
				"VIP",
				new BigDecimal("500000"),
				100,
				0,
				0
		);

		stubValidContext(ticketType);

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2)
		);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("does not belong");

		verify(ticketTypeRepository, never()).save(any());
		verifyNoInteractions(reservationRepository);
	}

	// --------------------------------------------------
	// Inventory validation
	// --------------------------------------------------

	@Test
	void execute_shouldRejectInsufficientInventoryWithoutMutation() {
		TicketType vip = createTicketType(
				101L,
				EVENT_ID,
				"VIP",
				new BigDecimal("500000"),
				100,
				0,
				0
		);

		TicketType regular = createTicketType(
				102L,
				EVENT_ID,
				"Regular",
				new BigDecimal("200000"),
				5,
				4,
				0
		);

		stubValidContext(vip, regular);

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2),
				new ReservationItemRequest(102L, 2)
		);

		assertThatThrownBy(() -> service.execute(command))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Not enough available tickets");

		// Neither TicketType should be mutated.
		assertThat(vip.getHeldQuantity()).isZero();
		assertThat(regular.getHeldQuantity()).isEqualTo(4);

		// Nothing should be persisted.
		verify(ticketTypeRepository, never()).save(any());
		verifyNoInteractions(reservationRepository);
	}

	// --------------------------------------------------
	// Successful reservation
	// --------------------------------------------------

	@Test
	void execute_shouldCreateHeldReservation() {
		TicketType vip = createTicketType(
				101L,
				EVENT_ID,
				"VIP",
				new BigDecimal("500000"),
				100,
				0,
				0
		);

		stubValidContext(vip);
		stubPersistence();

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2)
		);

		Reservation result = service.execute(command);

		assertThat(result).isNotNull();
		assertThat(result.getId()).isNull();
		assertThat(result.getUserId()).isEqualTo(USER_ID);
		assertThat(result.getEventId()).isEqualTo(EVENT_ID);
		assertThat(result.getStatus())
				.isEqualTo(ReservationStatus.HELD);
	}

	@Test
	void execute_shouldSetExpirationAfterFiveMinutes() {
		TicketType vip = createTicketType(
				101L,
				EVENT_ID,
				"VIP",
				new BigDecimal("500000"),
				100,
				0,
				0
		);

		stubValidContext(vip);
		stubPersistence();

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2)
		);

		Reservation result = service.execute(command);

		assertThat(result.getCreatedAt()).isEqualTo(NOW);

		assertThat(result.getExpiresAt())
				.isEqualTo(NOW.plusSeconds(300));
	}

	@Test
	void execute_shouldSnapshotTicketTypePrice() {
		TicketType vip = createTicketType(
				101L,
				EVENT_ID,
				"VIP",
				new BigDecimal("500000"),
				100,
				0,
				0
		);

		stubValidContext(vip);
		stubPersistence();

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2)
		);

		Reservation result = service.execute(command);

		assertThat(result.getItems()).hasSize(1);

		assertThat(result.getItems().getFirst().getUnitPrice())
				.isEqualByComparingTo("500000");

		assertThat(result.getTotalAmount())
				.isEqualByComparingTo("1000000");
	}

	@Test
	void execute_shouldHoldAllRequestedInventoryAndSaveTicketTypes() {
		TicketType vip = createTicketType(
				101L,
				EVENT_ID,
				"VIP",
				new BigDecimal("500000"),
				100,
				0,
				0
		);

		TicketType regular = createTicketType(
				102L,
				EVENT_ID,
				"Regular",
				new BigDecimal("200000"),
				200,
				10,
				0
		);

		stubValidContext(vip, regular);
		stubPersistence();

		CreateReservationCommand command = validCommand(
				new ReservationItemRequest(101L, 2),
				new ReservationItemRequest(102L, 3)
		);

		service.execute(command);

		ArgumentCaptor<TicketType> captor =
				ArgumentCaptor.forClass(TicketType.class);

		verify(ticketTypeRepository, times(2))
				.save(captor.capture());

		List<TicketType> savedTicketTypes = captor.getAllValues();

		assertThat(savedTicketTypes)
				.extracting(TicketType::getId)
				.containsExactlyInAnyOrder(101L, 102L);

		assertThat(savedTicketTypes)
				.filteredOn(ticketType -> ticketType.getId().equals(101L))
				.singleElement()
				.satisfies(ticketType ->
						assertThat(ticketType.getHeldQuantity()).isEqualTo(2)
				);

		assertThat(savedTicketTypes)
				.filteredOn(ticketType -> ticketType.getId().equals(102L))
				.singleElement()
				.satisfies(ticketType ->
						assertThat(ticketType.getHeldQuantity()).isEqualTo(13)
				);

		verify(reservationRepository, times(1))
				.save(any(Reservation.class));
	}

	// --------------------------------------------------
	// Test fixtures
	// --------------------------------------------------

	private void stubCustomer() {
		when(userRepository.findById(USER_ID))
				.thenReturn(Optional.of(createUser(UserRole.CUSTOMER)));
	}

	private void stubValidContext(TicketType... ticketTypes) {
		stubCustomer();

		when(eventRepository.findById(EVENT_ID))
				.thenReturn(Optional.of(createEvent(EventStatus.PUBLISHED)));

		when(ticketTypeRepository.findAllByIdIn(anyCollection()))
				.thenReturn(List.of(ticketTypes));
	}

	private void stubPersistence() {
		when(ticketTypeRepository.save(any(TicketType.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));

		when(reservationRepository.save(any(Reservation.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
	}

	private CreateReservationCommand validCommand(
			ReservationItemRequest... items
	) {
		return new CreateReservationCommand(
				USER_ID,
				EVENT_ID,
				List.of(items)
		);
	}

	private User createUser(UserRole role) {
		return User.reconstitute(
				USER_ID,
				"customer@rushseat.com",
				"password-hash",
				role,
				CREATED_AT
		);
	}

	private Event createEvent(EventStatus status) {
		return Event.reconstitute(
				EVENT_ID,
				99L,
				"RushSeat Concert",
				"Test event",
				status,
				Instant.parse("2026-12-04T09:00:00Z"),
				Instant.parse("2026-12-04T12:00:00Z"),
				CREATED_AT
		);
	}

	private TicketType createTicketType(
			Long id,
			Long eventId,
			String name,
			BigDecimal price,
			int totalQuantity,
			int heldQuantity,
			int soldQuantity
	) {
		return TicketType.reconstitute(
				id,
				eventId,
				name,
				name + " ticket",
				price,
				totalQuantity,
				heldQuantity,
				soldQuantity,
				CREATED_AT
		);
	}
}