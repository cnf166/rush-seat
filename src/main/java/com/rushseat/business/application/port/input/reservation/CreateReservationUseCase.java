package com.rushseat.business.application.port.input.reservation;

import com.rushseat.business.application.usecase.reservation.CreateReservationCommand;
import com.rushseat.business.domain.model.Reservation;

public interface CreateReservationUseCase {
	Reservation execute(CreateReservationCommand command);
}
