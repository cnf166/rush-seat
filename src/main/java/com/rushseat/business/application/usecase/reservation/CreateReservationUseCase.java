package com.rushseat.business.application.usecase.reservation;

import com.rushseat.business.domain.model.Reservation;

public interface CreateReservationUseCase {
	Reservation execute(CreateReservationCommand command);
}
