
package com.rushseat.infrastructure.transaction;

import com.rushseat.business.application.usecase.reservation.CreateReservationCommand;
import com.rushseat.business.application.usecase.reservation.CreateReservationService;
import com.rushseat.business.application.usecase.reservation.CreateReservationUseCase;
import com.rushseat.business.domain.model.Reservation;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Primary
public class TransactionalCreateReservationUseCase implements CreateReservationUseCase {

	private final CreateReservationService delegate;

	public TransactionalCreateReservationUseCase(
			CreateReservationService delegate
	) {
		this.delegate = delegate;
	}

	@Override
	@Transactional
	public Reservation execute(CreateReservationCommand command) {
		return delegate.execute(command);
	}
}
