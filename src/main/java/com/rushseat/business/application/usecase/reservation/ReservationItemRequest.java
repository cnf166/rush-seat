package com.rushseat.business.application.usecase.reservation;

public record ReservationItemRequest(Long ticketTypeId, int quantity) {
}
