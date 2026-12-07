package com.rushseat.business.application.usecase.reservation;

import com.rushseat.business.application.port.input.reservation.CreateReservationUseCase;
import com.rushseat.business.application.port.output.EventRepository;
import com.rushseat.business.application.port.output.ReservationRepository;
import com.rushseat.business.application.port.output.TicketTypeRepository;
import com.rushseat.business.application.port.output.UserRepository;
import com.rushseat.business.domain.enums.UserRole;
import com.rushseat.business.domain.model.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

public class CreateReservationService implements CreateReservationUseCase {
	private static final Duration HOLD_DURATION = Duration.ofMinutes(5);

	private final UserRepository userRepository;
	private final EventRepository eventRepository;
	private final TicketTypeRepository ticketTypeRepository;
	private final ReservationRepository reservationRepository;
   private final Clock clock;

	public CreateReservationService(UserRepository userRepository, EventRepository eventRepository, TicketTypeRepository ticketTypeRepository, ReservationRepository reservationRepository, Clock clock) {
		this.userRepository = Objects.requireNonNull(userRepository);
		this.eventRepository = Objects.requireNonNull(eventRepository);
		this.ticketTypeRepository = Objects.requireNonNull(ticketTypeRepository);
		this.reservationRepository = Objects.requireNonNull(reservationRepository);
		this.clock = Objects.requireNonNull(clock);
	}

	@Override
	public Reservation execute(CreateReservationCommand command) {
		validateCommand(command);

		Instant now = clock.instant();

		// load and validate
		User customer = loadCustomer(command.userId());
		Event event = loadBookableEvent(command.eventId(), now);

		Map <Long, TicketType> ticketTypes = loadAndValidateTicketTypes(command, event);

		validateInventory(command.items(), ticketTypes);

		List <ReservationItem> reservationItems = createReservationItems(command.items(), ticketTypes);

		holdInventory(command.items(), ticketTypes);

		Instant expiresAt = now.plus(HOLD_DURATION);

		Reservation reservation = Reservation.create(
				customer.getId(),
				event.getId(),
				reservationItems,
				now,
				expiresAt
		);

		// persist updated TicketTypes
		for (ReservationItemRequest item : command.items()) {
			TicketType ticketType = ticketTypes.get(item.ticketTypeId());
			ticketTypeRepository.save(ticketType);
		}

		// persist reservation
		return reservationRepository.save(reservation);
	}

	private void validateCommand(CreateReservationCommand command) {
		if (command == null) {
			throw new IllegalArgumentException("CreateReservationCommand must not be null");
		}

		// validate userId/eventId null or not greater than 0
		validatePositiveId(command.userId(), "userId");
		validatePositiveId(command.eventId(), "eventId");

		List <ReservationItemRequest> items = command.items();

		// validate reservation null or empty
		if (items == null || items.isEmpty()) {
			throw new IllegalArgumentException("Reservation must contain at least one item");
		}

		// validate ReservationItem
		Set<Long> ticketTypeIds = new HashSet<>();
		for (ReservationItemRequest item : items) {
			if (item == null) {
				throw new IllegalArgumentException("Reservation item requires must not be null");
			}

			validatePositiveId(item.ticketTypeId(), "ticketTypeId");

			if (item.quantity() <= 0) {
				throw new IllegalArgumentException("Reservation item quantity must be greater than 0");
			}

			// check duplicate ticketTypeId
			if (!ticketTypeIds.add(item.ticketTypeId())) {
				throw new IllegalArgumentException("Duplicate ticketTypeId are not allowed:  " + item.ticketTypeId());
			}
		}
	}

	// validate user (null, don't have role as a Customer)
	private User loadCustomer(Long userId) {
		User customer = userRepository.findById(userId)
				.orElseThrow(() -> new IllegalStateException("User not found with id: " + userId));

		if (customer.getRole() != UserRole.CUSTOMER) {
			throw new IllegalStateException("Only customers are allowed to create a reservation");
		}

		return customer;
	}

	private Event loadBookableEvent(Long eventId, Instant now) {
		Event event = eventRepository.findById(eventId)
				.orElseThrow(() -> new IllegalStateException("Event not found with id: " + eventId));

		if (!event.canAcceptReservations(now)) {
			throw new IllegalStateException("Event is not accepting reservations (invalid instant)");
		}

		return event;
	}

	private Map<Long, TicketType> loadAndValidateTicketTypes(CreateReservationCommand command, Event event) {
		// batch query to extract all requested ticketTypeIds (avoid N + 1 query)
		List <Long> ticketTypeIds = command.items()
				.stream()
				.map(ReservationItemRequest::ticketTypeId) // --> record contains (ticketTypeid, quantity)
				.toList();

		List <TicketType> loadedTicketTypes = ticketTypeRepository.findAllByIdIn(ticketTypeIds);

		Map <Long, TicketType> ticketTypeMap = new HashMap<>();

		for (TicketType ticketType : loadedTicketTypes) {
			ticketTypeMap.put(ticketType.getId(), ticketType);
		}

		// Check to detect if we're missing TicketTypes
		if (ticketTypeMap.size() != ticketTypeIds.size()) {
			throw new IllegalStateException("One or more TicketTypes do not exist");
		}

		// Check to validate Events' ownership of TicketType
		for (TicketType ticketType : loadedTicketTypes) {
			if (!ticketType.getEventId().equals(event.getId())) {
				throw new IllegalArgumentException("TicketType does not belong to the requested event:" + ticketType.getId());
			}
		}

		return ticketTypeMap;
	}

	private void validateInventory(List<ReservationItemRequest> items, Map <Long, TicketType> ticketTypes) {
		for (ReservationItemRequest item : items) {
			TicketType ticketType = ticketTypes.get(item.ticketTypeId());

			if (ticketType.getAvailableQuantity() < item.quantity()) {
				throw new IllegalStateException("Not enough available tickets for TicketType: " + ticketType.getId());
			}
		}
	}

	// take the price of per TicketType through the snapshot in DB
	private List<ReservationItem> createReservationItems(List<ReservationItemRequest> items, Map <Long, TicketType> ticketTypes) {
		List <ReservationItem> reservationItems = new ArrayList<>(items.size());

		for (ReservationItemRequest item : items) {
			TicketType ticketType = ticketTypes.get(item.ticketTypeId());

			ReservationItem reservationItem = ReservationItem.create(
					ticketType.getId(),
					item.quantity(),
					ticketType.getPrice());

			reservationItems.add(reservationItem);
		}

		return reservationItems;
	}

	private void holdInventory(List<ReservationItemRequest> items, Map <Long, TicketType> ticketTypes) {
		for (ReservationItemRequest item : items) {
			TicketType ticketType = ticketTypes.get(item.ticketTypeId());

			ticketType.hold(item.quantity());
		}
	}

	private void validatePositiveId(Long id, String fieldName) {
		if (id == null || id <= 0) {
			throw new IllegalArgumentException(fieldName + " must be greater than 0");
		}
	}
}
