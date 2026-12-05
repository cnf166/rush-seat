package com.rushseat.business.application.usecase.reservation;

import java.util.List;

public record CreateReservationCommand(Long userId, Long eventId, List<ReservationItemRequest> items) {
}
